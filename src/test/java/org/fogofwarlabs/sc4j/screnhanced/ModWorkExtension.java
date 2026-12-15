package org.fogofwarlabs.sc4j.screnhanced;

import org.fogofwarlabs.sc4j.scr.core.test.TestWorkUtils;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

/**
 * Records the shared work scope of the tests ({@link TestWorkUtils#getScope()}) as the mod run's work scope ({@link ModWorkUtils}) before each
 * test class and each test. The JUnit extension services of the test resources name it, so it extends every test.
 */
public final class ModWorkExtension implements BeforeAllCallback, BeforeEachCallback {
    /**
     * Creates a {@link ModWorkExtension} instance.
     */
    public ModWorkExtension() {
    }

    /**
     * Callback that is invoked once before all tests in the current container.
     * <p>
     * Records the shared work scope of the tests as the mod run's work scope.
     *
     * @param context the current extension context; never {@code null}
     */
    @Override
    public void beforeAll(@NotNull ExtensionContext context) {
        ModWorkUtils.setWork(TestWorkUtils.getScope());
    }

    /**
     * Callback that is invoked before an individual test and any user-defined setup methods for that test have been executed.
     * <p>
     * Records the shared work scope of the tests as the mod run's work scope.
     *
     * @param context the current extension context; never {@code null}
     */
    @Override
    public void beforeEach(@NotNull ExtensionContext context) {
        ModWorkUtils.setWork(TestWorkUtils.getScope());
    }
}
