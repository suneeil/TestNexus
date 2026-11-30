package org.sun.testnexus.grpc.protobuf;

/**
 * Custom exception thrown when Protobuf conversion operations fail.
 *
 * <p>This exception is used throughout the protobuf conversion utilities to provide
 * clear error messages when conversions between POJOs, JSON, and Protobuf messages fail.
 *
 * <p><b>Common Scenarios:</b>
 * <ul>
 *     <li>Failed POJO to Protobuf conversion due to incompatible types</li>
 *     <li>Failed JSON parsing or merging into Protobuf messages</li>
 *     <li>Missing required fields during conversions</li>
 *     <li>Type mismatches between source and target</li>
 *     <li>Reflection errors when accessing builders or methods</li>
 * </ul>
 *
 * <p><b>Usage Example:</b>
 * <pre>
 *     try {
 *         UserProto user = ProtobufConverter.toProtobuf(userPojo, UserProto.class);
 *     } catch (ProtobufConversionException e) {
 *         logger.error("Failed to convert user: {}", e.getMessage(), e);
 *         // Handle gracefully
 *     }
 * </pre>
 *
 * @see ProtobufConverter
 * @see ProtobufTestHelper
 */
public class ProtobufConversionException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Constructs a new ProtobufConversionException with the specified detail message.
     *
     * @param message The detail message explaining the conversion failure.
     */
    public ProtobufConversionException(String message) {
        super(message);
    }

    /**
     * Constructs a new ProtobufConversionException with the specified detail message and cause.
     *
     * @param message The detail message explaining the conversion failure.
     * @param cause   The underlying cause of the conversion failure.
     */
    public ProtobufConversionException(String message, Throwable cause) {
        super(message, cause);
    }

    /**
     * Constructs a new ProtobufConversionException with the specified cause.
     * The detail message is set to the cause's message.
     *
     * @param cause The underlying cause of the conversion failure.
     */
    public ProtobufConversionException(Throwable cause) {
        super(cause);
    }
}
