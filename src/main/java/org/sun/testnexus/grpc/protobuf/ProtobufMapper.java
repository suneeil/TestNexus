package org.sun.testnexus.grpc.protobuf;

import com.google.protobuf.Message;
import java.util.Map;

/**
 * Interface for implementing custom field mapping strategies during Protobuf conversion.
 *
 * <p>This interface allows you to customize how fields are mapped between POJOs and Protobuf
 * messages, enabling advanced scenarios like:
 * <ul>
 *     <li>Field name transformations (e.g., camelCase to snake_case)</li>
 *     <li>Complex type conversions (e.g., Date to Timestamp)</li>
 *     <li>Nested object handling with custom logic</li>
 *     <li>Field filtering or enrichment during conversion</li>
 *     <li>Conditional mapping based on field values</li>
 * </ul>
 *
 * <p><b>Thread Safety:</b> Implementations of this interface should be thread-safe
 * if used in parallel test execution environments.
 *
 * <p><b>Basic Usage Example:</b>
 * <pre>
 *
 *     // Create a custom mapper for field name transformation
 *     ProtobufMapper snakeCaseMapper = new ProtobufMapper() {
 *         &#64;Override
 *         public Map&lt;String, Object&gt; mapToProtobufFields(Object source) {
 *             Map&lt;String, Object&gt; fields = new HashMap&lt;&gt;();
 *             // Convert camelCase POJO fields to snake_case protobuf fields
 *             fields.put("user_name", ((User) source).getUsername());
 *             fields.put("email_address", ((User) source).getEmailAddress());
 *             return fields;
 *         }
 *
 *         &#64;Override
 *         public &lt;T&gt; T mapFromProtobuf(Message protobuf, Class&lt;T&gt; targetType) {
 *             // Convert snake_case protobuf fields back to camelCase POJO
 *             UserProto proto = (UserProto) protobuf;
 *             User user = new User();
 *             user.setUserName(proto.getUserName());
 *             user.setEmailAddress(proto.getEmailAddress());
 *             return (T) user;
 *         }
 *     };
 *
 *     // Use the mapper
 *     UserProto proto = ProtobufConverter.toProtobuf(user, UserProto.class, snakeCaseMapper);
 * </pre>
 *
 * <p><b>Advanced Example - Timestamp Conversion:</b>
 * <pre>
 *
 *     public class TimestampMapper implements ProtobufMapper {
 *         &#64;Override
 *         public Map&lt;String, Object&gt; mapToProtobufFields(Object source) {
 *             Map&lt;String, Object&gt; fields = new HashMap&lt;&gt;();
 *             if (source instanceof Event) {
 *                 Event event = (Event) source;
 *                 // Convert Java Date to Protobuf Timestamp
 *                 Timestamp timestamp = Timestamps.fromMillis(event.getCreatedDate().getTime());
 *                 fields.put("created_timestamp", timestamp);
 *                 fields.put("event_name", event.getName());
 *             }
 *             return fields;
 *         }
 *
 *         &#64;Override
 *         public &lt;T&gt; T mapFromProtobuf(Message protobuf, Class&lt;T&gt; targetType) {
 *             EventProto proto = (EventProto) protobuf;
 *             Event event = new Event();
 *             // Convert Protobuf Timestamp back to Java Date
 *             event.setCreatedDate(new Date(Timestamps.toMillis(proto.getCreatedTimestamp())));
 *             event.setName(proto.getEventName());
 *             return (T) event;
 *         }
 *     }
 * </pre>
 *
 * <p><b>Conditional Mapping Example:</b>
 * <pre>
 *
 *     public class ConditionalMapper implements ProtobufMapper {
 *         &#64;Override
 *         public Map&lt;String, Object&gt; mapToProtobufFields(Object source) {
 *             Map&lt;String, Object&gt; fields = new HashMap&lt;&gt;();
 *             User user = (User) source;
 *
 *             fields.put("name", user.getName());
 *
 *             // Only include email if verified
 *             if (user.isEmailVerified()) {
 *                 fields.put("email", user.getEmail());
 *             }
 *
 *             // Set status based on multiple conditions
 *             String status = user.isActive() ? "ACTIVE" : "INACTIVE";
 *             fields.put("status", status);
 *
 *             return fields;
 *         }
 *
 *         &#64;Override
 *         public &lt;T&gt; T mapFromProtobuf(Message protobuf, Class&lt;T&gt; targetType) {
 *             // Implement reverse mapping
 *             return null;
 *         }
 *     }
 * </pre>
 *
 * @see ProtobufConverter
 */
@FunctionalInterface
public interface ProtobufMapper {

    /**
     * Maps a source object to a field map suitable for Protobuf conversion.
     *
     * <p>This method is called by {@link ProtobufConverter} before converting
     * a POJO to a Protobuf message. The returned map should contain field names
     * (as they appear in the Protobuf message) mapped to their values.
     *
     * <p><b>Guidelines:</b>
     * <ul>
     *     <li>Return field names exactly as they appear in the .proto definition</li>
     *     <li>Handle null values appropriately (exclude or use default values)</li>
     *     <li>Convert complex types to Protobuf-compatible types</li>
     *     <li>Maintain consistent field naming conventions</li>
     * </ul>
     *
     * @param source The source object to map (typically a POJO).
     * @return A map of field names to values for Protobuf message construction.
     * @throws ProtobufConversionException If mapping fails.
     */
    Map<String, Object> mapToProtobufFields(Object source);

    /**
     * Maps a Protobuf message to a target POJO type.
     *
     * <p>This method provides the reverse mapping from {@link #mapToProtobufFields}.
     * Implement this when you need custom logic for converting Protobuf messages
     * back to POJOs.
     *
     * <p><b>Default Implementation:</b> Returns null, which tells {@link ProtobufConverter}
     * to use standard JSON-based conversion instead of custom mapping.
     *
     * <p><b>Guidelines:</b>
     * <ul>
     *     <li>Handle all fields mapped in {@link #mapToProtobufFields}</li>
     *     <li>Provide sensible defaults for missing fields</li>
     *     <li>Convert Protobuf types back to POJO-compatible types</li>
     *     <li>Maintain consistency with the forward mapping</li>
     * </ul>
     *
     * @param protobuf  The Protobuf message to convert from.
     * @param targetType The target POJO class type.
     * @param <T> The target type parameter.
     * @return The converted POJO instance, or null to use default conversion.
     * @throws ProtobufConversionException If mapping fails.
     */
    default <T> T mapFromProtobuf(Message protobuf, Class<T> targetType) {
        // Default implementation returns null, signaling to use standard conversion
        return null;
    }
}
