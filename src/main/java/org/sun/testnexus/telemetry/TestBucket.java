package org.sun.testnexus.telemetry;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Annotation to categorize test into functional buckets for metric filtering.
 * <p>
 *     This annotation allows consumers to group tests by functional area, feature, or any
 *     custom categorization scheme. The bucket value is emitted as a metric label
 * </p>
 */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
public @interface TestBucket {
    /**
     * The bucket name for categorizing this test.
     * <p>
     *     Recommended naming convention: Lowercase with underscores.
     * <p>
     * Examples:
     * <ul>
     *     <li>"asset_deployment"</>
     *     <li>"data_management"</>
     *    <li>"user_authentication"</>
     *    <li>"reporting"</>
     *    <li>"integration"</>
     * </ul>
     *
     * @return the bucket name
     */
    String value();
}
