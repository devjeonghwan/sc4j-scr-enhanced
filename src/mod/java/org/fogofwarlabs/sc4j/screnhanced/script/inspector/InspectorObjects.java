package org.fogofwarlabs.sc4j.screnhanced.script.inspector;

import org.fogofwarlabs.sc4j.base.exception.Exceptions;
import org.fogofwarlabs.sc4j.base.json.JsonReader;
import org.fogofwarlabs.sc4j.engine.script.ScriptDebugProperty;
import org.fogofwarlabs.sc4j.engine.script.ScriptDebugResult;
import org.fogofwarlabs.sc4j.engine.script.ScriptDebugValue;
import org.fogofwarlabs.sc4j.engine.script.ScriptDebugger;
import org.fogofwarlabs.sc4j.engine.script.ScriptException;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Mirrors script values as the remote objects of the Chrome DevTools Protocol for one DevTools session: describes a value, gives an object an
 * id in an object group, lists the properties of an object by id, and describes script errors.
 * <p>
 * A game object, an object whose {@code toString} the prelude defines (a unit, a player, a type, a position), is described by that
 * {@code toString}; its preview and its internal properties are the values of the prelude's methods without parameters whose names start
 * with {@code get}, {@code is} or {@code has}, and {@code exists}, called on it. Any other object is described by the name of its constructor,
 * and its preview holds its own enumerable properties. The frames of the prelude are left out of the stacks of errors.
 * <p>
 * The methods that read a script value operate the debugger: they run on the game thread between the calls of the runtime, or within a pause
 * of the debugger. The objects with ids are held until their release.
 */
final class InspectorObjects {
    private static final int OBJECT_PREVIEW_PROPERTIES = 5;
    private static final int ARRAY_PREVIEW_PROPERTIES = 100;
    private static final int PREVIEW_STRING_LENGTH = 100;
    private static final @NotNull String PREVIEW_STRING_END = "...";

    private static final double LARGEST_EXACT_INTEGER = 0x1.0p53;
    private static final @NotNull String BIG_INT_SUFFIX = "n";
    private static final @NotNull String PROTOTYPE_PROPERTY = "[[Prototype]]";
    private static final @NotNull Pattern ARRAY_INDEX = Pattern.compile("0|[1-9]\\d*");

    private static final @NotNull String UNCAUGHT_TEXT = "Uncaught";
    private static final @NotNull String ERROR_CLASS = "Error";
    private static final @NotNull String STACK_LINE_PREFIX = "at ";
    private static final @NotNull String STACK_LINE_INDENT = "\n    ";
    private static final @NotNull String PRELUDE_SOURCE_PREFIX = "prelude/";
    /**
     * A frame of a QuickJS stack: {@code at name (file:line:column)} or {@code at file:line:column}.
     */
    private static final @NotNull Pattern STACK_FRAME = Pattern.compile("at (?:(.*?) \\()?([^()]*?):(\\d+):(\\d+)\\)?");

    private static final int ALL_GAME_VALUES = Integer.MAX_VALUE;
    /**
     * The function that describes a game object: called on an object, it returns {@code null} for any other object, else
     * {@code [description, values, overflow]}, the values as pairs of a method name with {@code ()} and its value, up to a limit.
     */
    private static final @NotNull String GAME_OBJECT_FUNCTION = """
            function (limit) {
                var fileName = Object.getOwnPropertyDescriptor(Function.prototype, 'fileName');
                var isPrelude = function (target) {
                    try {
                        var name = typeof target === 'function' && fileName !== undefined ? fileName.get.call(target) : undefined;
                        return typeof name === 'string' && name.indexOf('prelude/') === 0;
                    } catch (error) {
                        return false;
                    }
                };
                var toString;
                for (var owner = this; owner !== null && toString === undefined; owner = Object.getPrototypeOf(owner)) {
                    var own = Object.getOwnPropertyDescriptor(owner, 'toString');
                    if (own !== undefined) {
                        toString = 'value' in own ? own.value : null;
                    }
                }
                if (!isPrelude(toString)) {
                    return null;
                }
                var description;
                try {
                    description = String(toString.call(this));
                } catch (error) {
                    description = undefined;
                }
                var values = [];
                var seen = Object.create(null);
                var overflow = false;
                for (var current = this; current !== null; current = Object.getPrototypeOf(current)) {
                    var names = Object.getOwnPropertyNames(current);
                    for (var index = 0; index < names.length; index++) {
                        var name = names[index];
                        var descriptor = Object.getOwnPropertyDescriptor(current, name);
                        if (seen[name] === true || !/^((get|is|has)[A-Z].*|exists)$/.test(name) || descriptor === undefined ||
                            !('value' in descriptor) || !isPrelude(descriptor.value) || descriptor.value.length !== 0) {
                            seen[name] = true;
                            continue;
                        }
                        seen[name] = true;
                        if (values.length / 2 >= limit) {
                            overflow = true;
                            continue;
                        }
                        try {
                            values.push(name + '()', descriptor.value.call(this));
                        } catch (error) {
                            // A value that cannot be read, as of a unit that is gone, is left out.
                        }
                    }
                }
                return [description, values, overflow];
            }
            """;
    /**
     * The function that gives the JSON text of its {@code this} value.
     */
    private static final @NotNull String JSON_FUNCTION = "function () { return JSON.stringify(this); }";

    /**
     * Where a mirrored object belongs: its object group, which gives it an id, and the execution context whose rules its property reads follow.
     */
    static final class Origin {
        private final @Nullable String group;
        private final int contextId;
        private final boolean local;

        /**
         * Creates an {@link Origin} instance.
         *
         * @param group     the object group, or {@code null} to give the objects no id
         * @param contextId the id of the execution context
         * @param local     whether the context runs local code
         */
        Origin(@Nullable String group, int contextId, boolean local) {
            this.group     = group;
            this.contextId = contextId;
            this.local     = local;
        }

        /**
         * @return the id of the execution context
         */
        int getContextId() {
            return this.contextId;
        }

        /**
         * @return {@code true} if the execution context runs local code, {@code false} otherwise
         */
        boolean isLocal() {
            return this.local;
        }
    }

    /**
     * An object that has an id.
     */
    static final class Entry {
        private final @NotNull ScriptDebugValue value;
        private final @NotNull Origin origin;

        private Entry(@NotNull ScriptDebugValue value, @NotNull Origin origin) {
            this.value  = value;
            this.origin = origin;
        }

        /**
         * @return the object
         */
        @NotNull ScriptDebugValue getValue() {
            return this.value;
        }

        /**
         * @return the group and execution context of the object
         */
        @NotNull Origin getOrigin() {
            return this.origin;
        }
    }

    /**
     * The value of a method of a game object, named with {@code ()}.
     */
    private static final class GameValue {
        private final @NotNull String name;
        private final @NotNull ScriptDebugValue value;

        private GameValue(@NotNull String name, @NotNull ScriptDebugValue value) {
            this.name  = name;
            this.value = value;
        }
    }

    /**
     * The description of a game object: its text and the values of its methods, which it holds until they are released or handed on.
     */
    private static final class GameObject {
        private final @Nullable String description;
        private final @NotNull List<@NotNull GameValue> values;
        private final boolean overflow;

        private GameObject(@Nullable String description, @NotNull List<@NotNull GameValue> values, boolean overflow) {
            this.description = description;
            this.values      = values;
            this.overflow    = overflow;
        }
    }


    /**
     * Creates the remote object of a primitive value, or returns {@code null} for a value that holds an object, function, symbol or big
     * integer.
     */
    private static @Nullable Map<String, Object> createPrimitiveObject(@NotNull ScriptDebugValue value) {
        Map<String, Object> remote = new LinkedHashMap<>();

        switch (value.getType()) {
            case UNDEFINED -> remote.put("type", "undefined");
            case NULL -> {
                remote.put("type", "object");
                remote.put("subtype", "null");
                remote.put("value", null);
            }
            case BOOLEAN -> {
                remote.put("type", "boolean");
                remote.put("value", value.getPrimitive());
            }
            case NUMBER -> {
                double number = value.getPrimitive() instanceof Number primitive ? primitive.doubleValue() : Double.NaN;
                String unserializable = findUnserializableNumber(number);

                remote.put("type", "number");

                if (unserializable == null) {
                    remote.put("value", toJsonNumber(number));
                } else {
                    remote.put("unserializableValue", unserializable);
                }

                remote.put("description", value.getDescription());
            }
            case STRING -> {
                remote.put("type", "string");
                remote.put("value", value.getPrimitive());
            }
            default -> {
                return null;
            }
        }

        return remote;
    }

    private static @Nullable String findUnserializableNumber(double value) {
        if (Double.isNaN(value)) {
            return "NaN";
        }

        if (Double.isInfinite(value)) {
            return value > 0 ? "Infinity" : "-Infinity";
        }

        return value == 0 && Double.doubleToRawLongBits(value) != 0 ? "-0" : null;
    }

    private static @NotNull Object toJsonNumber(double value) {
        return value == Math.rint(value) && Math.abs(value) <= LARGEST_EXACT_INTEGER ? (Object) (long) value : (Object) value;
    }

    /**
     * Leaves the frames of the prelude out of the description of an error.
     */
    private static @NotNull String describeError(@NotNull String description) {
        String[] lines = description.split("\n");
        StringBuilder text = new StringBuilder(lines[0]);

        for (int index = 1; index < lines.length; index++) {
            String frame = lines[index].strip();

            if (frame.startsWith(STACK_LINE_PREFIX) && !isPreludeFrame(frame)) {
                text.append(STACK_LINE_INDENT).append(frame);
            }
        }

        return text.toString();
    }

    private static boolean isPreludeFrame(@NotNull String frame) {
        Matcher matcher = STACK_FRAME.matcher(frame);

        return matcher.matches() && matcher.group(2).startsWith(PRELUDE_SOURCE_PREFIX);
    }

    /**
     * Reads the frames of the stack of an error description, the prelude's left out, as the call frames of a {@code StackTrace}.
     */
    private static @NotNull List<Object> readCallFrames(@NotNull String description) {
        List<Object> callFrames = new ArrayList<>();

        for (String line : description.split("\n")) {
            Matcher matcher = STACK_FRAME.matcher(line.strip());

            if (!matcher.matches() || matcher.group(2).startsWith(PRELUDE_SOURCE_PREFIX)) {
                continue;
            }

            Map<String, Object> frame = new LinkedHashMap<>();

            frame.put("functionName", Objects.requireNonNullElse(matcher.group(1), ""));
            frame.put("scriptId", "0");
            frame.put("url", matcher.group(2));
            frame.put("lineNumber", Math.max(Integer.parseInt(matcher.group(3)) - 1, 0));
            frame.put("columnNumber", Math.max(Integer.parseInt(matcher.group(4)) - 1, 0));
            callFrames.add(frame);
        }

        return callFrames;
    }

    private static @NotNull String shorten(@NotNull String text) {
        return text.length() > PREVIEW_STRING_LENGTH ? text.substring(0, PREVIEW_STRING_LENGTH) + PREVIEW_STRING_END : text;
    }


    private final @NotNull Map<String, Entry> entries;
    private long nextObjectId;
    private int nextExceptionId;

    /**
     * Creates an {@link InspectorObjects} instance without objects.
     */
    InspectorObjects() {
        this.entries         = new HashMap<>();
        this.nextObjectId    = 1;
        this.nextExceptionId = 1;
    }

    /**
     * Finds an object by id.
     *
     * @param objectId the id
     * @return the object's entry, or {@code null} if no object has the id
     */
    synchronized @Nullable Entry findEntry(@NotNull String objectId) {
        return this.entries.get(objectId);
    }

    /**
     * Releases an object.
     *
     * @param debugger the debugger that holds the object
     * @param objectId the object's id
     */
    void release(@NotNull ScriptDebugger debugger, @NotNull String objectId) {
        Entry entry;

        synchronized (this) {
            entry = this.entries.remove(objectId);
        }

        if (entry != null) {
            debugger.release(entry.value);
        }
    }

    /**
     * Releases the objects of a group.
     *
     * @param debugger the debugger that holds the objects
     * @param group    the group
     */
    void releaseGroup(@NotNull ScriptDebugger debugger, @NotNull String group) {
        List<Entry> released = new ArrayList<>();

        synchronized (this) {
            for (Iterator<Entry> iterator = this.entries.values().iterator(); iterator.hasNext(); ) {
                Entry entry = iterator.next();

                if (group.equals(entry.origin.group)) {
                    released.add(entry);
                    iterator.remove();
                }
            }
        }

        for (Entry entry : released) {
            debugger.release(entry.value);
        }
    }

    /**
     * Forgets every object, as when the game changes: the objects stay with the machine of the previous game.
     */
    synchronized void clear() {
        this.entries.clear();
    }

    /**
     * Creates the remote object of a value: a primitive by value, an object with an id in the origin's group; without a group the value is
     * released.
     *
     * @param debugger the debugger that holds the value
     * @param value    the value
     * @param origin   the group and execution context of the objects
     * @param preview  whether an object gets a preview of its properties
     * @return the remote object
     * @throws ScriptException if the memory or the budget runs out
     */
    @NotNull Map<String, Object> createRemoteObject(@NotNull ScriptDebugger debugger, @NotNull ScriptDebugValue value, @NotNull Origin origin,
                                                    boolean preview) throws ScriptException {
        Map<String, Object> primitive = createPrimitiveObject(value);

        if (primitive != null) {
            return primitive;
        }

        Map<String, Object> remote = new LinkedHashMap<>();

        try {
            switch (value.getType()) {
                case BIG_INT -> {
                    remote.put("type", "bigint");
                    remote.put("unserializableValue", value.getDescription() + BIG_INT_SUFFIX);
                    remote.put("description", value.getDescription() + BIG_INT_SUFFIX);

                    debugger.release(value);

                    return remote;
                }
                case SYMBOL -> {
                    remote.put("type", "symbol");
                    remote.put("description", value.getDescription());
                }
                case FUNCTION -> {
                    remote.put("type", "function");
                    remote.put("className", "Function");
                    remote.put("description", value.getDescription());
                }
                default -> {
                    GameObject gameObject = this.findGameObject(debugger, value, OBJECT_PREVIEW_PROPERTIES);
                    String description = this.describeObject(value, gameObject);

                    remote.put("type", "object");

                    if (!value.getSubtype().isEmpty()) {
                        remote.put("subtype", value.getSubtype());
                    }

                    remote.put("className", value.getClassName());
                    remote.put("description", description);

                    if (preview) {
                        remote.put("preview", this.createPreview(debugger, value, gameObject, description));
                    }

                    if (gameObject != null) {
                        releaseGameValues(debugger, gameObject.values);
                    }
                }
            }
        } catch (ScriptException | RuntimeException failure) {
            debugger.release(value);

            throw failure;
        }

        if (origin.group == null) {
            debugger.release(value);

            return remote;
        }

        synchronized (this) {
            String objectId = Long.toString(this.nextObjectId++);

            this.entries.put(objectId, new Entry(value, origin));
            remote.put("objectId", objectId);
        }

        return remote;
    }

    private @NotNull String describeObject(@NotNull ScriptDebugValue value, @Nullable GameObject gameObject) {
        if (gameObject != null && gameObject.description != null) {
            return gameObject.description;
        }

        return ERROR_CLASS.equals(value.getClassName()) || "error".equals(value.getSubtype()) ? describeError(value.getDescription())
                                                                                              : value.getDescription();
    }

    /**
     * Describes a game object, or returns {@code null} for any other object.
     */
    private @Nullable GameObject findGameObject(@NotNull ScriptDebugger debugger, @NotNull ScriptDebugValue object, int limit) throws ScriptException {
        ScriptDebugResult result = debugger.callFunction(GAME_OBJECT_FUNCTION, object, List.of(limit));
        ScriptDebugValue described = result.getValue();

        if (result.isThrown() || !described.isObject()) {
            debugger.release(described);

            return null;
        }

        try {
            List<ScriptDebugProperty> parts = debugger.getProperties(described, true);
            ScriptDebugValue text = findValue(parts, "0");
            ScriptDebugValue values = findValue(parts, "1");
            ScriptDebugValue overflow = findValue(parts, "2");
            List<ScriptDebugProperty> pairs = values != null && values.isObject() ? debugger.getProperties(values, true) : List.of();
            List<GameValue> gameValues = new ArrayList<>();

            for (int index = 0; index < pairs.size(); index++) {
                ScriptDebugProperty name = pairs.get(index);
                ScriptDebugProperty value = index + 1 < pairs.size() ? pairs.get(index + 1) : null;
                boolean pair = index % 2 == 0 && value != null && ARRAY_INDEX.matcher(value.getName()).matches() && value.getValue() != null &&
                               name.getValue() != null && name.getValue().getPrimitive() instanceof String;

                if (pair) {
                    gameValues.add(new GameValue((String) Objects.requireNonNull(name.getValue().getPrimitive()), value.getValue()));

                    index++;
                } else {
                    this.releaseProperty(debugger, name);
                }
            }

            this.releaseProperties(debugger, parts);

            return new GameObject(text != null && text.getPrimitive() instanceof String description ? description : null, gameValues,
                                  overflow != null && Boolean.TRUE.equals(overflow.getPrimitive()));
        } finally {
            debugger.release(described);
        }
    }

    private static @Nullable ScriptDebugValue findValue(@NotNull List<ScriptDebugProperty> properties, @NotNull String name) {
        for (ScriptDebugProperty property : properties) {
            if (property.getName().equals(name)) {
                return property.getValue();
            }
        }

        return null;
    }

    /**
     * Creates the preview of an object: the values of a game object, else its own enumerable properties, up to a few for an object and more for
     * an array.
     */
    private @NotNull Map<String, Object> createPreview(@NotNull ScriptDebugger debugger, @NotNull ScriptDebugValue object,
                                                       @Nullable GameObject gameObject, @NotNull String description) throws ScriptException {
        List<Object> properties = new ArrayList<>();
        boolean overflow = false;

        if (gameObject != null) {
            for (GameValue value : gameObject.values) {
                properties.add(this.createPropertyPreview(value.name, value.value));
            }

            overflow = gameObject.overflow;
        } else {
            int limit = "array".equals(object.getSubtype()) ? ARRAY_PREVIEW_PROPERTIES : OBJECT_PREVIEW_PROPERTIES;
            List<ScriptDebugProperty> own = debugger.getProperties(object, true);

            for (ScriptDebugProperty property : own) {
                if (!property.isEnumerable() || property.isSymbol()) {
                    continue;
                }

                if (properties.size() == limit) {
                    overflow = true;
                    break;
                }

                if (property.isAccessor()) {
                    properties.add(new LinkedHashMap<>(Map.of("name", property.getName(), "type", "accessor")));
                } else {
                    properties.add(this.createPropertyPreview(property.getName(), Objects.requireNonNull(property.getValue())));
                }
            }

            this.releaseProperties(debugger, own);
        }

        Map<String, Object> preview = new LinkedHashMap<>();

        preview.put("type", "object");

        if (!object.getSubtype().isEmpty()) {
            preview.put("subtype", object.getSubtype());
        }

        preview.put("description", description);
        preview.put("overflow", overflow);
        preview.put("properties", properties);

        return preview;
    }

    private @NotNull Map<String, Object> createPropertyPreview(@NotNull String name, @NotNull ScriptDebugValue value) {
        Map<String, Object> property = new LinkedHashMap<>();
        Map<String, Object> primitive = createPrimitiveObject(value);

        property.put("name", name);

        if (primitive != null) {
            property.put("type", primitive.get("type"));
            property.put("value", shorten(value.getDescription()));

            if (primitive.containsKey("subtype")) {
                property.put("subtype", primitive.get("subtype"));
            }

            return property;
        }

        switch (value.getType()) {
            case BIG_INT -> {
                property.put("type", "bigint");
                property.put("value", value.getDescription() + BIG_INT_SUFFIX);
            }
            case SYMBOL -> {
                property.put("type", "symbol");
                property.put("value", value.getDescription());
            }
            case FUNCTION -> {
                property.put("type", "function");
                property.put("value", "");
            }
            default -> {
                property.put("type", "object");
                property.put("value", "error".equals(value.getSubtype()) ? value.getClassName() : shorten(value.getDescription()));

                if (!value.getSubtype().isEmpty()) {
                    property.put("subtype", value.getSubtype());
                }
            }
        }

        return property;
    }

    /**
     * Lists the properties of an object by id, as {@code Runtime.getProperties} does.
     *
     * @param debugger               the debugger that holds the object
     * @param entry                  the object's entry
     * @param ownProperties          whether only the object's own properties are listed, with its prototype and the values of a game object
     *                               as internal properties
     * @param accessorPropertiesOnly whether only the accessor properties of the object's prototypes are listed
     * @param nonIndexedOnly         whether the properties of array indices are left out
     * @param preview                whether the objects of the values get previews
     * @return the result of {@code Runtime.getProperties}: {@code result} and {@code internalProperties}
     * @throws ScriptException if the memory or the budget runs out or a proxy trap throws
     */
    @NotNull Map<String, Object> getProperties(@NotNull ScriptDebugger debugger, @NotNull Entry entry, boolean ownProperties,
                                               boolean accessorPropertiesOnly, boolean nonIndexedOnly, boolean preview) throws ScriptException {
        Map<String, Object> result = new LinkedHashMap<>();
        List<Object> properties = new ArrayList<>();

        result.put("result", properties);

        if (!entry.value.isObject() || entry.value.getType() == ScriptDebugValue.Type.SYMBOL) {
            return result;
        }

        List<ScriptDebugProperty> listed = debugger.getProperties(entry.value, ownProperties && !accessorPropertiesOnly);

        for (ScriptDebugProperty property : listed) {
            boolean skipped = accessorPropertiesOnly && (property.isOwn() || !property.isAccessor()) ||
                              nonIndexedOnly && ARRAY_INDEX.matcher(property.getName()).matches() && !property.isSymbol();

            if (skipped) {
                this.releaseProperty(debugger, property);

                continue;
            }

            properties.add(this.createPropertyDescriptor(debugger, property, entry.origin, preview));
        }

        if (!ownProperties || accessorPropertiesOnly) {
            return result;
        }

        List<Object> internalProperties = new ArrayList<>();
        GameObject gameObject = this.findGameObject(debugger, entry.value, ALL_GAME_VALUES);

        if (gameObject != null) {
            for (int index = 0; index < gameObject.values.size(); index++) {
                GameValue value = gameObject.values.get(index);

                try {
                    internalProperties.add(this.createInternalProperty(debugger, value.name, value.value, entry.origin, preview));
                } catch (ScriptException | RuntimeException failure) {
                    releaseGameValues(debugger, gameObject.values.subList(index + 1, gameObject.values.size()));

                    throw failure;
                }
            }
        }

        ScriptDebugValue prototype = debugger.getPrototype(entry.value);

        if (prototype != null) {
            internalProperties.add(this.createInternalProperty(debugger, PROTOTYPE_PROPERTY, prototype, entry.origin, preview));
        }

        result.put("internalProperties", internalProperties);

        return result;
    }

    private @NotNull Map<String, Object> createPropertyDescriptor(@NotNull ScriptDebugger debugger, @NotNull ScriptDebugProperty property,
                                                                  @NotNull Origin origin, boolean preview) throws ScriptException {
        Map<String, Object> descriptor = new LinkedHashMap<>();

        descriptor.put("name", property.getName());

        if (property.isAccessor()) {
            descriptor.put("get", this.createRemoteObject(debugger, Objects.requireNonNull(property.getGetter()), origin, false));
            descriptor.put("set", this.createRemoteObject(debugger, Objects.requireNonNull(property.getSetter()), origin, false));
        } else {
            descriptor.put("value", this.createRemoteObject(debugger, Objects.requireNonNull(property.getValue()), origin, preview));
            descriptor.put("writable", property.isWritable());
        }

        descriptor.put("configurable", property.isConfigurable());
        descriptor.put("enumerable", property.isEnumerable());
        descriptor.put("isOwn", property.isOwn());

        return descriptor;
    }

    private @NotNull Map<String, Object> createInternalProperty(@NotNull ScriptDebugger debugger, @NotNull String name,
                                                                @NotNull ScriptDebugValue value, @NotNull Origin origin, boolean preview) throws ScriptException {
        Map<String, Object> property = new LinkedHashMap<>();

        property.put("name", name);
        property.put("value", this.createRemoteObject(debugger, value, origin, preview));

        return property;
    }

    private static void releaseGameValues(@NotNull ScriptDebugger debugger, @NotNull List<GameValue> values) {
        for (GameValue value : values) {
            debugger.release(value.value);
        }
    }

    private void releaseProperties(@NotNull ScriptDebugger debugger, @NotNull List<ScriptDebugProperty> properties) {
        for (ScriptDebugProperty property : properties) {
            this.releaseProperty(debugger, property);
        }
    }

    private void releaseProperty(@NotNull ScriptDebugger debugger, @NotNull ScriptDebugProperty property) {
        for (ScriptDebugValue value : new ScriptDebugValue[]{property.getValue(), property.getGetter(), property.getSetter()}) {
            if (value != null) {
                debugger.release(value);
            }
        }
    }

    /**
     * Creates the remote object of a value given by value, as JSON, as {@code returnByValue} asks; the value is released.
     *
     * @param debugger the debugger that holds the value
     * @param value    the value
     * @return the remote object, with the value as the JSON value of {@code JSON.stringify}, or without a value if it gives none
     * @throws ScriptException if the memory or the budget runs out
     */
    @NotNull Map<String, Object> createValueObject(@NotNull ScriptDebugger debugger, @NotNull ScriptDebugValue value) throws ScriptException {
        Map<String, Object> primitive = createPrimitiveObject(value);

        if (primitive != null) {
            return primitive;
        }

        Map<String, Object> remote = new LinkedHashMap<>();

        remote.put("type", value.getType() == ScriptDebugValue.Type.FUNCTION ? "function" : "object");

        try {
            ScriptDebugResult json = debugger.callFunction(JSON_FUNCTION, value, List.of());

            debugger.release(json.getValue());

            if (!json.isThrown() && json.getValue().getPrimitive() instanceof String text) {
                remote.put("value", JsonReader.parse(text.getBytes(StandardCharsets.UTF_8)));
            }
        } catch (IOException exception) {
            throw Exceptions.newIllegalStateException(exception, "JSON.stringify wrote no JSON: {0}", exception.getMessage());
        } finally {
            debugger.release(value);
        }

        return remote;
    }

    /**
     * Describes a thrown value as the {@code exceptionDetails} of the Chrome DevTools Protocol: the value as a remote object, and the location
     * and stack of an error outside the prelude.
     *
     * @param debugger the debugger that holds the value
     * @param thrown   the thrown value
     * @param origin   the group and execution context of the thrown object
     * @return the exception details
     * @throws ScriptException if the memory or the budget runs out
     */
    @NotNull Map<String, Object> createExceptionDetails(@NotNull ScriptDebugger debugger, @NotNull ScriptDebugValue thrown, @NotNull Origin origin) throws ScriptException {
        String description = thrown.getDescription();

        return this.createExceptionDetails(readCallFrames(description), this.createRemoteObject(debugger, thrown, origin, false));
    }

    /**
     * Describes a script error as the {@code exceptionDetails} of the Chrome DevTools Protocol without running script code: an error object
     * of the error's name, message and stack outside the prelude.
     *
     * @param exception the script error
     * @return the exception details
     */
    @NotNull Map<String, Object> createExceptionDetails(@NotNull ScriptException exception) {
        String name = Objects.requireNonNullElse(exception.getErrorName(), ERROR_CLASS);
        String stack = exception.getScriptStack();

        return this.createErrorDetails(name, name + ": " + exception.getMessage() + (stack == null ? "" : "\n" + stack));
    }

    /**
     * Describes an error from its text as the {@code exceptionDetails} of the Chrome DevTools Protocol, without running script code.
     *
     * @param className   the class name of the error
     * @param description the text of the error, with its stack
     * @return the exception details
     */
    @NotNull Map<String, Object> createErrorDetails(@NotNull String className, @NotNull String description) {
        Map<String, Object> thrown = new LinkedHashMap<>();

        thrown.put("type", "object");
        thrown.put("subtype", "error");
        thrown.put("className", className);
        thrown.put("description", describeError(description));

        return this.createExceptionDetails(readCallFrames(description), thrown);
    }

    private synchronized @NotNull Map<String, Object> createExceptionDetails(@NotNull List<Object> callFrames, @NotNull Map<String, Object> thrown) {
        Map<String, Object> details = new LinkedHashMap<>();

        details.put("exceptionId", this.nextExceptionId++);
        details.put("text", UNCAUGHT_TEXT);

        if (!callFrames.isEmpty() && callFrames.getFirst() instanceof Map<?, ?> first) {
            details.put("lineNumber", first.get("lineNumber"));
            details.put("columnNumber", first.get("columnNumber"));
            details.put("url", first.get("url"));
            details.put("stackTrace", Map.of("callFrames", callFrames));
        } else {
            details.put("lineNumber", 0);
            details.put("columnNumber", 0);
        }

        details.put("exception", thrown);

        return details;
    }
}
