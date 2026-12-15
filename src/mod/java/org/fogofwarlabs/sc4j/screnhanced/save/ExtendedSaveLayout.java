package org.fogofwarlabs.sc4j.screnhanced.save;

import org.fogofwarlabs.sc4j.scr.game.save.NativeSaveLayout;
import org.fogofwarlabs.sc4j.scr.game.save.SaveLayout;
import org.fogofwarlabs.sc4j.scr.game.save.SaveSection;
import org.fogofwarlabs.sc4j.scr.game.save.section.TriggerSection;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * The saved-game layout of SC:R Enhanced: the native layout with the format mark {@link #FORMAT_MARK} and the trigger part
 * {@link ExtendedTriggerSection}, which counts the running trigger records in DWORDs.
 */
public final class ExtendedSaveLayout implements SaveLayout {
    /**
     * The plain DWORD after the banner of a saved game in this layout, {@code "SCEX"}.
     */
    public static final int FORMAT_MARK = 'S' | 'C' << Byte.SIZE | 'E' << Short.SIZE | 'X' << (Integer.SIZE - Byte.SIZE);

    /**
     * Creates an {@link ExtendedSaveLayout} instance.
     */
    public ExtendedSaveLayout() {
    }

    /**
     * @return {@link #FORMAT_MARK}
     */
    @Override
    public int getFormatMark() {
        return FORMAT_MARK;
    }

    /**
     * Creates the parts between the pool parts and the trailer, in file order: the native parts ({@link NativeSaveLayout#createWorldParts()})
     * with {@link ExtendedTriggerSection} in place of {@link TriggerSection}.
     *
     * @return the created game parts
     */
    @Override
    public @NotNull List<@NotNull SaveSection> createWorldParts() {
        List<SaveSection> parts = new ArrayList<>(new NativeSaveLayout().createWorldParts());

        parts.replaceAll(part -> part instanceof TriggerSection ? new ExtendedTriggerSection() : part);

        return parts;
    }
}
