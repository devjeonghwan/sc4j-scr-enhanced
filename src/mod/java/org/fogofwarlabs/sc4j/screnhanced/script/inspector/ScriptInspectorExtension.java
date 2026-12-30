package org.fogofwarlabs.sc4j.screnhanced.script.inspector;

import org.fogofwarlabs.sc4j.manifest.settings.IntegerSetting;
import org.fogofwarlabs.sc4j.manifest.settings.SettingDefinition;
import org.fogofwarlabs.sc4j.manifest.text.LocalizedText;
import org.fogofwarlabs.sc4j.scr.client.configuration.ScrLaunchOptions;
import org.fogofwarlabs.sc4j.scr.client.extension.ScrClientExtension;
import org.fogofwarlabs.sc4j.scr.game.extension.ScrRunListener;
import org.fogofwarlabs.sc4j.screnhanced.script.ScriptSimulationExtension;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Map;

/**
 * Declares the launch option of the DevTools console ({@link #INSPECT}), whose port {@link ScriptSimulationExtension} opens when the client
 * starts.
 */
public final class ScriptInspectorExtension implements ScrClientExtension {
    /**
     * The launch option {@code --inspect <port>}: the port of the DevTools console on this computer.
     */
    public static final @NotNull IntegerSetting INSPECT = new IntegerSetting("inspect", LocalizedText.of(Map.of("en", "DevTools console port")),
                                                                             null, false, null, null, 1, ScriptGameInspector.LARGEST_PORT);

    /**
     * Creates a {@link ScriptInspectorExtension} instance.
     */
    public ScriptInspectorExtension() {
    }

    /**
     * Declares launch options of the mod behind the client's own ({@link ScrLaunchOptions#SCHEMA}), once, when the mod registers its client. The
     * game and simulation extensions get their values when the client starts ({@link ScrRunListener#onClientStarted}).
     *
     * @return {@link #INSPECT}
     */
    @Override
    public @NotNull List<@NotNull SettingDefinition<?>> getLaunchOptions() {
        return List.of(INSPECT);
    }
}
