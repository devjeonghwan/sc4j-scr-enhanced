package org.fogofwarlabs.sc4j.screnhanced.script.core;

import org.fogofwarlabs.sc4j.engine.column.ColumnKey;
import org.fogofwarlabs.sc4j.engine.column.ColumnReset;
import org.fogofwarlabs.sc4j.engine.column.IntColumn;
import org.fogofwarlabs.sc4j.engine.event.EventBus;
import org.fogofwarlabs.sc4j.engine.game.GameDefinition;
import org.fogofwarlabs.sc4j.engine.game.system.SystemContext;
import org.fogofwarlabs.sc4j.engine.lifecycle.UnitSpawnedEvent;
import org.fogofwarlabs.sc4j.engine.state.snapshot.StateSnapshotReader;
import org.fogofwarlabs.sc4j.engine.state.snapshot.StateSnapshotWriter;
import org.fogofwarlabs.sc4j.scr.game.extension.simulation.SimulationUnit;
import org.fogofwarlabs.sc4j.scr.game.state.Game;
import org.fogofwarlabs.sc4j.scr.game.unit.Unit;
import org.fogofwarlabs.sc4j.scr.game.unit.UnitHandle;
import org.fogofwarlabs.sc4j.scr.game.unit.UnitPool;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;

/**
 * The generations of the unit slots that a script sees ({@code core.unit.getGeneration}): the number of units a slot has held, so two units of one
 * slot have different generations. The generation of the unit pool ({@link UnitPool#getGeneration}) has five bits and repeats after
 * {@value #NATIVE_GENERATION_COUNT} units of a slot.
 * <p>
 * The generations are a column of the unit pool ({@link #extendDefinition}), counted for each spawned unit ({@link UnitSpawnedEvent}). The engine
 * writes the column to the state hash and to the game snapshot. A saved game holds it in the save form of the script ({@link #writeSaveForm}).
 */
final class ScriptUnitGenerations {
    /**
     * The number of different generations of the unit pool.
     */
    private static final int NATIVE_GENERATION_COUNT = 32;

    private static final @NotNull ColumnKey<IntColumn> GENERATION = ColumnKey.ofInt("scr-enhanced.unit-generation", 0, ColumnReset.KEEP);

    /**
     * Adds the column of the generations to the unit pool of the games of a definition, and the listener that counts the spawned units.
     *
     * @param definition the open definition builder
     */
    static void extendDefinition(GameDefinition.@NotNull Builder definition) {
        definition.addColumn(Unit.KIND, GENERATION);
        definition.addEventListeners(ScriptUnitGenerations::addListeners);
    }

    private static void addListeners(@NotNull SystemContext context, @NotNull EventBus events) {
        IntColumn column = getColumn(context.require(Game.SYSTEM_KEY));

        events.addListener(UnitSpawnedEvent.TYPE, event -> {
            int index = event.getUnit().getIndex();

            column.set(index, column.get(index) + 1);
        });
    }

    private static @NotNull IntColumn getColumn(@NotNull Game game) {
        return game.getEngineGame().getPool(Unit.KIND).getColumn(GENERATION);
    }


    private final @NotNull Game game;
    private final @NotNull IntColumn column;

    /**
     * Creates a {@link ScriptUnitGenerations} instance on the column of a game.
     *
     * @param game the game, attached to its engine game, whose definition has the column ({@link #extendDefinition})
     */
    ScriptUnitGenerations(@NotNull Game game) {
        this.game   = game;
        this.column = getColumn(game);
    }

    /**
     * Returns the generation of a slot: that of the unit it holds, or of the last unit it held.
     *
     * @param id the slot index, from {@code 1} to the capacity of the unit pool
     * @return the generation, {@code 0} for a slot that has held no unit
     */
    int getGeneration(int id) {
        return this.column.get(id);
    }

    /**
     * Returns the generation of a captured unit. It is counted back from the current generation of the slot by the units that the slot has held
     * since, fewer than {@value #NATIVE_GENERATION_COUNT}.
     *
     * @param unit the captured unit
     * @return the generation that the slot had when the unit was captured
     */
    int getGeneration(@NotNull SimulationUnit unit) {
        UnitPool pool = this.game.getUnitSystem().requireUnitPool();
        int id = unit.getUnit().getIndex();
        int laterUnits = pool.getGeneration(id) - UnitHandle.getGeneration(unit.getHandle(), pool.getCapacity());

        return Math.max(0, this.getGeneration(id) - Math.floorMod(laterUnits, NATIVE_GENERATION_COUNT));
    }


    /**
     * Writes the generation of every slot for a saved game, whose native layout does not hold the column.
     *
     * @param writer the writer of the state
     */
    void writeSaveForm(@NotNull StateSnapshotWriter writer) {
        this.column.writeSnapshot(writer);
    }

    /**
     * Reads the generation of every slot back from a saved game ({@link #writeSaveForm}), after its units were loaded, replacing the current ones.
     *
     * @param reader the reader of the state
     * @throws IOException if the state ends early or holds another number of slots
     */
    void readSaveForm(@NotNull StateSnapshotReader reader) throws IOException {
        this.column.readSnapshot(reader);
    }
}
