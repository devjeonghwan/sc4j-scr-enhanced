package org.fogofwarlabs.sc4j.screnhanced.script;

import org.fogofwarlabs.sc4j.engine.mod.ModContext;
import org.fogofwarlabs.sc4j.engine.mod.RuntimeStarter;
import org.fogofwarlabs.sc4j.screnhanced.TestModContextUtils;
import org.jetbrains.annotations.NotNull;

import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

/**
 * Runs the script tool ({@link ScriptTool}) with typed arguments and the shared script host of the tests ({@link TestScriptHostUtils}).
 */
final class TestScriptToolUtils {
    /**
     * Runs a command that starts no game.
     *
     * @param output    receives the result lines
     * @param errors    receives the failure messages
     * @param arguments the command and its arguments
     * @return the exit status of the tool
     */
    static int run(@NotNull OutputStream output, @NotNull OutputStream errors, @NotNull String @NotNull ... arguments) {
        Path storageFolder = Path.of(TestModContextUtils.getShared().getFiles().getStorageFolder().getLocation());

        return run(TestModContextUtils.create(storageFolder, RuntimeStarter.unavailable(), arguments), output, errors);
    }

    /**
     * Runs the command of a run.
     *
     * @param context the context of the run, whose arguments are the command and its arguments
     * @param output  receives the result lines
     * @param errors  receives the failure messages
     * @return the exit status of the tool
     */
    static int run(@NotNull ModContext context, @NotNull OutputStream output, @NotNull OutputStream errors) {
        return ScriptTool.run(context, TestScriptHostUtils.getHost(), context.getArguments(),
                              new PrintStream(output, true, StandardCharsets.UTF_8), new PrintStream(errors, true, StandardCharsets.UTF_8));
    }


    private TestScriptToolUtils() {
    }
}
