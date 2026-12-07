package org.fogofwarlabs.sc4j.screnhanced.script.inspector;

import org.fogofwarlabs.sc4j.base.exception.Exceptions;
import org.fogofwarlabs.sc4j.base.json.JsonWriterUtils;
import org.fogofwarlabs.sc4j.base.log.LogLevel;
import org.fogofwarlabs.sc4j.base.log.Logger;
import org.fogofwarlabs.sc4j.scr.game.state.Game;
import org.fogofwarlabs.sc4j.scr.game.trigger.ScrTriggerContext;
import org.fogofwarlabs.sc4j.screnhanced.script.runtime.ScriptConsole;
import org.fogofwarlabs.sc4j.screnhanced.script.runtime.ScriptLogOutput;
import org.fogofwarlabs.sc4j.screnhanced.script.runtime.ScriptRuntime;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Pattern;

/**
 * Gives Chrome and Edge DevTools a console and a debugger on the script of the running game: a server on {@code 127.0.0.1} that speaks the
 * {@code Runtime} and {@code Debugger} domains of the Chrome DevTools Protocol ({@link InspectorServer}, {@link InspectorSession}).
 * <p>
 * Single-player games and replays are inspectable ({@link #isInspectable}); a game whose type is not known yet and a live multiplayer game are
 * not. The script runtime of a game moves to the debug build at its first frame start only while the server runs and the game is inspectable
 * ({@link #isDebuggable}), so that a live multiplayer game always runs the release build. The inspector attaches to the inspectable game
 * whose debuggable script runtime calls {@link #onFrameStarted} while the server runs, and leaves the previous one. Console code of DevTools
 * waits in a queue until the game thread calls {@link #onFrameStarted}, at the frame start, after the script's frame, or until a pause of the
 * debugger ({@link InspectorDebugger}); it runs there and its answer goes back on the session's thread. A single-player game
 * ({@link #isSharedGame}) has a context of shared code, the default one, and a context of local code; a replay has only the local context, so
 * that the console cannot make the replay differ from the game. The log output of a game ({@link #createLogOutput}) sends the script's
 * {@code log} messages and errors of the attached game to the sessions.
 * <p>
 * The game thread calls {@link #onFrameStarted}, {@link #onFramePlayed} and the log outputs; any thread calls {@link #start} and
 * {@link #stop}.
 */
public final class ScriptInspector {
    /**
     * The default port of the server, next to the ports of the Node.js inspector (9229) and of Chrome's remote debugging (9222).
     */
    public static final int DEFAULT_PORT = 9339;
    /**
     * The address the server listens on.
     */
    public static final @NotNull String HOST = "127.0.0.1";
    /**
     * The system property whose port starts the server of {@link #getShared()}; internal: {@code run --inspect} sets it for the client it
     * starts.
     */
    public static final @NotNull String PORT_PROPERTY = "sc4j.scr-enhanced.inspect";

    /**
     * The time a request waits for a frame or a pause before it is answered with an error, while the game runs no frame or has ended.
     */
    static final long TASK_TIMEOUT_NANOSECONDS = 5_000_000_000L;
    /**
     * The address of the DevTools frontend for Node.js, without the server's address, which follows it.
     */
    static final @NotNull String FRONTEND_URL = "devtools://devtools/bundled/js_app.html?experiments=true&v8only=true&ws=";

    private static final @NotNull Logger LOGGER = Logger.of(ScriptInspector.class);
    private static final @NotNull ScriptInspector SHARED = createShared();

    /**
     * The time the message area shows the console's address.
     */
    private static final int ANNOUNCE_MILLISECONDS = 20_000;

    private static final @NotNull String ERROR_CLASS = "Error";
    private static final @NotNull Pattern ERROR_NAME = Pattern.compile("[A-Za-z_$][\\w$]*");

    /**
     * @return the inspector of the client, which the games share; its server runs when {@value #PORT_PROPERTY} names a port
     */
    public static @NotNull ScriptInspector getShared() {
        return SHARED;
    }

    private static @NotNull ScriptInspector createShared() {
        ScriptInspector inspector = new ScriptInspector();
        String port = System.getProperty(PORT_PROPERTY);

        if (port != null) {
            try {
                inspector.start(Integer.parseInt(port));
            } catch (IOException | NumberFormatException exception) {
                LOGGER.warning("The DevTools console cannot use port {0}: {1}", port, exception.getMessage());
            }
        }

        return inspector;
    }

    /**
     * Tells whether the console of a game runs shared code by default: in a single-player game, which has no peer whose game could differ.
     * Replays run local code only.
     *
     * @param game the game
     * @return {@code true} if the game is a live single-player game, {@code false} otherwise
     */
    public static boolean isSharedGame(@NotNull Game game) {
        ScrTriggerContext triggers = game.getTriggerContext();

        return !game.isReplayPlayback() && triggers != null && triggers.getMultiplayerSession() == 0;
    }

    /**
     * Tells whether the inspector may attach to a game: a replay or a single-player game, so that no player's debugger or console can make the
     * game differ between the players. A live game without a trigger context, whose type is not known yet, is not inspectable.
     *
     * @param game the game
     * @return {@code true} if the game is a replay or a single-player game, {@code false} otherwise
     */
    public static boolean isInspectable(@NotNull Game game) {
        ScrTriggerContext triggers = game.getTriggerContext();

        return game.isReplayPlayback() || triggers != null && triggers.getMultiplayerSession() == 0;
    }


    private final @NotNull Object lock;

    private final @NotNull List<InspectorSession> sessions;
    private final @NotNull Queue<InspectorTask> tasks;

    /**
     * The objects of the log messages, which give no object an id.
     */
    private final @NotNull InspectorObjects logObjects;
    private final @NotNull InspectorDebugger debugger;

    private volatile @Nullable InspectorServer server;
    private volatile @Nullable InspectedGame inspected;

    private int nextContextId;

    /**
     * Creates a {@link ScriptInspector} instance whose server does not run.
     */
    public ScriptInspector() {
        this.lock = new Object();

        this.sessions = new CopyOnWriteArrayList<>();
        this.tasks    = new ConcurrentLinkedQueue<>();

        this.logObjects = new InspectorObjects();
        this.debugger   = new InspectorDebugger(this);

        this.server    = null;
        this.inspected = null;

        this.nextContextId = 1;
    }

    /**
     * @return {@code true} if the server runs, {@code false} otherwise
     */
    public boolean isRunning() {
        return this.server != null;
    }

    /**
     * Tells whether the script runtime of a game runs on the debug build: while the server runs, for an inspectable game
     * ({@link #isInspectable}).
     *
     * @param game the game
     * @return {@code true} if the server runs and the game is inspectable, {@code false} otherwise
     */
    public boolean isDebuggable(@NotNull Game game) {
        return this.isRunning() && isInspectable(game);
    }

    /**
     * @return the port the server listens on, or {@code -1} if it does not run
     */
    public int getPort() {
        InspectorServer current = this.server;

        return current == null ? -1 : current.getPort();
    }

    /**
     * @return the address of the DevTools frontend on the server, or {@code null} if it does not run
     */
    public @Nullable String getFrontendUrl() {
        InspectorServer current = this.server;

        return current == null ? null : FRONTEND_URL + HOST + ":" + current.getPort() + "/" + current.getTargetId();
    }

    /**
     * @return the attached game, or {@code null} if the inspector is attached to none
     */
    @Nullable InspectedGame getInspected() {
        return this.inspected;
    }

    /**
     * @return the debugger of the attached game
     */
    @NotNull InspectorDebugger getDebugger() {
        return this.debugger;
    }

    /**
     * @return the sessions of the server
     */
    @NotNull List<InspectorSession> getSessions() {
        return this.sessions;
    }

    /**
     * @return {@code true} if a session receives the {@code Debugger} events, {@code false} otherwise
     */
    boolean hasDebuggerSessions() {
        for (InspectorSession session : this.sessions) {
            if (session.isDebuggerEnabled()) {
                return true;
            }
        }

        return false;
    }


    /**
     * Starts the server on a port of {@value #HOST}, after stopping a server that runs on another port.
     *
     * @param port the port, or {@code 0} for a free one
     * @return the port the server listens on
     * @throws IOException if the server cannot listen on the port
     */
    public int start(int port) throws IOException {
        synchronized (this.lock) {
            InspectorServer current = this.server;

            if (current != null && (port == 0 || current.getPort() == port)) {
                return current.getPort();
            }

            this.stop();

            InspectorServer started = InspectorServer.start(this, port, UUID.randomUUID().toString());

            this.server = started;

            LOGGER.info("DEVTOOLS CONSOLE: {0}", this.getFrontendUrl());

            return started.getPort();
        }
    }

    /**
     * Stops the server and closes its sessions; the inspector leaves the attached game, whose pause resumes.
     */
    public void stop() {
        synchronized (this.lock) {
            InspectorServer current = this.server;

            if (current == null) {
                return;
            }

            this.server    = null;
            this.inspected = null;

            current.close();

            for (InspectorSession session : this.sessions) {
                session.close();
            }

            this.sessions.clear();
            this.tasks.clear();
        }

        this.debugger.detach();
    }

    /**
     * Called at each frame start of a game with a script, after the script's frame, on the game thread: attaches the inspector to the game when
     * it is attached to another one and the runtime is debuggable, then runs the requests that wait.
     *
     * @param game    the game
     * @param runtime the script runtime of the game, started
     */
    public void onFrameStarted(@NotNull Game game, @NotNull ScriptRuntime runtime) {
        if (this.server == null) {
            return;
        }

        InspectedGame current = this.inspected;

        if (current == null || current.getRuntime() != runtime) {
            current = this.attach(game, runtime);

            if (current == null) {
                return;
            }
        }

        this.runTasks(current);
    }

    /**
     * Runs the requests that wait, on the game thread or within a pause of the debugger.
     *
     * @param game the attached game
     */
    void runTasks(@NotNull InspectedGame game) {
        for (InspectorTask task = this.tasks.poll(); task != null; task = this.tasks.poll()) {
            if (task.claim()) {
                task.getSession().runTask(task, game);
            }
        }
    }

    /**
     * Adds a request that runs on the game thread at the next frame start, or at once within the pause when the debugger pauses the game.
     *
     * @param task the request
     */
    void queue(@NotNull InspectorTask task) {
        this.tasks.add(task);

        InspectedGame current = this.inspected;

        if (current != null && current.getDebugger().isPaused()) {
            try {
                current.getDebugger().runInPause(() -> this.runTasks(current));
            } catch (IllegalStateException exception) {
                // The machine closed during the pause; the request times out.
            }
        }
    }

    /**
     * Called after each frame the client plays, on the game thread: the message area of the attached game shows the console's address once.
     *
     * @param runtime the script runtime of the game
     */
    public void onFramePlayed(@NotNull ScriptRuntime runtime) {
        InspectedGame current = this.inspected;

        if (current == null || current.getRuntime() != runtime || current.isAnnounced()) {
            return;
        }

        current.setAnnounced();
        current.getGame().getInterfaceLink().getMessageLines().writeGameMessage(this.createAnnouncement(current).getBytes(StandardCharsets.UTF_8),
                                                                                ANNOUNCE_MILLISECONDS);
    }

    private @NotNull String createAnnouncement(@NotNull InspectedGame game) {
        String code = game.isShared() ? "shared code" : "local code";

        return Exceptions.format("DevTools console: {0}:{1}, {2}", HOST, Integer.toString(this.getPort()), code);
    }

    /**
     * Attaches the inspector to a game: creates the execution contexts, attaches the debugger and tells the sessions that the contexts
     * changed.
     *
     * @param game    the game
     * @param runtime the script runtime of the game
     * @return the attached game, or {@code null} if the game is not inspectable or its runtime is not debuggable
     */
    private @Nullable InspectedGame attach(@NotNull Game game, @NotNull ScriptRuntime runtime) {
        synchronized (this.lock) {
            InspectorServer current = this.server;
            ScriptConsole console = runtime.getConsole();

            if (current == null || console == null || !isInspectable(game)) {
                return null;
            }

            InspectedGame attached = new InspectedGame(game, runtime, console, isSharedGame(game), this.nextContextId, current.getTargetId());

            this.nextContextId += attached.getContexts().size();
            this.inspected = attached;

            this.debugger.attach(attached);

            for (InspectorSession session : this.sessions) {
                session.onGameAttached(attached);
            }

            LOGGER.info("DEVTOOLS CONSOLE: {0} ({1})", this.getFrontendUrl(), attached.isShared() ? "shared and local code" : "local code");

            return attached;
        }
    }

    /**
     * Adds a session of the server.
     *
     * @param session the session
     */
    void addSession(@NotNull InspectorSession session) {
        this.sessions.add(session);
    }

    /**
     * Removes a closed session with its breakpoints; a pause resumes when no session debugs any more.
     *
     * @param session the session
     */
    void removeSession(@NotNull InspectorSession session) {
        this.sessions.remove(session);
        this.debugger.removeBreakpoints(session);
        this.debugger.updateEnabled();
    }

    /**
     * Enables the {@code Runtime} events of a session and sends it the execution contexts of the attached game, together, so that no change of
     * the game comes between them.
     *
     * @param session the session
     */
    void enableRuntime(@NotNull InspectorSession session) {
        synchronized (this.lock) {
            session.setRuntimeEnabled(true);

            InspectedGame current = this.inspected;

            if (current != null) {
                session.sendContexts(current);
            }
        }
    }

    /**
     * Enables the {@code Debugger} events of a session and sends it the scripts of the attached game, together, so that no change of the game
     * comes between them; the debugger of the game pauses from then on.
     *
     * @param session the session
     */
    void enableDebugger(@NotNull InspectorSession session) {
        synchronized (this.lock) {
            session.setDebuggerEnabled(true);

            InspectedGame current = this.inspected;

            if (current != null) {
                session.sendScripts(current);
            }
        }

        this.debugger.updateEnabled();
    }

    /**
     * Creates the log output of a game's script runtime: it writes to the SC:R Enhanced log and, while the inspector is attached to the game,
     * sends each message to the sessions as a console message and each uncaught script error as an exception.
     *
     * @param game the game
     * @return the created {@link ScriptLogOutput} instance
     */
    public @NotNull ScriptLogOutput createLogOutput(@NotNull Game game) {
        return new ScriptLogOutput() {
            /**
             * Writes one message.
             *
             * @param level      the message level
             * @param moduleName the name of the module that the message belongs to
             * @param message    the message
             */
            @Override
            public void write(@NotNull LogLevel level, @NotNull String moduleName, @NotNull String message) {
                ScriptRuntime.LOGGER_OUTPUT.write(level, moduleName, message);
                ScriptInspector.this.sendLogMessage(game, level, moduleName, message);
            }

            /**
             * Writes the message of a script error that a call did not catch, with the error itself.
             *
             * @param moduleName the name of the module that the message belongs to
             * @param message    the message, with the script location of the error
             * @param errorText  the error as text: its name and message
             * @param stack      the script stack of the error, or {@code null} if it has none
             */
            @Override
            public void writeScriptError(@NotNull String moduleName, @NotNull String message, @NotNull String errorText, @Nullable String stack) {
                ScriptRuntime.LOGGER_OUTPUT.writeScriptError(moduleName, message);
                ScriptInspector.this.sendScriptError(game, errorText, stack);
            }
        };
    }

    private void sendLogMessage(@NotNull Game game, @NotNull LogLevel level, @NotNull String moduleName, @NotNull String message) {
        InspectedGame current = this.inspected;

        if (current == null || current.getGame() != game) {
            return;
        }

        Map<String, Object> text = new LinkedHashMap<>();
        Map<String, Object> parameters = new LinkedHashMap<>();

        text.put("type", "string");
        text.put("value", moduleName + ": " + message);

        parameters.put("type", switch (level) {
            case ERROR -> "error";
            case WARNING -> "warning";
            case DEBUG, TRACE -> "debug";
            default -> "log";
        });
        parameters.put("args", List.of(text));
        parameters.put("executionContextId", current.getContexts().getFirst().getId());
        parameters.put("timestamp", (double) System.currentTimeMillis());

        this.sendEvent("Runtime.consoleAPICalled", parameters);
    }

    private void sendScriptError(@NotNull Game game, @NotNull String errorText, @Nullable String stack) {
        InspectedGame current = this.inspected;

        if (current == null || current.getGame() != game) {
            return;
        }

        int nameEnd = errorText.indexOf(':');
        String className = nameEnd > 0 && ERROR_NAME.matcher(errorText.substring(0, nameEnd)).matches() ? errorText.substring(0, nameEnd)
                                                                                                         : ERROR_CLASS;
        Map<String, Object> details = this.logObjects.createErrorDetails(className, stack == null ? errorText : errorText + "\n" + stack);
        Map<String, Object> parameters = new LinkedHashMap<>();

        details.put("executionContextId", current.getContexts().getFirst().getId());
        parameters.put("timestamp", (double) System.currentTimeMillis());
        parameters.put("exceptionDetails", details);

        this.sendEvent("Runtime.exceptionThrown", parameters);
    }

    private void sendEvent(@NotNull String method, @NotNull Map<String, Object> parameters) {
        Map<String, Object> event = new LinkedHashMap<>();

        event.put("method", method);
        event.put("params", parameters);

        String text = JsonWriterUtils.write(event);

        for (InspectorSession session : this.sessions) {
            if (session.isRuntimeEnabled()) {
                session.sendText(text);
            }
        }
    }
}
