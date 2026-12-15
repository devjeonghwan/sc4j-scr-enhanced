package org.fogofwarlabs.sc4j.screnhanced.script;

import org.fogofwarlabs.sc4j.base.exception.Exceptions;
import org.fogofwarlabs.sc4j.base.exception.IgnoreException;
import org.fogofwarlabs.sc4j.base.work.WorkScope;
import org.fogofwarlabs.sc4j.engine.script.ScriptMachine;
import org.fogofwarlabs.sc4j.engine.script.ScriptMachineSettings;
import org.fogofwarlabs.sc4j.engine.script.ScriptRuntime;
import org.fogofwarlabs.sc4j.screnhanced.script.inspector.ScriptGameInspector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.HashSet;
import java.util.Set;

/**
 * Holds what the scripts of one run share: the run's work scope, the DevTools console of the run's games ({@link ScriptGameInspector}) and
 * the engine script runtime that creates the script machines ({@link #createMachine}). The engine runtime opens at the first machine, from the
 * wasmtime folder of the system property {@code org.fogofwarlabs.sc4j.wasmtime.librarypath}; the machines' threads and the console's server
 * run in the run's work scope.
 * <p>
 * A machine closes through the host ({@link #closeMachine}). The owner of the run closes the host with the run ({@link #close()}); the engine
 * runtime closes then, or, while machines are open, when the last of them closes.
 */
public final class ScriptHost implements AutoCloseable {
    private final @NotNull WorkScope work;
    private final @NotNull ScriptGameInspector inspector;

    private final @NotNull Object lock;
    private final @NotNull Set<@NotNull ScriptMachine> machines;
    private @Nullable ScriptRuntime engineRuntime;
    private boolean closed;

    /**
     * Creates a {@link ScriptHost} instance whose engine script runtime is not open and whose console's server does not run.
     *
     * @param work the work scope of the run
     */
    public ScriptHost(@NotNull WorkScope work) {
        this.work      = work;
        this.inspector = new ScriptGameInspector(work);

        this.lock          = new Object();
        this.machines      = new HashSet<>();
        this.engineRuntime = null;
        this.closed        = false;
    }

    /**
     * @return the work scope of the run
     */
    public @NotNull WorkScope getWork() {
        return this.work;
    }

    /**
     * @return the DevTools console of the run's games
     */
    public @NotNull ScriptGameInspector getInspector() {
        return this.inspector;
    }


    /**
     * Creates a script machine of the engine script runtime, which opens at the first machine. The machine closes through the host
     * ({@link #closeMachine}).
     *
     * @param settings the settings of the machine
     * @return the created {@link ScriptMachine} instance
     * @throws IllegalStateException if the host is closed or the engine script runtime cannot be opened
     */
    public @NotNull ScriptMachine createMachine(@NotNull ScriptMachineSettings settings) {
        synchronized (this.lock) {
            if (this.closed) {
                throw Exceptions.newIllegalStateException("The script host is closed.");
            }

            ScriptRuntime opened = this.engineRuntime;

            if (opened == null) {
                try {
                    opened = ScriptRuntime.open(this.work);
                } catch (IOException exception) {
                    throw Exceptions.newIllegalStateException(exception, "The script host cannot be opened: {0}", exception.getMessage());
                }

                this.engineRuntime = opened;
            }

            ScriptMachine machine = opened.createMachine(settings);

            this.machines.add(machine);

            return machine;
        }
    }

    /**
     * Closes a script machine of the host. Once the host is closed, the last of its machines to close also closes the engine script runtime.
     *
     * @param machine the machine, created by {@link #createMachine}
     * @throws IllegalStateException if a host function of the machine calls it
     */
    public void closeMachine(@NotNull ScriptMachine machine) {
        machine.close();

        synchronized (this.lock) {
            this.machines.remove(machine);

            if (this.closed) {
                this.closeIdleEngineRuntime();
            }
        }
    }


    /**
     * Closes resources.
     * <p>
     * The host creates no machine afterwards and stops the server of its DevTools console. The engine script runtime closes now, or, while
     * machines of the host are open, when the last of them closes ({@link #closeMachine}). A failure is logged.
     */
    @Override
    public void close() {
        IgnoreException.execute(
                this::closeEngineRuntime,
                this.inspector.getInspector()::stop
        );
    }

    /**
     * Marks the host closed and closes the engine script runtime unless a machine of the host is open.
     */
    private void closeEngineRuntime() {
        synchronized (this.lock) {
            this.closed = true;

            this.closeIdleEngineRuntime();
        }
    }

    /**
     * Closes the engine script runtime if it is open and no machine of the host is open.
     */
    private void closeIdleEngineRuntime() {
        ScriptRuntime opened = this.engineRuntime;

        if (opened == null || !this.machines.isEmpty()) {
            return;
        }

        this.engineRuntime = null;

        opened.close();
    }
}
