package org.sun.testnexus.playwright;

import com.microsoft.playwright.Page;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertSame;

class UiTestSmokeTest {
    private Page fixturePage;

    @BeforeEach
    void setUp(Page page) {
        fixturePage = page;
        page.setContent("""
                <input aria-label="Name">
                <button onclick="document.querySelector('output').textContent =
                    document.querySelector('input').value">Save</button>
                <output></output>
                """);
    }

    @UiTest
    void savesNameUsingInjectedPage(Page page) {
        assertSame(fixturePage, page);
        page.getByLabel("Name").fill("Ada");
        page.getByText("Save").click();
        assertThat(page.locator("output")).hasText("Ada");
    }

    @AfterEach
    void usesSamePageInTeardown(Page page) {
        assertSame(fixturePage, page);
    }
}
