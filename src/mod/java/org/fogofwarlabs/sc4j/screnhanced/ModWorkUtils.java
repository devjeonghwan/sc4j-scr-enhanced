package org.fogofwarlabs.sc4j.screnhanced;

import org.fogofwarlabs.sc4j.base.exception.Exceptions;
import org.fogofwarlabs.sc4j.base.work.WorkScope;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Holds the work scope of the mod's run for the parts of SC:R Enhanced that the SC:R mod creates without one, such as the plugins of its games:
 * the scope that {@link ModWorkClientExtension} records when the SC:R mod loads. The tasks and threads started in it end when the run ends.
 */
public final class ModWorkUtils {
    private static volatile @Nullable WorkScope work;

    /**
     * Returns the work scope of the mod's run.
     *
     * @return the work scope recorded last
     * @throws IllegalStateException if no scope is recorded or the scope recorded last is closed
     */
    public static @NotNull WorkScope requireWork() {
        WorkScope current = work;

        if (current == null || current.isClosed()) {
            throw Exceptions.newIllegalStateException("SC:R Enhanced has no open work scope of a mod run.");
        }

        return current;
    }

    /**
     * Records the work scope of the mod's run.
     *
     * @param scope the work scope of the run
     */
    static void setWork(@NotNull WorkScope scope) {
        work = scope;
    }


    /**
     * Creates a {@link ModWorkUtils} instance.
     */
    private ModWorkUtils() {
    }
}
