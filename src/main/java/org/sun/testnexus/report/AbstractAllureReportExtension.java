package org.sun.testnexus.report;

import io.qameta.allure.Allure;
import io.qameta.allure.model.FixtureResult;
import io.qameta.allure.model.Status;
import io.qameta.allure.model.StatusDetails;
import io.qameta.allure.model.TestResultContainer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.extension.AfterTestExecutionCallback;
import org.junit.jupiter.api.extension.AfterAllCallback;
import org.junit.jupiter.api.extension.BeforeTestExecutionCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.InvocationInterceptor;
import org.junit.jupiter.api.extension.ReflectiveInvocationContext;

import java.lang.reflect.Method;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.UUID;

abstract class AbstractAllureReportExtension implements BeforeTestExecutionCallback,
        AfterTestExecutionCallback, AfterAllCallback, InvocationInterceptor {
    private static final String SCOPE_KEY = "report-scope";
    private static final ConcurrentMap<StateKey, ReportState> STATES = new ConcurrentHashMap<>();

    private final ReportProtocol protocol;

    AbstractAllureReportExtension(ReportProtocol protocol) {
        this.protocol = protocol;
    }

    @Override
    public void beforeTestExecution(ExtensionContext context) {
        validateProtocolAnnotation(context.getRequiredTestClass());
        String allureUuid = Allure.getLifecycle().getCurrentTestCaseOrStep()
                .orElseThrow(() -> new IllegalStateException(
                        "Allure has no active test context. Ensure allure-jupiter is on the test runtime classpath."));
        ReportState state = state(context);
        ensureContainer(context, state);
        Allure.getLifecycle().updateTestContainer(state.containerUuid(), container -> {
            synchronized (container) {
                if(!container.getChildren().contains(allureUuid)) {
                    container.getChildren().add(allureUuid);
                }
            }
        });
        ReportContext reportContext = new ReportContext(
                context.getUniqueId(), allureUuid, protocol, ReportContext.OwnerType.TEST, state(context));
        store(context).put(SCOPE_KEY, ReportContextRegistry.activate(reportContext));
    }

    @Override
    public void afterTestExecution(ExtensionContext context) {
        ReportContextRegistry.Scope scope = store(context).remove(SCOPE_KEY, ReportContextRegistry.Scope.class);
        if(scope != null) {
            scope.close();
        }
    }

    @Override
    public void afterAll(ExtensionContext context) {
        ReportState state = STATES.remove(new StateKey(context.getRequiredTestClass(), protocol));
        if(state != null && state.containerStarted()) {
            Allure.getLifecycle().stopTestContainer(state.containerUuid());
            Allure.getLifecycle().writeTestContainer(state.containerUuid());
        }
    }

    @Override
    public void interceptBeforeAllMethod(Invocation<Void> invocation,
                                         ReflectiveInvocationContext<Method> invocationContext,
                                         ExtensionContext extensionContext) throws Throwable {
        interceptFixture(invocation, invocationContext.getExecutable(), extensionContext, true);
    }

    @Override
    public void interceptAfterAllMethod(Invocation<Void> invocation,
                                        ReflectiveInvocationContext<Method> invocationContext,
                                        ExtensionContext extensionContext) throws Throwable {
        interceptFixture(invocation, invocationContext.getExecutable(), extensionContext, false);
    }

    private void interceptFixture(Invocation<Void> invocation, Method method,
                                  ExtensionContext extensionContext, boolean setup) throws Throwable {
        validateProtocolAnnotation(extensionContext.getRequiredTestClass());
        String fixtureName = fixtureName(extensionContext.getRequiredTestClass(), method, setup);
        ReportState state = state(extensionContext);
        ensureContainer(extensionContext, state);
        String fixtureUuid = UUID.randomUUID().toString();
        FixtureResult fixture = new FixtureResult().setName(fixtureName);
        if(setup) {
            Allure.getLifecycle().startPrepareFixture(state.containerUuid(), fixtureUuid, fixture);
        } else {
            Allure.getLifecycle().startTearDownFixture(state.containerUuid(), fixtureUuid, fixture);
        }
        ReportContext reportContext = new ReportContext(
                extensionContext.getUniqueId() + ":" + method.toGenericString(),
                fixtureUuid,
                protocol,
                ReportContext.OwnerType.FIXTURE,
                state);
        try (ReportContextRegistry.Scope ignored = ReportContextRegistry.activate(reportContext)) {
            invocation.proceed();
            Allure.getLifecycle().updateFixture(fixtureUuid, result -> result.setStatus(Status.PASSED));
        } catch (Throwable failure) {
            Allure.getLifecycle().updateFixture(fixtureUuid, result -> result
                    .setStatus(failure instanceof AssertionError ? Status.FAILED : Status.BROKEN)
                    .setStatusDetails(new StatusDetails().setMessage(failure.getMessage())));
            throw failure;
        } finally {
            Allure.getLifecycle().stopFixture(fixtureUuid);
        }
    }

    private String fixtureName(Class<?> concreteClass, Method method, boolean setup) {
        String prefix = setup ? "Setup_" : "Teardown_";
        String name = prefix + concreteClass.getSimpleName();
        if(method.getDeclaringClass() != concreteClass) {
            return name + " [declared by " + method.getDeclaringClass().getSimpleName()
                    + "." + method.getName() + "]";
        }

        long lifecycleMethodCount = java.util.Arrays.stream(concreteClass.getDeclaredMethods())
                .filter(candidate -> candidate.isAnnotationPresent(setup ? BeforeAll.class : AfterAll.class))
                .count();
        return lifecycleMethodCount > 1 ? name + "." + method.getName() : name;
    }

    private ExtensionContext.Store store(ExtensionContext context) {
        return context.getStore(ExtensionContext.Namespace.create(getClass(), context.getUniqueId()));
    }

    private ReportState state(ExtensionContext context) {
        return STATES.computeIfAbsent(
                new StateKey(context.getRequiredTestClass(), protocol), ignored -> new ReportState());
    }

    private void ensureContainer(ExtensionContext context, ReportState state) {
        if(state.startContainerOnce()) {
            Allure.getLifecycle().startTestContainer(new TestResultContainer()
                    .setUuid(state.containerUuid())
                    .setName(context.getRequiredTestClass().getSimpleName() + " " + protocol + " fixtures"));
        }
    }

    private void validateProtocolAnnotation(Class<?> testClass) {
        if(testClass.isAnnotationPresent(RestReport.class)
                && testClass.isAnnotationPresent(GrpcReport.class)) {
            throw new IllegalStateException(
                    "A test class cannot use both @RestReport and @GrpcReport: " + testClass.getName());
        }
    }

    private record StateKey(Class<?> testClass, ReportProtocol protocol) {
    }
}
