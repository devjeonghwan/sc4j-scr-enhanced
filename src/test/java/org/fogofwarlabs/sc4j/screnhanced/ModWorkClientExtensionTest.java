package org.fogofwarlabs.sc4j.screnhanced;

import org.fogofwarlabs.sc4j.scr.client.extension.ScrClientExtension;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ServiceLoader;

/**
 * Tests that {@link ModWorkClientExtension} is the first client extension, so the client asks it for a text presenter before any extension that
 * creates one.
 */
final class ModWorkClientExtensionTest {
    @Test
    void mod_work_client_extension_is_the_first_client_extension() {
        ServiceLoader.Provider<ScrClientExtension> first = ServiceLoader.load(ScrClientExtension.class, ScrClientExtension.class.getClassLoader())
                                                                        .stream()
                                                                        .findFirst()
                                                                        .orElseThrow();

        Assertions.assertEquals(ModWorkClientExtension.class, first.type());
    }
}
