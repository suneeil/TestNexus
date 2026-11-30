package org.sun.testnexus.playwright;

import io.qameta.allure.listener.StepLifecycleListener;
import io.qameta.allure.model.StepResult;

/** Removes input values that Allure Playwright 2.35.3 can misidentify as selectors. */
public final class AllurePlaywrightStepRedactor implements StepLifecycleListener {
    @Override
    public void beforeStepStart(StepResult step) {
        String name = step.getName();
        if (name == null) {
            return;
        }
        // The adapter uses the first String argument as the target, including for locator input actions.
        if (name.startsWith("Fill ") && name.endsWith(" with <redacted>")) {
            step.setName("Fill <redacted>");
        } else if (name.startsWith("Type <redacted> into ")) {
            step.setName("Type <redacted>");
        } else if (name.startsWith("Press <redacted> on ")) {
            step.setName("Press <redacted>");
        }
    }
}
