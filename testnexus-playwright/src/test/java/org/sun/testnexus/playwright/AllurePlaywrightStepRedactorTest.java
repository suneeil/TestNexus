package org.sun.testnexus.playwright;

import io.qameta.allure.listener.StepLifecycleListener;
import io.qameta.allure.model.StepResult;
import org.junit.jupiter.api.Test;

import java.util.ServiceLoader;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AllurePlaywrightStepRedactorTest {
    @Test
    void removesInputFromAdapterStepTitles() {
        var listener = ServiceLoader.load(StepLifecycleListener.class).stream()
                .filter(provider -> provider.type() == AllurePlaywrightStepRedactor.class)
                .findFirst().orElseThrow().get();

        assertTitle(listener, "Fill sensitive text with <redacted>", "Fill <redacted>");
        assertTitle(listener, "Type <redacted> into sensitive text", "Type <redacted>");
        assertTitle(listener, "Press <redacted> on sensitive text", "Press <redacted>");
        assertTitle(listener, "Click Save", "Click Save");
    }

    private static void assertTitle(StepLifecycleListener listener, String original, String expected) {
        var step = new StepResult().setName(original);
        listener.beforeStepStart(step);
        assertEquals(expected, step.getName());
    }
}
