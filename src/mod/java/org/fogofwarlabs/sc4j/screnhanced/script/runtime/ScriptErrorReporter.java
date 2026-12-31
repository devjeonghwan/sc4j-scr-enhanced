package org.fogofwarlabs.sc4j.screnhanced.script.runtime;

import org.fogofwarlabs.sc4j.base.exception.Exceptions;
import org.fogofwarlabs.sc4j.engine.script.ScriptApiDefinition;
import org.fogofwarlabs.sc4j.engine.script.ScriptException;
import org.fogofwarlabs.sc4j.screnhanced.script.ScriptSourceMap;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Writes the script errors that a call of a map script did not catch to the log output, each with its location in the scripts.
 * <p>
 * The location is the innermost location of a module on the stack of the error, the original one when the script holds a source map, such as the
 * TypeScript source line ({@link ScriptSourceMap#readCompiled}). The files of the script API are no modules.
 */
final class ScriptErrorReporter {
    private static final @NotNull String STACK_FRAME_PREFIX = "at ";
    private static final @NotNull String STACK_FILE_START = " (";
    private static final @NotNull String STACK_FILE_END = ")";
    private static final @NotNull String NATIVE_FRAME = "native";
    private static final char LOCATION_SEPARATOR = ':';

    /**
     * Represents the location of a frame of a script stack.
     */
    private static final class StackLocation {
        private final @NotNull String fileName;
        private final int line;

        private StackLocation(@NotNull String fileName, int line) {
            this.fileName = fileName;
            this.line     = line;
        }
    }

    /**
     * Reads the location of a frame of a script stack: {@code at name (file:line:column)} or {@code at file:line:column}.
     *
     * @return the location, or {@code null} if the line is no frame with a location
     */
    private static @Nullable StackLocation readStackLocation(@NotNull String stackLine) {
        String frame = stackLine.trim();

        if (!frame.startsWith(STACK_FRAME_PREFIX)) {
            return null;
        }

        String location = frame.substring(STACK_FRAME_PREFIX.length());
        int fileStart = location.lastIndexOf(STACK_FILE_START);

        if (location.endsWith(STACK_FILE_END) && fileStart >= 0) {
            location = location.substring(fileStart + STACK_FILE_START.length(), location.length() - STACK_FILE_END.length());
        }

        int columnSeparator = location.lastIndexOf(LOCATION_SEPARATOR);
        int lineSeparator = columnSeparator > 0 ? location.lastIndexOf(LOCATION_SEPARATOR, columnSeparator - 1) : -1;

        if (location.equals(NATIVE_FRAME) || lineSeparator <= 0) {
            return null;
        }

        try {
            return new StackLocation(location.substring(0, lineSeparator), Integer.parseInt(location.substring(lineSeparator + 1, columnSeparator)));
        } catch (NumberFormatException exception) {
            return null;
        }
    }


    private final @NotNull ScriptLogOutput logOutput;
    private final @NotNull ScriptSourceMap sourceMap;
    private final @NotNull ScriptApiDefinition definition;
    private final @NotNull String mainName;

    /**
     * Creates a {@link ScriptErrorReporter} instance.
     *
     * @param logOutput  the output of the errors
     * @param sourceMap  the source map of the scripts
     * @param definition the script API, whose files are left out of the locations
     * @param mainName   the name of the main script, which an error of no known module belongs to
     */
    ScriptErrorReporter(@NotNull ScriptLogOutput logOutput, @NotNull ScriptSourceMap sourceMap,
                        @NotNull ScriptApiDefinition definition, @NotNull String mainName) {
        this.logOutput  = logOutput;
        this.sourceMap  = sourceMap;
        this.definition = definition;
        this.mainName   = mainName;
    }


    /**
     * Writes the error of a script exception that ended a call ({@link #report(String, String, String, String)}).
     *
     * @param callName   the name of the call for the log
     * @param moduleName the module the call belongs to, or {@code null} if it is not known
     * @param exception  the script exception
     */
    void report(@NotNull String callName, @Nullable String moduleName, @NotNull ScriptException exception) {
        this.report(callName, moduleName, exception.getMessage(), exception.findScriptStack());
    }

    /**
     * Writes a script error that ended a call: the module is the given one, else the outermost module on the stack, else the main script.
     *
     * @param callName   the name of the call for the log
     * @param moduleName the module the call belongs to, or {@code null} if it is not known
     * @param text       the error as text
     * @param stack      the script stack of the error, or {@code null} if it has none
     */
    void report(@NotNull String callName, @Nullable String moduleName, @NotNull String text, @Nullable String stack) {
        String location = "";
        String outerFileName = null;

        if (stack != null) {
            for (String stackLine : stack.split("\n")) {
                StackLocation frame = readStackLocation(stackLine);

                if (frame == null || this.definition.isHostFile(frame.fileName)) {
                    continue;
                }

                if (outerFileName == null) {
                    String originalLocation = this.sourceMap.findOriginalLocation(frame.fileName, frame.line);

                    location = originalLocation == null ? Exceptions.format(" ({0}:{1})", frame.fileName, frame.line)
                                                        : Exceptions.format(" ({0})", originalLocation);
                }

                outerFileName = frame.fileName;
            }
        }

        String logModuleName = moduleName != null ? moduleName : outerFileName != null ? outerFileName : this.mainName;

        this.logOutput.writeScriptError(logModuleName, Exceptions.format("{0} failed: {1}{2}", callName, text, location), text, stack);
    }
}
