package org.fogofwarlabs.sc4j.screnhanced.script.runtime;

import org.fogofwarlabs.sc4j.base.exception.Exceptions;
import org.fogofwarlabs.sc4j.base.work.WorkScope;
import org.fogofwarlabs.sc4j.engine.script.ScriptMachine;
import org.fogofwarlabs.sc4j.engine.script.ScriptMachineSettings;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Creates the script machines of the script runtimes and of the script check from one engine script runtime per work scope, which opens at the
 * first machine of the scope from the wasmtime folder of the system property {@code org.fogofwarlabs.sc4j.wasmtime.librarypath}; the machines'
 * threads run in that scope. The runtime of a closed scope is closed at a later machine's creation once all its machines are closed.
 */
public final class ScriptMachineUtils {
    private static final @NotNull Map<WorkScope, org.fogofwarlabs.sc4j.engine.script.ScriptRuntime> ENGINE_RUNTIMES = new IdentityHashMap<>();

    /**
     * Creates a script machine.
     *
     * @param work     the work scope of the machine's thread, such as the mod run's scope
     * @param settings the settings of the machine
     * @return the created {@link ScriptMachine} instance
     * @throws IllegalStateException if the engine script runtime cannot be opened or the scope is closed
     */
    public static synchronized @NotNull ScriptMachine createMachine(@NotNull WorkScope work, @NotNull ScriptMachineSettings settings) {
        closeEndedRuntimes();

        org.fogofwarlabs.sc4j.engine.script.ScriptRuntime runtime = ENGINE_RUNTIMES.get(work);

        if (runtime == null) {
            try {
                runtime = org.fogofwarlabs.sc4j.engine.script.ScriptRuntime.open(work);
            } catch (IOException exception) {
                throw Exceptions.newIllegalStateException(exception, "The script host cannot be opened: {0}", exception.getMessage());
            }

            ENGINE_RUNTIMES.put(work, runtime);
        }

        return runtime.createMachine(settings);
    }

    /**
     * Closes and forgets the engine script runtimes whose work scope is closed and whose machines are all closed.
     */
    private static void closeEndedRuntimes() {
        Iterator<Map.Entry<WorkScope, org.fogofwarlabs.sc4j.engine.script.ScriptRuntime>> entries = ENGINE_RUNTIMES.entrySet().iterator();

        while (entries.hasNext()) {
            Map.Entry<WorkScope, org.fogofwarlabs.sc4j.engine.script.ScriptRuntime> entry = entries.next();

            if (!entry.getKey().isClosed()) {
                continue;
            }

            try {
                entry.getValue().close();
            } catch (IllegalStateException exception) {
                continue;
            }

            entries.remove();
        }
    }


    private ScriptMachineUtils() {
    }
}
