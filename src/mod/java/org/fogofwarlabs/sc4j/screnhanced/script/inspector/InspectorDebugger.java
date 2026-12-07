package org.fogofwarlabs.sc4j.screnhanced.script.inspector;

import org.fogofwarlabs.sc4j.base.log.Logger;
import org.fogofwarlabs.sc4j.engine.script.*;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.regex.Pattern;

/**
 * Debugs the scripts of the attached game for the sessions with the {@code Debugger} domain, on the debugger of the game's machine
 * ({@link ScriptDebugger}).
 * <p>
 * The breakpoints are set by URL or by a pattern of URLs, with an optional condition; each becomes a breakpoint of the machine on each script
 * of the attached game that it matches, again when the inspector attaches to another game. The breakpoint of the machine sits on the first
 * line with code from the requested line on ({@link ScriptDebugger#findBreakpointLine}); on a script whose code at that line the game holds
 * no more, or not yet, it sits on the requested line and has no location. A breakpoint pause belongs to the breakpoints whose machine
 * breakpoint sits where the fired one does. The machine resolves the lines outside the lock of the debugger, which a pause takes on the game
 * thread. The debugger of the game pauses only while a
 * session has the {@code Debugger} domain enabled. At a pause the game thread waits in the paused call: the inspector sends the
 * {@code Debugger.paused} event, runs the requests of the sessions within the pause, and the game goes on when a session resumes or no session
 * debugs any more. A breakpoint whose conditions are all false resumes at once, without an event.
 * <p>
 * The pauses run on the game thread; the sessions' threads set the breakpoints, resume and step.
 */
final class InspectorDebugger implements ScriptDebugListener {
    private static final @NotNull Logger LOGGER = Logger.of(InspectorDebugger.class);

    private static final @NotNull String PAUSE_REASON = "other";
    private static final @NotNull String EXCEPTION_REASON = "exception";
    private static final @NotNull String FRAME_ID_SEPARATOR = ":";

    /**
     * How the code pauses again after it resumes.
     */
    enum Step {
        /**
         * At the next breakpoint only.
         */
        NONE,
        /**
         * At the next line.
         */
        INTO,
        /**
         * At the next line of the paused function or of a function that called it.
         */
        OVER,
        /**
         * At the next line of a function that called the paused function.
         */
        OUT
    }

    /**
     * A breakpoint of a session at a line of the scripts whose name is a URL or matches a pattern, with the breakpoints of the attached game's
     * machine that it became.
     */
    private static final class Breakpoint {
        private final @NotNull InspectorSession session;

        private final @Nullable String url;
        private final @Nullable Pattern urlPattern;
        private final int line;

        private final @Nullable String condition;

        private final @NotNull List<ScriptBreakpoint> applied;
        private final @NotNull List<ScriptBreakpoint> located;

        private Breakpoint(@NotNull InspectorSession session,
                           @Nullable String url, @Nullable Pattern urlPattern, int line, @Nullable String condition) {
            this.session = session;

            this.url        = url;
            this.urlPattern = urlPattern;
            this.line       = line;

            this.condition = condition == null || condition.isBlank() ? null : condition;

            this.applied = new ArrayList<>();
            this.located = new ArrayList<>();
        }

        private boolean matchesScript(@NotNull String scriptName) {
            return this.url != null ? this.url.equals(scriptName) : this.urlPattern != null && this.urlPattern.matcher(scriptName).find();
        }

        private boolean sitsAt(@NotNull String scriptName, int line) {
            for (ScriptBreakpoint breakpoint : this.applied) {
                if (breakpoint.getLine() == line && breakpoint.getFileName().equals(scriptName)) {
                    return true;
                }
            }

            return false;
        }

        private void clearApplied() {
            this.applied.clear();
            this.located.clear();
        }
    }


    private final @NotNull ScriptInspector inspector;

    private final @NotNull Map<String, Breakpoint> breakpoints;
    private int nextBreakpointId;

    private boolean active;
    private @NotNull ScriptDebugger.ExceptionPause exceptionPause;

    private @Nullable InspectedGame game;

    private volatile @Nullable ScriptPause pause;
    private volatile int pauseCount;

    /**
     * Creates an {@link InspectorDebugger} instance without breakpoints, attached to no game.
     *
     * @param inspector the inspector whose sessions the debugger serves
     */
    InspectorDebugger(@NotNull ScriptInspector inspector) {
        this.inspector = inspector;

        this.breakpoints      = new LinkedHashMap<>();
        this.nextBreakpointId = 1;

        this.active         = true;
        this.exceptionPause = ScriptDebugger.ExceptionPause.NONE;

        this.game = null;

        this.pause      = null;
        this.pauseCount = 0;
    }

    /**
     * Attaches the debugger to a game, on the game thread: leaves the debugger of the previous game and brings the breakpoints and settings
     * to the debugger of the game.
     *
     * @param attached the game
     */
    void attach(@NotNull InspectedGame attached) {
        ScriptDebugger debugger = attached.getDebugger();
        List<Breakpoint> waiting;

        synchronized (this) {
            InspectedGame previous = this.game;

            if (previous != null) {
                leave(previous.getDebugger());
            }

            this.game = attached;

            debugger.setListener(this);
            debugger.setBreakpointsActive(this.active);
            debugger.setExceptionPause(this.exceptionPause);

            for (Breakpoint breakpoint : this.breakpoints.values()) {
                breakpoint.clearApplied();
            }

            waiting = new ArrayList<>(this.breakpoints.values());
        }

        Map<Breakpoint, Map<String, Integer>> resolved = new HashMap<>();

        for (Breakpoint breakpoint : waiting) {
            resolved.put(breakpoint, resolveLines(attached, breakpoint));
        }

        synchronized (this) {
            if (this.game == attached) {
                for (Breakpoint breakpoint : waiting) {
                    if (this.breakpoints.containsValue(breakpoint) && breakpoint.applied.isEmpty()) {
                        apply(breakpoint, attached, resolved.get(breakpoint));
                    }
                }
            }
        }

        this.updateEnabled();
    }

    /**
     * Leaves the attached game when the inspector stops; a pause of it resumes.
     */
    void detach() {
        InspectedGame previous;

        synchronized (this) {
            previous = this.game;

            this.game = null;
        }

        if (previous != null) {
            leave(previous.getDebugger());
            resumeQuietly(previous.getDebugger());
        }
    }

    private static void leave(@NotNull ScriptDebugger debugger) {
        debugger.setListener(null);
        debugger.setEnabled(false);
    }

    private static void resumeQuietly(@NotNull ScriptDebugger debugger) {
        try {
            debugger.resume();
        } catch (IllegalStateException exception) {
            // The machine is closed, and its pause with it.
        }
    }

    /**
     * Resolves the line of a breakpoint on each script of a game that it matches; a script whose code at the line the game does not hold has
     * {@link ScriptDebugger#NO_LINE}. Runs a machine call, so the caller must not hold the lock of the debugger.
     *
     * @return the lines by script name
     */
    private static @NotNull Map<String, Integer> resolveLines(@NotNull InspectedGame attached, @NotNull Breakpoint breakpoint) {
        Map<String, Integer> lines = new LinkedHashMap<>();

        for (String scriptName : attached.getRuntime().getScripts().keySet()) {
            if (breakpoint.matchesScript(scriptName)) {
                lines.put(scriptName, resolveLine(attached.getDebugger(), scriptName, breakpoint.line));
            }
        }

        return lines;
    }

    private static int resolveLine(@NotNull ScriptDebugger debugger, @NotNull String scriptName, int line) {
        try {
            return debugger.findBreakpointLine(scriptName, line);
        } catch (ScriptException | IllegalStateException exception) {
            return ScriptDebugger.NO_LINE;
        }
    }

    /**
     * Adds the breakpoints of the machine of a breakpoint, on the resolved lines, else on the requested line without a location.
     */
    private static void apply(@NotNull Breakpoint breakpoint, @NotNull InspectedGame attached, @NotNull Map<String, Integer> lines) {
        for (Map.Entry<String, Integer> entry : lines.entrySet()) {
            int line = entry.getValue();
            ScriptBreakpoint added = attached.getDebugger().addBreakpoint(entry.getKey(), line == ScriptDebugger.NO_LINE ? breakpoint.line : line);

            breakpoint.applied.add(added);

            if (line != ScriptDebugger.NO_LINE) {
                breakpoint.located.add(added);
            }
        }
    }

    /**
     * Enables the debugger of the attached game while a session has the {@code Debugger} domain enabled; a pause resumes when none has.
     */
    void updateEnabled() {
        InspectedGame current;

        synchronized (this) {
            current = this.game;
        }

        if (current == null) {
            return;
        }

        boolean enabled = this.inspector.hasDebuggerSessions();

        current.getDebugger().setEnabled(enabled);

        if (!enabled) {
            resumeQuietly(current.getDebugger());
        }
    }

    /**
     * Adds a breakpoint, on the session's thread: resolves its lines on the attached game outside the lock, then adds it, again when the
     * inspector attached to another game in between.
     *
     * @param session    the session that sets it
     * @param url        the script name, or {@code null} to match the pattern
     * @param urlPattern the pattern of the script names, or {@code null} with a script name
     * @param line       the line, from 1
     * @param condition  the condition, or {@code null} for none
     * @return the id of the breakpoint
     */
    @NotNull String addBreakpoint(@NotNull InspectorSession session, @Nullable String url, @Nullable Pattern urlPattern, int line,
                                  @Nullable String condition) {
        Breakpoint breakpoint = new Breakpoint(session, url, urlPattern, line, condition);

        while (true) {
            InspectedGame current;

            synchronized (this) {
                current = this.game;
            }

            Map<String, Integer> lines = current == null ? Map.of() : resolveLines(current, breakpoint);

            synchronized (this) {
                if (this.game == current) {
                    String id = Integer.toString(this.nextBreakpointId++);

                    this.breakpoints.put(id, breakpoint);

                    if (current != null) {
                        apply(breakpoint, current, lines);
                    }

                    return id;
                }
            }
        }
    }

    /**
     * Finds the breakpoints of the machine of a breakpoint that sit on a resolved line.
     *
     * @param id the id of the breakpoint
     * @return the breakpoints of the machine, empty if the id names no breakpoint
     */
    synchronized @NotNull List<ScriptBreakpoint> findLocations(@NotNull String id) {
        Breakpoint breakpoint = this.breakpoints.get(id);

        return breakpoint == null ? List.of() : List.copyOf(breakpoint.located);
    }

    /**
     * Removes a breakpoint.
     *
     * @param id the id of the breakpoint
     */
    synchronized void removeBreakpoint(@NotNull String id) {
        Breakpoint breakpoint = this.breakpoints.remove(id);

        if (breakpoint != null) {
            this.unapply(breakpoint);
        }
    }

    /**
     * Removes the breakpoints of a session.
     *
     * @param session the session
     */
    synchronized void removeBreakpoints(@NotNull InspectorSession session) {
        for (Iterator<Breakpoint> iterator = this.breakpoints.values().iterator(); iterator.hasNext(); ) {
            Breakpoint breakpoint = iterator.next();

            if (breakpoint.session == session) {
                iterator.remove();

                this.unapply(breakpoint);
            }
        }
    }

    private void unapply(@NotNull Breakpoint breakpoint) {
        if (this.game != null) {
            for (ScriptBreakpoint applied : breakpoint.applied) {
                this.game.getDebugger().removeBreakpoint(applied);
            }
        }

        breakpoint.clearApplied();
    }

    /**
     * Sets whether the breakpoints pause the code.
     *
     * @param active {@code true} if they pause
     */
    synchronized void setActive(boolean active) {
        this.active = active;

        if (this.game != null) {
            this.game.getDebugger().setBreakpointsActive(active);
        }
    }

    /**
     * Sets which thrown errors pause the code.
     *
     * @param exceptionPause the errors that pause
     */
    synchronized void setExceptionPause(@NotNull ScriptDebugger.ExceptionPause exceptionPause) {
        this.exceptionPause = exceptionPause;

        if (this.game != null) {
            this.game.getDebugger().setExceptionPause(exceptionPause);
        }
    }

    /**
     * Makes the code of the attached game pause at its next line.
     */
    void requestPause() {
        InspectedGame current;

        synchronized (this) {
            current = this.game;
        }

        if (current != null) {
            current.getDebugger().requestPause();
        }
    }

    /**
     * Resumes the paused code of the attached game; does nothing if it is not paused.
     *
     * @param step how the code pauses again
     */
    void resume(@NotNull Step step) {
        InspectedGame current;

        synchronized (this) {
            current = this.game;
        }

        if (current == null) {
            return;
        }

        ScriptDebugger debugger = current.getDebugger();

        switch (step) {
            case NONE -> debugger.resume();
            case INTO -> debugger.stepInto();
            case OVER -> debugger.stepOver();
            case OUT -> debugger.stepOut();
        }
    }

    /**
     * Finds a frame of the pause by the id that the {@code Debugger.paused} event gave it.
     *
     * @param callFrameId the id
     * @return the frame, or {@code null} if the code is not paused or the id names no frame of the pause
     */
    @Nullable ScriptDebugFrame findPausedFrame(@NotNull String callFrameId) {
        ScriptPause current = this.pause;
        String prefix = this.pauseCount + FRAME_ID_SEPARATOR;

        if (current == null || current.isEnded() || !callFrameId.startsWith(prefix)) {
            return null;
        }

        try {
            int index = Integer.parseInt(callFrameId.substring(prefix.length()));

            return index >= 0 && index < current.getFrames().size() ? current.getFrames().get(index) : null;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    /**
     * Called when the code pauses.
     *
     * @param pause the pause
     */
    @Override
    public void onPaused(@NotNull ScriptPause pause) {
        InspectedGame current;

        synchronized (this) {
            current = this.game;
        }

        ScriptDebugger debugger = current == null ? null : current.getDebugger();

        if (current == null || !this.inspector.hasDebuggerSessions() || pause.getFrames().isEmpty()) {
            if (debugger != null) {
                debugger.resume();
            }

            return;
        }

        boolean breakpointPause = pause.getReason() == ScriptPause.Reason.BREAKPOINT;
        List<String> hits = breakpointPause ? this.findHits(current, pause, pause.getFrames().getFirst()) : List.of();

        if (breakpointPause && hits.isEmpty()) {
            debugger.resume();

            return;
        }

        int count = ++this.pauseCount;
        List<String> frameIds = new ArrayList<>();

        for (int index = 0; index < pause.getFrames().size(); index++) {
            frameIds.add(count + FRAME_ID_SEPARATOR + index);
        }

        this.pause = pause;

        String reason = pause.getReason() == ScriptPause.Reason.EXCEPTION ? EXCEPTION_REASON : PAUSE_REASON;

        try {
            current.getConsole().run(true, scope -> {
                for (InspectorSession session : this.inspector.getSessions()) {
                    session.sendPaused(current, pause.getFrames(), frameIds, reason, pause.getException(), hits);
                }

                return null;
            });
        } catch (ScriptException | RuntimeException exception) {
            LOGGER.warning("The DevTools console could not show the pause: {0}", exception.getMessage());

            debugger.resume();

            return;
        }

        this.inspector.runTasks(current);
    }

    /**
     * Finds the breakpoints whose machine breakpoint sits where the fired one of the pause does and whose conditions are true in the paused
     * frame, or that have none.
     */
    private @NotNull List<String> findHits(@NotNull InspectedGame current, @NotNull ScriptPause pause, @NotNull ScriptDebugFrame frame) {
        ScriptBreakpoint fired = pause.getBreakpoint();
        Map<String, Breakpoint> matched = new LinkedHashMap<>();

        if (fired == null) {
            return List.of();
        }

        synchronized (this) {
            for (Map.Entry<String, Breakpoint> entry : this.breakpoints.entrySet()) {
                if (entry.getValue().sitsAt(fired.getFileName(), fired.getLine())) {
                    matched.put(entry.getKey(), entry.getValue());
                }
            }
        }

        List<String> hits = new ArrayList<>();

        for (Map.Entry<String, Breakpoint> entry : matched.entrySet()) {
            String condition = entry.getValue().condition;

            if (condition == null || isConditionMet(current, frame, condition)) {
                hits.add(entry.getKey());
            }
        }

        return hits;
    }

    /**
     * Evaluates the condition of a breakpoint in the scopes of the paused frame, as local code; a condition that throws is false.
     */
    private static boolean isConditionMet(@NotNull InspectedGame current, @NotNull ScriptDebugFrame frame, @NotNull String condition) {
        ScriptDebugger debugger = current.getDebugger();

        try {
            Boolean met = current.getConsole().run(true, scope -> {
                ScriptDebugResult result = debugger.evaluate(frame, "!!(" + condition + "\n)");

                debugger.release(result.getValue());

                return !result.isThrown() && Boolean.TRUE.equals(result.getValue().getPrimitive());
            });

            return Boolean.TRUE.equals(met);
        } catch (ScriptException exception) {
            return false;
        }
    }

    /**
     * Called when the code resumes after a pause.
     */
    @Override
    public void onResumed() {
        InspectedGame current;

        synchronized (this) {
            current = this.game;
        }

        ScriptPause shown = this.pause;

        this.pause = null;

        if (current == null || shown == null) {
            return;
        }

        for (InspectorSession session : this.inspector.getSessions()) {
            session.sendResumed(current.getDebugger());
        }
    }
}
