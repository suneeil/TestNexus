package org.sun.testnexus.report;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;
import java.util.Map;

/** Holds the current test/fixture context and supports nested lifecycle scopes. */
public final class ReportContextRegistry {
    private static final InheritableThreadLocal<Deque<ReportContext>> CONTEXTS =
            new InheritableThreadLocal<>() {
                @Override
                protected Deque<ReportContext> initialValue() {
                    return new ArrayDeque<>();
                }

                @Override
                protected Deque<ReportContext> childValue(Deque<ReportContext> parentValue) {
                    return new ArrayDeque<>(parentValue);
                }
            };

    private ReportContextRegistry() {
    }

    public static Optional<ReportContext> current() {
        return Optional.ofNullable(CONTEXTS.get().peek());
    }

    public static Optional<Map<String, String>> currentHosts() {
        return current().map(context -> context.state().hosts());
    }

    static Scope activate(ReportContext context) {
        CONTEXTS.get().push(context);
        return new Scope(context);
    }

    static final class Scope implements AutoCloseable {
        private final ReportContext context;
        private boolean closed;

        private Scope(ReportContext context) {
            this.context = context;
        }

        @Override
        public void close() {
            if(closed) {
                return;
            }
            Deque<ReportContext> contexts = CONTEXTS.get();
            if(!contexts.isEmpty() && contexts.peek() == context) {
                contexts.pop();
            } else {
                contexts.remove(context);
            }
            if(contexts.isEmpty()) {
                CONTEXTS.remove();
            }
            closed = true;
        }
    }
}
