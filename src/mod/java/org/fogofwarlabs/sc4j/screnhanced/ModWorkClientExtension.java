package org.fogofwarlabs.sc4j.screnhanced;

import org.fogofwarlabs.sc4j.engine.mod.ModContext;
import org.fogofwarlabs.sc4j.scr.client.extension.ScrClientExtension;
import org.fogofwarlabs.sc4j.scr.client.extension.ScrTextPresenter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Records the work scope of the mod's run ({@link ModContext#getWork()}) in {@link ModWorkUtils} when the SC:R mod registers its client. It is
 * the first client extension of the mod, so it is asked on every load; it creates no text presenter.
 */
public final class ModWorkClientExtension implements ScrClientExtension {
    /**
     * Creates a {@link ModWorkClientExtension} instance.
     */
    public ModWorkClientExtension() {
    }

    /**
     * Creates the presenter of the client's texts, once, when the mod registers its client.
     * <p>
     * Records the work scope of the run ({@link ModWorkUtils}) and creates no presenter.
     *
     * @param context the context of the mod, with its settings and the run's translator
     * @return {@code null}, as the extension does not change how texts are shown
     */
    @Override
    public @Nullable ScrTextPresenter createTextPresenter(@NotNull ModContext context) {
        ModWorkUtils.setWork(context.getWork());

        return null;
    }
}
