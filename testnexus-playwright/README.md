# TestNexus Playwright

This Java 27 module provides a JUnit 5 extension that creates and closes a Playwright browser, context, and page for each test.

Use `org.sun.testnexus:testnexus-playwright:1.1-SNAPSHOT` as a test dependency in a Maven project with a JUnit Jupiter engine. Write a test method with the following shape:

```java
@UiTest
void showsHeading(Page page) {
    page.setContent("<h1>Welcome</h1>");
    assertThat(page.locator("h1")).hasText("Welcome");
}
```

Import `UiTest` from `org.sun.testnexus.playwright`, `Page` from `com.microsoft.playwright`, and `assertThat` from `com.microsoft.playwright.assertions.PlaywrightAssertions`. Per-test JUnit setup and teardown methods can also accept a `Page` parameter.

Set `testNexus.ui.browser` to `chromium` (default), `firefox`, or `webkit`. Set `testNexus.ui.headless=false` for a headed run with a display. Optional properties include `testNexus.ui.base-url`, `testNexus.ui.executable-path`, and the positive millisecond timeouts `testNexus.ui.launch-timeout-ms`, `testNexus.ui.action-timeout-ms`, and `testNexus.ui.navigation-timeout-ms` (default 30,000 each). Environment variables such as `TESTNEXUS_UI_BROWSER` are used when their corresponding system property is unset.

Provision matching Playwright browser binaries for the selected browser. From the repository root, run:

```sh
mvn -f testnexus-playwright/pom.xml -DfailIfNoTests=true test
mvn -f testnexus-playwright/pom.xml -DfailIfNoTests=true -DtestNexus.ui.browser=firefox test
mvn -f testnexus-playwright/pom.xml -DfailIfNoTests=true -DtestNexus.ui.browser=webkit test
```

## Allure action steps and reports

The module supplies Allure JUnit and Allure Playwright Java adapters at version 2.35.3. To record native Playwright actions as timed Allure steps, add the AspectJ weaver to the consumer's test dependencies and configure the Surefire fork. The example uses AspectJ 1.9.27 for Java 27. Merge these settings into the consumer's existing POM.

```xml
<properties>
    <aspectj.version>1.9.27</aspectj.version>
    <ui.workers>1</ui.workers>
    <argLine></argLine>
    <allure.results.directory>${project.build.directory}/ui-result/allure-results</allure.results.directory>
    <ui.allure.report.directory>${project.build.directory}/ui-result/allure-report</ui.allure.report.directory>
</properties>

<dependencies>
    <!-- Add alongside testnexus-playwright and your JUnit Jupiter engine. -->
    <dependency>
        <groupId>org.aspectj</groupId>
        <artifactId>aspectjweaver</artifactId>
        <version>${aspectj.version}</version>
        <scope>test</scope>
    </dependency>
</dependencies>

<build>
    <plugins>
        <plugin>
            <groupId>org.apache.maven.plugins</groupId>
            <artifactId>maven-surefire-plugin</artifactId>
            <version>3.5.4</version>
            <configuration>
                <argLine>@{argLine} -javaagent:"${settings.localRepository}/org/aspectj/aspectjweaver/${aspectj.version}/aspectjweaver-${aspectj.version}.jar"</argLine>
                <systemPropertyVariables>
                    <allure.results.directory>${allure.results.directory}</allure.results.directory>
                    <junit.jupiter.execution.parallel.enabled>true</junit.jupiter.execution.parallel.enabled>
                    <junit.jupiter.execution.parallel.config.strategy>fixed</junit.jupiter.execution.parallel.config.strategy>
                    <junit.jupiter.execution.parallel.config.fixed.parallelism>${ui.workers}</junit.jupiter.execution.parallel.config.fixed.parallelism>
                    <junit.jupiter.execution.parallel.config.fixed.max-pool-size>${ui.workers}</junit.jupiter.execution.parallel.config.fixed.max-pool-size>
                </systemPropertyVariables>
            </configuration>
        </plugin>
        <plugin>
            <groupId>io.qameta.allure</groupId>
            <artifactId>allure-maven</artifactId>
            <version>2.15.0</version>
            <configuration>
                <resultsDirectory>${allure.results.directory}</resultsDirectory>
                <reportDirectory>${ui.allure.report.directory}</reportDirectory>
                <reportVersion>2.44.1</reportVersion>
                <singleFile>true</singleFile>
            </configuration>
            <executions>
                <execution>
                    <id>generate-ui-report</id>
                    <phase>verify</phase>
                    <goals><goal>report</goal></goals>
                </execution>
            </executions>
        </plugin>
    </plugins>
</build>
```

For action steps with redacted entered values and with automatic Playwright adapter evidence disabled, copy the settings from [allure.properties](src/test/resources/allure.properties) into the consumer's `src/test/resources/allure.properties`. In redacted mode, the module also removes the target text from automatic Fill, Type, and Press step titles because the adapter can mistake the input for the target. Preinstall the matching browsers before starting Surefire so the browser installer writes its download output in a separate process.

Running `mvn test` writes raw results. Running `mvn verify` also generates HTML after the test phase succeeds. Use separate directories for successive runs if you want to retain per-run results without mixing them. For example, from the TestNexus root:

```sh
ui_report_root=$(mktemp -d)
mvn -B -f testnexus-playwright/pom.xml -DfailIfNoTests=true \
  -Dallure.results.directory="$ui_report_root/results" \
  -Dui.allure.report.directory="$ui_report_root/html" verify
```

The module verification run includes a deliberately failed fixture in the Allure results. The surrounding JUnit test checks that Allure reported that fixture as failed and Maven expects the surrounding verification test itself to pass.

## Failure evidence

TestNexus screenshots open pages and collects browser console errors and uncaught JavaScript exceptions when a UI test fails. The extension can also record browser video and a Playwright trace. Each invocation writes into its own directory under `testNexus.ui.evidence-directory` (default `target/ui-evidence`), then attaches retained files to the owning Allure test when an Allure result is active.

| Setting | Default |
| --- | --- |
| `testNexus.ui.screenshot` | `failure` |
| `testNexus.ui.browser-logs` | `failure` |
| `testNexus.ui.video` | `off` |
| `testNexus.ui.trace` | `off` |

Each option accepts `off`, `failure`, or `always`. Failure-only retention discards passing and aborted recordings. Settings are available through JUnit configuration parameters, JVM properties, or environment variables such as `TESTNEXUS_UI_TRACE`. Evidence may contain application data. The Allure configuration above disables overlapping captures from the upstream adapter.

The extension captures evidence before it closes the context and attaches finalized videos after closure. A launch failure before a page exists has no page screenshot. For consumer-managed teardown, keep pages open until the extension runs if screenshots are required.

The module's `FailureEvidenceTest` launches local fixture tests with intentional setup, test-body, and teardown failures. Their failed results are expected in the generated Allure report.

## Parallel UI execution

The Maven configuration above runs one JUnit worker by default. Pass `-Dui.workers=2` or `-Dui.workers=4` to increase that fixed pool for the Surefire fork. JUnit applies the limit per fork. Consumer projects that use multiple forks must account for all their pools when choosing the worker count.

`@UiTest` methods are eligible for concurrent execution when JUnit parallel execution is enabled. Each invocation creates its own Playwright instance, browser, context, and page, and uses them on its JUnit worker through teardown. Keep the default per-method test instance lifecycle, avoid sharing mutable fixture state between tests, and use same-thread JUnit timeouts if the test works with Playwright. Use separate browser contexts for separate tests even when they point at the same URL.

`ParallelUiTest` runs two waves at each of two and four workers, with a separate JUnit launcher request for each wave and ordinary `@UiTest` methods as participants. Its intentionally failing fixtures make retained evidence available for assertions. The outer verification checks actual overlap, cookie and local storage isolation, and byte-for-byte correspondence between each invocation's evidence and its Allure attachments.

## Verify an independent Maven consumer

Install the library artifacts with `mvn -B -f pom-reactor.xml install` from the TestNexus root. A separate Java 27 Maven project can then declare `org.sun.testnexus:testnexus-playwright:1.1-SNAPSHOT` in test scope. Use the same local Maven repository for installation and consumer builds. The consumer supplies its JUnit engine, AspectJ agent configuration, and Allure Maven plugin as shown above.

Use fresh consumer-local output directories for repeat runs. Allure reads all results in the configured input directory, including files from earlier runs if that directory is reused. Post-install smoke verification can be performed separately for the root `org.sun.testnexus:testNexus:1.1-SNAPSHOT` artifact using a consumer that declares only that library. Its build requires Java 27 and its dependency graph is independent of the Playwright module.
