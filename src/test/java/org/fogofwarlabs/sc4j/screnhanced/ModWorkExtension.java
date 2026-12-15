package org.fogofwarlabs.sc4j.screnhanced;

import org.fogofwarlabs.sc4j.scr.core.test.TestWorkUtils;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

/**
 * Records the shared work scope of the tests ({@link TestWorkUtils#getScope()}) as the mod run's work scope ({@link ModWorkUtils}) before each
 * test class and each test. The test resources name it, so it extends every test.
 */
public final class ModWorkExtension implements BeforeAllCallback, BeforeEachCallback {
    /**
     * Creates a {@link ModWorkExtension} instance.
     */
    public ModWorkExtension() {
    }

    /**
     * Records the shared work scope before the test class.
     *
     * @param context the context of the test class
     */
    @Override
    public void beforeAll(@NotNull ExtensionContext context) {
        ModWorkUtils.setWork(TestWorkUtils.getScope());
    }

    /**
     * Records the shared work scope before the test.
     *
     * @param context the context of the test
     */
    @Override
    public void beforeEach(@NotNull ExtensionContext context) {
        ModWorkUtils.setWork(TestWorkUtils.getScope());
    }
}
