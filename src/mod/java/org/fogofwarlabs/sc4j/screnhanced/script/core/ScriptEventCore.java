package org.fogofwarlabs.sc4j.screnhanced.script.core;

import org.fogofwarlabs.sc4j.scr.game.extension.simulation.SimulationEvent;
import org.fogofwarlabs.sc4j.scr.game.extension.simulation.UnitDiedEvent;
import org.fogofwarlabs.sc4j.scr.game.unit.Unit;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Defines {@code core.events}: what happened in the simulation, delivered as records at the frame start after it happened.
 * <p>
 * The simulation events wait from the moment they happen ({@link #queue}); each frame start ({@link #startFrame()}) makes the waiting events
 * the frame's events, in the order they happened. {@code getFrameEvents()} returns a new array of the records of the frame's events, read-only
 * plain objects of numbers and booleans: the {@code kind} (the ordinal of {@link ScriptEventKind}), the {@code frame} the event happened in
 * and the event's values ({@link ScriptSimulationUtils}); a death also holds the position the unit had when the event was queued, since the
 * unit is gone by the frame start. Reading does not take the events: every call of a frame returns the same records,
 * and the events that happen meanwhile wait for the next frame start. It works in shared code only. {@code getKindCount()} and
 * {@code getKindName(kind)} name the kinds.
 */
final class ScriptEventCore {
    /**
     * One waiting event, its kind, the frame it happened in and the position of its unit when it was queued.
     */
    private static final class QueuedEvent {
        private final @NotNull ScriptEventKind kind;
        private final @NotNull SimulationEvent event;
        private final int frame;

        private final int positionX;
        private final int positionY;

        private QueuedEvent(@NotNull ScriptEventKind kind, @NotNull SimulationEvent event, int frame, int positionX, int positionY) {
            this.kind  = kind;
            this.event = event;
            this.frame = frame;

            this.positionX = positionX;
            this.positionY = positionY;
        }
    }


    private final @NotNull ScriptGame scriptGame;

    private @NotNull List<QueuedEvent> waiting;
    private @NotNull List<QueuedEvent> frameEvents;

    private @Nullable List<Map<String, Object>> records;

    /**
     * Creates a {@link ScriptEventCore} instance without events.
     *
     * @param scriptGame the game binding
     */
    ScriptEventCore(@NotNull ScriptGame scriptGame) {
        this.scriptGame = scriptGame;

        this.waiting     = new ArrayList<>();
        this.frameEvents = new ArrayList<>();

        this.records = null;
    }

    /**
     * Adds an event to the waiting events with the position of a dying unit; an event of no kind is left out.
     *
     * @param event the event, whose values were captured when it happened
     * @param frame the frame it happened in
     */
    void queue(@NotNull SimulationEvent event, int frame) {
        ScriptEventKind kind = ScriptEventKind.findByEvent(event);

        if (kind == null) {
            return;
        }

        Unit unit = event instanceof UnitDiedEvent died ? died.getUnit().getUnit() : null;

        this.waiting.add(new QueuedEvent(kind, event, frame, unit == null ? 0 : unit.getPositionX(), unit == null ? 0 : unit.getPositionY()));
    }

    /**
     * Makes the waiting events the frame's events.
     */
    void startFrame() {
        List<QueuedEvent> events = this.frameEvents;

        events.clear();

        this.frameEvents = this.waiting;
        this.waiting     = events;
        this.records     = null;
    }

    /**
     * Forgets every event.
     */
    void clear() {
        this.waiting.clear();
        this.frameEvents.clear();

        this.records = null;
    }

    /**
     * Defines the functions of {@code core.events}.
     *
     * @param namespace the namespace
     */
    void define(@NotNull ScriptCoreNamespace namespace) {
        ScriptEventKind[] kinds = ScriptEventKind.values();

        namespace.define("getFrameEvents", 0, call -> {
            this.scriptGame.checkShared();

            return new ArrayList<>(this.getRecords());
        });
        namespace.define("getKindCount", 0, call -> (double) kinds.length);
        namespace.define("getKindName", 1, call -> {
            int kind = ScriptCoreUtils.requireId("event kind", call.getInt(0), kinds.length);

            return kinds[kind].getKindName();
        });
    }

    /**
     * Creates the records of the frame's events once per frame.
     */
    private @NotNull List<Map<String, Object>> getRecords() {
        List<Map<String, Object>> frameRecords = this.records;

        if (frameRecords != null) {
            return frameRecords;
        }

        frameRecords = new ArrayList<>(this.frameEvents.size());

        for (QueuedEvent queued : this.frameEvents) {
            Map<String, Object> record = ScriptSimulationUtils.createEventRecord(this.scriptGame.getUnitPool(), queued.kind, queued.event,
                                                                                 queued.frame, queued.positionX, queued.positionY);

            frameRecords.add(ScriptCoreUtils.freeze(record));
        }

        this.records = frameRecords;

        return frameRecords;
    }
}
