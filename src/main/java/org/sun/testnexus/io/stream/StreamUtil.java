package org.sun.testnexus.io.stream;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.Iterator;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

/**
 * Utility method for working with Java Stream and Iterators
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public abstract class StreamUtil {

    /**
     * Converts as {@Link Iterator} to a {@Link Stream}.
     *
     * @param sourceIterator The iterator to convert to a strem
     * @return A sequential stream of elements from the iterator
     * @param <T> The type of element from the iterator
     */

    public static <T> Stream<T> asStream(Iterator<T> sourceIterator) {
        return asStream(sourceIterator, false);
    }

    static <T> Stream<T> asStream(Iterator<T> sourceIterator, boolean parallel) {
        Iterable<T> iterable = () -> sourceIterator;
        return StreamSupport.stream(iterable.spliterator(), parallel);
    }

}
