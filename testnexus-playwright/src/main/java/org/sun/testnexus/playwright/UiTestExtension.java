package org.sun.testnexus.playwright;

import com.microsoft.playwright.Page;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ParameterContext;
import org.junit.jupiter.api.extension.ParameterResolutionException;
import org.junit.jupiter.api.extension.ParameterResolver;
import org.junit.platform.commons.support.AnnotationSupport;

/** Owns one Playwright session for each UI test invocation. */
public final class UiTestExtension implements BeforeEachCallback, AfterEachCallback, ParameterResolver {
    private static final ExtensionContext.Namespace NAMESPACE =
            ExtensionContext.Namespace.create(UiTestExtension.class);

    @Override
    public void beforeEach(ExtensionContext context) {
        var evidence = new TestEvidenceManager(context);
        try {
            var session = PlaywrightSession.open(PlaywrightConfig.load(), evidence);
            context.getStore(NAMESPACE).put(SessionState.class, new SessionState(session, evidence));
        } catch (RuntimeException | Error failure) {
            try {
                evidence.close();
            } catch (Exception cleanupFailure) {
                failure.addSuppressed(cleanupFailure);
            }
            throw failure;
        }
    }

    @Override
    public boolean supportsParameter(ParameterContext parameter, ExtensionContext context) {
        var executable = parameter.getDeclaringExecutable();
        return parameter.getParameter().getType() == Page.class
                && (context.getTestMethod().filter(executable::equals).isPresent()
                || AnnotationSupport.isAnnotated(executable, BeforeEach.class)
                || AnnotationSupport.isAnnotated(executable, AfterEach.class));
    }

    @Override
    public Page resolveParameter(ParameterContext parameter, ExtensionContext context) {
        SessionState state = context.getStore(NAMESPACE).get(SessionState.class, SessionState.class);
        if (state == null) {
            throw new ParameterResolutionException("Playwright session is unavailable for " + context.getDisplayName());
        }
        return state.session().page();
    }

    @Override
    public void afterEach(ExtensionContext context) throws Exception {
        SessionState state = context.getStore(NAMESPACE).remove(SessionState.class, SessionState.class);
        if (state == null) {
            return;
        }

        Throwable failure = context.getExecutionException().orElse(null);
        try (var evidence = state.evidence(); var session = state.session()) {
            session.captureEvidence(evidence, failure);
        } catch (Exception | Error cleanupFailure) {
            if (failure == null) {
                throw cleanupFailure;
            }
            failure.addSuppressed(cleanupFailure);
        }
    }

    private record SessionState(PlaywrightSession session, TestEvidenceManager evidence) {
    }
}
