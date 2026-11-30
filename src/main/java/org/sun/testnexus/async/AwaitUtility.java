package org.sun.testnexus.async;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.awaitility.Awaitility;


import java.util.concurrent.Callable;
import java.util.function.Predicate;


import static java.util.concurrent.TimeUnit.MINUTES;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.awaitility.Awaitility.with;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class AwaitUtility {
    /**
     * waits until specific condition is satisfied with a configurable timeout
     * @param callable
     * @param predicate
     * @param timeOutInSeconds
     * @return
     * @param <T>
     */
    public static <T> T verifyPredicate(final Callable<T> callable, final Predicate<T> predicate, long timeOutInSeconds) {
        return Awaitility.waitAtMost(timeOutInSeconds, SECONDS).ignoreExceptions().until(callable, predicate);
    }

    /**
     * Waits until a specified condition (predicate) is satisfied with fixed polling interval
     * @param callable
     * @param predicate
     * @return
     * @param <T>
     */
    public static <T> T verifyPredicateWithFixedIntervals(final Callable<T> callable, final Predicate<T> predicate) {
        return with().pollDelay(30, SECONDS).pollInterval(3, MINUTES).ignoreExceptions()
                .until(callable, predicate);
    }


    public static <T> T verifyPredicate(final Callable<T> callable, final Predicate<T> predicate, long timeOutInSeconds, long poolIntervalInSeconds) {
        return Awaitility.waitAtMost(timeOutInSeconds, SECONDS)
                .pollInterval(poolIntervalInSeconds, SECONDS)
                .ignoreExceptions().until(callable, predicate);
    }

}
