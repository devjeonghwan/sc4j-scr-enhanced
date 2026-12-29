package org.fogofwarlabs.sc4j.screnhanced.script;

import org.fogofwarlabs.sc4j.base.exception.Exceptions;
import org.fogofwarlabs.sc4j.base.file.LocalFile;
import org.fogofwarlabs.sc4j.base.file.LocalFolder;
import org.fogofwarlabs.sc4j.engine.mod.ModContext;
import org.fogofwarlabs.sc4j.engine.mod.ProgramArguments;
import org.fogofwarlabs.sc4j.engine.mod.StartedRuntime;
import org.fogofwarlabs.sc4j.engine.script.inspector.ScriptInspector;
import org.fogofwarlabs.sc4j.scr.client.glue.lobby.FileBrowserScreen;
import org.fogofwarlabs.sc4j.screnhanced.script.inspector.ScriptGameInspector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.PrintStream;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The command line tool of SC:R Enhanced Script.
 * <p>
 * Commands:
 * <ul>
 * <li>{@code init <folder> [--ts]} writes a new script folder, with {@code --ts} a TypeScript project ({@link ScriptProjectUtils});</li>
 * <li>{@code check <folder>} prints one line per finding of a script folder ({@link ScriptCheckUtils});</li>
 * <li>{@code pack <map> --script <folder> -o <output> [--protect [--source-map <file>]] [--compatibility <mark>]} writes the map with the
 * package of the script folder to the output file: the bytes of the map followed by the script trailer ({@link ScriptStorageUtils}), which
 * replaces an old one. A script keeps the source map file that tsc wrote for it inside ({@link ScriptPackage#readFolder}), shrunk to its
 * lines ({@link ScriptCompiledMapUtils#shrinkMap}). With {@code --protect} the scripts are packed in protected form without their source
 * maps ({@link ScriptProtector}), and {@code --source-map} writes the source map of the protected scripts and their sources to a file,
 * which {@code trace} reads; the map does not hold it;</li>
 * <li>{@code unpack <map> -o <folder>} writes the package of the map to the folder, which must be absent or hold only hidden entries, and
 * refuses a protected map;</li>
 * <li>{@code trace <source map> --at <script>:<line>} prints the original location of a location of a protected script, and
 * {@code trace <source map> --log <file>} prints the file, such as a player's log, with the original locations;</li>
 * <li>{@code run <map> --script <folder> [--melee] [--lan] [--watch] [--inspect[=<port>]]} packs the script folder, with whole source maps,
 * into a copy of the map and starts a new run of SC:R Enhanced on it until the game ends ({@link ScriptRunner}): as a melee game with
 * {@code --melee}, else as a Use Map Settings game; hosted as a LAN game with {@code --lan}; packing again on every change of the folder
 * with {@code --watch}; with the DevTools console on the port, by default {@value ScriptGameInspector#DEFAULT_PORT}, with
 * {@code --inspect}, which {@code --lan} refuses.</li>
 * </ul>
 * <p>
 * The compatibility mark of {@code pack} ({@link ScriptCompatibility}) is the one of {@code --compatibility}, else that of the manifest;
 * with {@code auto} the scan of the scripts picks it ({@link ScriptCompatibilityScan}). The name of the output file has to fit the mark: it
 * ends with {@value ScriptCompatibility#ENHANCED_MAP_EXTENSION} for an {@code enhanced-only} map, with {@code .scm} or {@code .scx} for a
 * {@code compatible} one. {@code pack} prints the file it wrote, the mark and its reasons.
 */
public final class ScriptTool {
    /**
     * The command that writes a new script folder.
     */
    public static final @NotNull String INIT_COMMAND = "init";
    /**
     * The command that checks a script folder.
     */
    public static final @NotNull String CHECK_COMMAND = "check";
    /**
     * The command that packs a script folder into a map.
     */
    public static final @NotNull String PACK_COMMAND = "pack";
    /**
     * The command that unpacks the script package of a map into a folder.
     */
    public static final @NotNull String UNPACK_COMMAND = "unpack";
    /**
     * The command that maps locations of protected scripts back to the original ones with a source map.
     */
    public static final @NotNull String TRACE_COMMAND = "trace";
    /**
     * The command that runs SC:R Enhanced on a map with a script folder.
     */
    public static final @NotNull String RUN_COMMAND = "run";
    /**
     * The option of {@value #INIT_COMMAND} that writes a TypeScript project.
     */
    public static final @NotNull String TYPESCRIPT_OPTION = "--ts";
    /**
     * The option that names the script folder of {@value #PACK_COMMAND} and {@value #RUN_COMMAND}.
     */
    public static final @NotNull String SCRIPT_OPTION = "--script";
    /**
     * The option that names the output file of {@value #PACK_COMMAND} and the output folder of {@value #UNPACK_COMMAND}.
     */
    public static final @NotNull String OUTPUT_OPTION = "-o";
    /**
     * The option of {@value #PACK_COMMAND} that packs a protected map.
     */
    public static final @NotNull String PROTECT_OPTION = "--protect";
    /**
     * The option of {@value #PACK_COMMAND} that names the file of a protected map's source map.
     */
    public static final @NotNull String SOURCE_MAP_OPTION = "--source-map";
    /**
     * The option of {@value #PACK_COMMAND} that names the compatibility mark of the map: {@code enhanced-only}, {@code compatible} or
     * {@code auto}, over that of the manifest.
     */
    public static final @NotNull String COMPATIBILITY_OPTION = "--compatibility";
    /**
     * The option of {@value #TRACE_COMMAND} that names one location {@code <script>:<line>}.
     */
    public static final @NotNull String AT_OPTION = "--at";
    /**
     * The option of {@value #TRACE_COMMAND} that names a file whose locations are mapped.
     */
    public static final @NotNull String LOG_OPTION = "--log";
    /**
     * The option of {@value #RUN_COMMAND} that starts the map as a melee game instead of a Use Map Settings game.
     */
    public static final @NotNull String MELEE_OPTION = "--melee";
    /**
     * The option of {@value #RUN_COMMAND} that hosts the game as a LAN game, which runs with the rules of a network game.
     */
    public static final @NotNull String LAN_OPTION = "--lan";
    /**
     * The option of {@value #RUN_COMMAND} that packs again on every change of the script folder.
     */
    public static final @NotNull String WATCH_OPTION = "--watch";
    /**
     * The option of {@value #RUN_COMMAND} that switches the DevTools console on, at the default port or, as {@code --inspect=<port>}, at a
     * port; a LAN run refuses it.
     */
    public static final @NotNull String INSPECT_OPTION = "--inspect";
    /**
     * The usage line.
     */
    public static final @NotNull String USAGE = "Usage: init <folder> [--ts] | check <folder> | " +
                                                "pack <map> --script <folder> -o <output> [--protect [--source-map <file>]] " +
                                                "[--compatibility enhanced-only|compatible|auto] | " +
                                                "unpack <map> -o <folder> | " +
                                                "trace <source map> --at <script>:<line> | trace <source map> --log <file> | " +
                                                "run <map> --script <folder> [--melee] [--lan] [--watch] [--inspect[=<port>]]";

    private static final int COMMAND_ARGUMENT = 0;
    private static final int PATH_ARGUMENT = 1;
    private static final int FIRST_OPTION_ARGUMENT = 2;
    private static final int SUCCESS_EXIT = 0;
    private static final int FAILURE_EXIT = 1;
    private static final char LOCATION_SEPARATOR = ':';
    private static final char OPTION_VALUE_SEPARATOR = '=';
    /**
     * The most reasons of each kind that {@value #PACK_COMMAND} prints for its compatibility mark.
     */
    private static final int MAXIMUM_PRINTED_REASONS = 5;
    /**
     * The milliseconds between two looks at the script folder while the game runs.
     */
    private static final long WATCH_INTERVAL_MILLISECONDS = 500;

    /**
     * Runs one command.
     *
     * @param context   the context of the tool's run
     * @param host      the script host that creates the script machines of the command
     * @param arguments the command and its arguments
     * @param output    the stream of the result lines
     * @param errors    the stream of the failure messages
     * @return {@code 0} if the command ran ({@value #CHECK_COMMAND}: found no error; {@value #RUN_COMMAND}: the game ended normally), {@code 1} otherwise
     */
    public static int run(@NotNull ModContext context, @NotNull ScriptHost host, @NotNull ProgramArguments arguments,
                          @NotNull PrintStream output, @NotNull PrintStream errors) {
        List<String> texts = arguments.getTexts();

        try {
            if (texts.size() <= PATH_ARGUMENT) {
                throw Exceptions.newIllegalArgumentException("A command and a path are needed.");
            }

            String command = texts.get(COMMAND_ARGUMENT);
            String path = texts.get(PATH_ARGUMENT);

            return switch (command) {
                case INIT_COMMAND -> runInit(arguments, arguments.getSaveFolder(path), output);
                case CHECK_COMMAND -> runCheck(host, arguments, arguments.getFolder(path), output);
                case PACK_COMMAND -> runPack(arguments, requireMap(arguments.getFile(path)), output);
                case UNPACK_COMMAND -> runUnpack(arguments, requireMap(arguments.getFile(path)), output);
                case TRACE_COMMAND -> runTrace(arguments, arguments.getFile(path), output);
                case RUN_COMMAND -> runGame(context, arguments, requireMap(arguments.getFile(path)), output, errors);
                default -> throw Exceptions.newIllegalArgumentException("Unknown command {0}: expected {1}, {2}, {3}, {4}, {5} or {6}.", command,
                                                                        INIT_COMMAND, CHECK_COMMAND, PACK_COMMAND, UNPACK_COMMAND, TRACE_COMMAND,
                                                                        RUN_COMMAND);
            };
        } catch (IllegalArgumentException exception) {
            errors.println(exception.getMessage());
            errors.println(USAGE);

            return FAILURE_EXIT;
        } catch (IOException exception) {
            errors.println(exception.getMessage());

            return FAILURE_EXIT;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            errors.println("The run was interrupted.");

            return FAILURE_EXIT;
        }
    }

    private static @NotNull LocalFile requireMap(@NotNull LocalFile map) throws IOException {
        if (!map.exists()) {
            throw Exceptions.newIOException("The map {0} is not a file.", map);
        }

        return map;
    }

    /**
     * Writes a new script folder, or with {@value #TYPESCRIPT_OPTION} a TypeScript project.
     */
    private static int runInit(@NotNull ProgramArguments arguments, @NotNull LocalFolder folder, @NotNull PrintStream output) throws IOException {
        if (readOptions(arguments, List.of(), List.of(TYPESCRIPT_OPTION), List.of()).containsKey(TYPESCRIPT_OPTION)) {
            ScriptProjectUtils.writeTypeScriptProject(folder);
            output.println(Exceptions.format("Wrote the TypeScript project {0}; its script folder is {1}.", folder,
                                             folder.getFolder(ScriptProjectUtils.SCRIPT_FOLDER)));

            return SUCCESS_EXIT;
        }

        ScriptProjectUtils.writeProject(folder);
        output.println(Exceptions.format("Wrote the script folder {0}.", folder));

        return SUCCESS_EXIT;
    }

    private static int runCheck(@NotNull ScriptHost host, @NotNull ProgramArguments arguments, @NotNull LocalFolder folder,
                                @NotNull PrintStream output) throws IOException {
        readOptions(arguments, List.of(), List.of(), List.of());

        List<ScriptFinding> findings = ScriptCheckUtils.check(host, folder);

        for (ScriptFinding finding : findings) {
            output.println(finding);
        }

        if (findings.isEmpty()) {
            output.println(Exceptions.format("No problems in {0}.", folder));
        }

        return ScriptCheckUtils.countErrors(findings) == 0 ? SUCCESS_EXIT : FAILURE_EXIT;
    }

    /**
     * Packs the script folder into the map, with the source maps of the scripts shrunk to their lines, into the output file, whose extension has
     * to fit the compatibility mark ({@value #COMPATIBILITY_OPTION}, else the manifest's, scanned with {@code auto}); with
     * {@value #PROTECT_OPTION} it protects the scripts and writes the source map of the protected scripts and of their compiled sources to the
     * file of {@value #SOURCE_MAP_OPTION}, if it is given.
     */
    private static int runPack(@NotNull ProgramArguments arguments, @NotNull LocalFile map, @NotNull PrintStream output) throws IOException {
        List<String> options = List.of(SCRIPT_OPTION, OUTPUT_OPTION);
        Map<String, String> values = readOptions(arguments, List.of(SCRIPT_OPTION, OUTPUT_OPTION, SOURCE_MAP_OPTION, COMPATIBILITY_OPTION),
                                                 List.of(PROTECT_OPTION), options);

        if (values.containsKey(SOURCE_MAP_OPTION) && !values.containsKey(PROTECT_OPTION)) {
            throw Exceptions.newIllegalArgumentException("The option {0} needs {1}.", SOURCE_MAP_OPTION, PROTECT_OPTION);
        }

        ScriptPackage scriptPackage = ScriptCompiledMapUtils.shrinkMaps(ScriptPackage.readFolder(arguments.getFolder(values.get(SCRIPT_OPTION))));
        byte[] mapFile = map.readAllBytes();
        ScriptCompatibility mark = values.containsKey(COMPATIBILITY_OPTION) ? readCompatibility(values.get(COMPATIBILITY_OPTION))
                                                                            : scriptPackage.getManifest().getCompatibility();
        ScriptCompatibilityScan scan = mark == ScriptCompatibility.ENHANCED_ONLY ? null : ScriptCompatibilityScan.scan(scriptPackage);
        ScriptCompatibility compatibility = mark == ScriptCompatibility.AUTO && scan != null ? scan.getCompatibility() : mark;
        LocalFile outputFile = arguments.getSaveFile(values.get(OUTPUT_OPTION));

        requireExtension(outputFile, compatibility);

        if (!values.containsKey(PROTECT_OPTION)) {
            outputFile.write(ScriptStorageUtils.writePackage(mapFile, map.getLocation(), scriptPackage));
            printPacked(output, scriptPackage, outputFile);
            printCompatibility(output, values.containsKey(COMPATIBILITY_OPTION), mark, compatibility, scan);

            return SUCCESS_EXIT;
        }

        ScriptSourceMap sourceMap = ScriptSourceMap.readCompiled(scriptPackage.getScripts());
        ScriptPackage protectedPackage = ScriptProtector.protectPackage(scriptPackage, sourceMap);
        LocalFile sourceMapFile = values.containsKey(SOURCE_MAP_OPTION) ? arguments.getSaveFile(values.get(SOURCE_MAP_OPTION)) : null;

        outputFile.write(ScriptStorageUtils.writePackage(mapFile, map.getLocation(), protectedPackage, true));

        if (sourceMapFile != null) {
            sourceMap.write(sourceMapFile);
        }

        printPacked(output, protectedPackage, outputFile);
        printCompatibility(output, values.containsKey(COMPATIBILITY_OPTION), mark, compatibility, scan);
        output.println(sourceMapFile == null
                       ? Exceptions.format("The map is protected. Wrote no source map; {0} <file> writes the one that {1} needs.", SOURCE_MAP_OPTION,
                                           TRACE_COMMAND)
                       : Exceptions.format("The map is protected. Wrote the source map {0}; the map does not hold it.", sourceMapFile));

        return SUCCESS_EXIT;
    }

    private static @NotNull ScriptCompatibility readCompatibility(@NotNull String name) {
        ScriptCompatibility compatibility = ScriptCompatibility.findByName(name);

        if (compatibility == null) {
            throw Exceptions.newIllegalArgumentException("The mark {0} of {1} is not {2}, {3} or {4}.", name, COMPATIBILITY_OPTION,
                                                         ScriptCompatibility.ENHANCED_ONLY.getName(), ScriptCompatibility.COMPATIBLE.getName(),
                                                         ScriptCompatibility.AUTO.getName());
        }

        return compatibility;
    }

    /**
     * Checks that the name of the output file fits the compatibility mark of the map.
     */
    private static void requireExtension(@NotNull LocalFile outputFile, @NotNull ScriptCompatibility compatibility) {
        String name = outputFile.getName().toLowerCase(Locale.ROOT);
        List<String> extensions = compatibility == ScriptCompatibility.ENHANCED_ONLY
                                  ? List.of(ScriptCompatibility.ENHANCED_MAP_EXTENSION)
                                  : List.of(FileBrowserScreen.ORIGINAL_MAP_EXTENSION, FileBrowserScreen.EXPANSION_MAP_EXTENSION);

        if (extensions.stream().noneMatch(name::endsWith)) {
            throw Exceptions.newIllegalArgumentException("The map is {0}; the name of the {1} file has to end with {2}.",
                                                         compatibility.getName(), OUTPUT_OPTION, String.join(" or ", extensions));
        }
    }

    /**
     * Prints the compatibility mark of the packed map with its source and reasons: the first uses of gameplay members and what the scan
     * cannot judge, or for a map marked {@code compatible} by hand whose scripts change the game, the first reason as a warning.
     */
    private static void printCompatibility(@NotNull PrintStream output, boolean fromOption, @NotNull ScriptCompatibility mark,
                                           @NotNull ScriptCompatibility compatibility, @Nullable ScriptCompatibilityScan scan) {
        if (mark != ScriptCompatibility.AUTO) {
            output.println(Exceptions.format("The map is {0}, as {1} says.", compatibility.getName(),
                                             fromOption ? COMPATIBILITY_OPTION : "the manifest"));

            if (scan != null && scan.getCompatibility() == ScriptCompatibility.ENHANCED_ONLY) {
                ScriptCompatibilityScan.Reason reason = scan.getUses().isEmpty() ? scan.getWarnings().getFirst() : scan.getUses().getFirst();

                output.println(Exceptions.format("Warning: the scripts may change the game ({0}).", reason));
            }

            return;
        }

        if (scan == null || compatibility == ScriptCompatibility.COMPATIBLE) {
            output.println("The map is compatible: the scripts do not change the game.");

            return;
        }

        output.println(scan.getUses().isEmpty() ? "The map is enhanced-only: the scan cannot check every script."
                                                : "The map is enhanced-only: the scripts change the game.");
        printReasons(output, "  ", scan.getUses());
        printReasons(output, "Warning: ", scan.getWarnings());
    }

    private static void printReasons(@NotNull PrintStream output, @NotNull String prefix, @NotNull List<ScriptCompatibilityScan.Reason> reasons) {
        for (int index = 0; index < reasons.size() && index < MAXIMUM_PRINTED_REASONS; index++) {
            output.println(prefix + reasons.get(index));
        }

        if (reasons.size() > MAXIMUM_PRINTED_REASONS) {
            output.println(Exceptions.format("{0}and {1} more.", prefix, reasons.size() - MAXIMUM_PRINTED_REASONS));
        }
    }

    private static int runUnpack(@NotNull ProgramArguments arguments, @NotNull LocalFile map, @NotNull PrintStream output) throws IOException {
        List<String> options = List.of(OUTPUT_OPTION);
        LocalFolder outputFolder = arguments.getSaveFolder(readOptions(arguments, options, List.of(), options).get(OUTPUT_OPTION));
        ScriptTrailer trailer = ScriptStorageUtils.readTrailer(map.readAllBytes(), map.getLocation());

        if (trailer == null) {
            throw Exceptions.newIOException("The map {0} has no script package.", map);
        }

        if (trailer.isProtected()) {
            throw Exceptions.newIOException("The map {0} is protected; its scripts and resources are not unpacked.", map);
        }

        ScriptPackage scriptPackage = trailer.createPackage();

        scriptPackage.writeFolder(outputFolder);
        output.println(Exceptions.format("Unpacked {0} scripts and {1} resources into {2}.", scriptPackage.getScripts().size(),
                                         scriptPackage.getResources().size(), outputFolder));

        return SUCCESS_EXIT;
    }

    /**
     * Prints the original location of {@value #AT_OPTION}, or the file of {@value #LOG_OPTION} with the original locations.
     */
    private static int runTrace(@NotNull ProgramArguments arguments, @NotNull LocalFile sourceMapFile, @NotNull PrintStream output) throws IOException {
        Map<String, String> values = readOptions(arguments, List.of(AT_OPTION, LOG_OPTION), List.of(), List.of());

        if (values.size() != 1) {
            throw Exceptions.newIllegalArgumentException("The command {0} needs {1} or {2}.", TRACE_COMMAND, AT_OPTION, LOG_OPTION);
        }

        if (!sourceMapFile.exists()) {
            throw Exceptions.newIOException("The source map {0} is not a file.", sourceMapFile);
        }

        ScriptSourceMap sourceMap = ScriptSourceMap.read(sourceMapFile);
        String location = values.get(AT_OPTION);

        if (location == null) {
            output.print(sourceMap.translate(arguments.getFile(values.get(LOG_OPTION)).readText()));

            return SUCCESS_EXIT;
        }

        int separator = location.lastIndexOf(LOCATION_SEPARATOR);
        String scriptName = location.substring(0, Math.max(separator, 0));
        int line;

        try {
            line = Integer.parseInt(location.substring(separator + 1));
        } catch (NumberFormatException exception) {
            throw Exceptions.newIllegalArgumentException("The location {0} is not <script>:<line>.", location);
        }

        String originalLocation = sourceMap.findOriginalLocation(scriptName, line);

        if (originalLocation == null) {
            throw Exceptions.newIOException("The source map {0} has no line {1} of {2}.", sourceMapFile, line, scriptName);
        }

        output.println(originalLocation);

        return SUCCESS_EXIT;
    }

    /**
     * Packs the script folder into a copy of the map, starts SC:R Enhanced on it, as a melee game with {@value #MELEE_OPTION}, as a LAN game
     * with {@value #LAN_OPTION} and with the DevTools console with {@value #INSPECT_OPTION}, and waits for the game to end; with
     * {@value #WATCH_OPTION} it packs again on every change of the script folder meanwhile.
     */
    private static int runGame(@NotNull ModContext context, @NotNull ProgramArguments arguments, @NotNull LocalFile map,
                               @NotNull PrintStream output, @NotNull PrintStream errors) throws IOException, InterruptedException {
        Map<String, String> values = readOptions(arguments, List.of(SCRIPT_OPTION),
                                                 List.of(MELEE_OPTION, LAN_OPTION, WATCH_OPTION, INSPECT_OPTION), List.of(SCRIPT_OPTION));
        int inspectPort = values.containsKey(INSPECT_OPTION) ? parsePort(values.get(INSPECT_OPTION)) : ScriptRunner.NO_INSPECT_PORT;

        if (inspectPort != ScriptRunner.NO_INSPECT_PORT && values.containsKey(LAN_OPTION)) {
            throw Exceptions.newIllegalArgumentException("The options {0} and {1} exclude each other.", INSPECT_OPTION, LAN_OPTION);
        }

        LocalFolder scriptFolder = arguments.getFolder(values.get(SCRIPT_OPTION));
        ScriptRunner runner = new ScriptRunner(context, map, scriptFolder, values.containsKey(MELEE_OPTION), values.containsKey(LAN_OPTION),
                                               inspectPort);
        boolean watching = values.containsKey(WATCH_OPTION);

        printPacked(output, runner.pack(), runner.getPackedMap());

        StartedRuntime started = runner.start();

        if (inspectPort != ScriptRunner.NO_INSPECT_PORT) {
            output.println(Exceptions.format("DevTools console on {0}:{1} once the game runs: open chrome://inspect and add {0}:{1} to its targets.",
                                             ScriptInspector.HOST, Integer.toString(inspectPort)));
        }

        if (watching) {
            output.println("Watching the script folder: a change is packed again and loads when the map starts again.");
        }

        while (!started.waitFor(Duration.ofMillis(WATCH_INTERVAL_MILLISECONDS))) {
            if (!watching) {
                continue;
            }

            try {
                if (runner.repackIfChanged()) {
                    output.println("Packed the changed script folder; restart the map to load it.");
                }
            } catch (IOException exception) {
                errors.println(exception.getMessage());
            }
        }

        return started.waitFor() == 0 ? SUCCESS_EXIT : FAILURE_EXIT;
    }

    private static void printPacked(@NotNull PrintStream output, @NotNull ScriptPackage scriptPackage, @NotNull LocalFile packedMap) {
        output.println(Exceptions.format("Packed {0} scripts and {1} resources into {2}.", scriptPackage.getScripts().size(),
                                         scriptPackage.getResources().size(), packedMap));
    }

    /**
     * Reads the port of {@value #INSPECT_OPTION}.
     *
     * @param text the value of the option, empty for the option alone
     * @return the port, {@link ScriptGameInspector#DEFAULT_PORT} for the option alone
     * @throws IllegalArgumentException if the text is not a port number
     */
    private static int parsePort(@NotNull String text) {
        if (text.isEmpty()) {
            return ScriptGameInspector.DEFAULT_PORT;
        }

        try {
            int port = Integer.parseInt(text);

            if (port > 0 && port <= ScriptGameInspector.LARGEST_PORT) {
                return port;
            }
        } catch (NumberFormatException exception) {
            // The text is no number.
        }

        throw Exceptions.newIllegalArgumentException("The port {0} of {1} is not a port number.", text, INSPECT_OPTION);
    }

    /**
     * Reads the options after the path: each option once, a value option followed by its value, {@value #INSPECT_OPTION} with its value behind
     * {@value #OPTION_VALUE_SEPARATOR}.
     *
     * @param arguments       the command and its arguments
     * @param valueOptions    the options of the command that take a value
     * @param flagOptions     the options of the command without a value
     * @param requiredOptions the options that are needed
     * @return the option values by option, an empty value for a flag
     * @throws IllegalArgumentException if an option is unknown, repeated, without value or missing
     */
    private static @NotNull Map<String, String> readOptions(@NotNull ProgramArguments arguments, @NotNull List<String> valueOptions,
                                                            @NotNull List<String> flagOptions, @NotNull List<String> requiredOptions) {
        List<String> texts = arguments.getTexts();
        Map<String, String> values = new HashMap<>();
        int index = FIRST_OPTION_ARGUMENT;

        while (index < texts.size()) {
            String option = texts.get(index);
            String value;

            if (flagOptions.contains(option)) {
                value = "";
                index++;
            } else if (flagOptions.contains(INSPECT_OPTION) && option.startsWith(INSPECT_OPTION + OPTION_VALUE_SEPARATOR)) {
                value  = option.substring(INSPECT_OPTION.length() + 1);
                option = INSPECT_OPTION;
                index++;
            } else if (valueOptions.contains(option) && index + 1 < texts.size()) {
                value = texts.get(index + 1);
                index += 2;
            } else {
                throw Exceptions.newIllegalArgumentException("Unknown option or missing value: {0}", option);
            }

            if (values.putIfAbsent(option, value) != null) {
                throw Exceptions.newIllegalArgumentException("Repeated option: {0}", option);
            }
        }

        for (String option : requiredOptions) {
            if (!values.containsKey(option)) {
                throw Exceptions.newIllegalArgumentException("The command {0} needs {1}.", texts.get(COMMAND_ARGUMENT), option);
            }
        }

        return values;
    }

    private ScriptTool() {
    }
}
