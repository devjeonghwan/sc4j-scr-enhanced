package org.fogofwarlabs.sc4j.screnhanced.script.runtime;

import org.fogofwarlabs.sc4j.base.exception.Exceptions;
import org.fogofwarlabs.sc4j.engine.script.ScriptMachine;
import org.fogofwarlabs.sc4j.engine.script.ScriptMachineSettings;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;

/**
 * Creates the script machines of the script runtimes and of the script check from one engine script runtime of the process, which opens at
 * the first machine from the wasmtime folder of the system property
 * {@value org.fogofwarlabs.sc4j.engine.script.ScriptRuntime#LIBRARY_PATH_PROPERTY} and stays open for the rest of the process.
 */
public final class ScriptMachineUtils {
    private static @Nullable org.fogofwarlabs.sc4j.engine.script.ScriptRuntime engineRuntime;

    /**
     * Creates a script machine.
     *
     * @param settings the settings of the machine
     * @return the created {@link ScriptMachine} instance
     * @throws IllegalStateException if the engine script runtime cannot be opened
     */
    public static synchronized @NotNull ScriptMachine createMachine(@NotNull ScriptMachineSettings settings) {
        org.fogofwarlabs.sc4j.engine.script.ScriptRuntime runtime = engineRuntime;

        if (runtime == null) {
            try {
                runtime = org.fogofwarlabs.sc4j.engine.script.ScriptRuntime.open();
            } catch (IOException exception) {
                throw Exceptions.newIllegalStateException(exception, "The script host cannot be opened: {0}", exception.getMessage());
            }

            engineRuntime = runtime;
        }

        return runtime.createMachine(settings);
    }


    private ScriptMachineUtils() {
    }
}
