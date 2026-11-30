package org.sun.testnexus.io;

import java.io.*;
import java.net.URL;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Objects;
import java.util.Properties;
import java.util.stream.Collectors;

public class ResourceUtil {

    private ResourceUtil() {
        throw new UnsupportedOperationException(
                "ResourceUtil is a utility class and cannot be instantiated"
        );
    }

    /**
     * Loads a classpath resource as an InputStream.
     *
     * @param resourceName name/path of the resource
     * @return InputStream for the resource
     * @throws IllegalArgumentException if the resource is not found
     */
    public static InputStream getResourceAsStream(String resourceName) {
        validateResourceName(resourceName);

        String normalizedName = normalizeResourceName(resourceName);

        InputStream stream = ResourceUtil.class
                .getClassLoader()
                .getResourceAsStream(normalizedName);

        if (stream == null) {
            throw new IllegalArgumentException(
                    "Resource not found: " + resourceName
            );
        }

        return stream;
    }

    /**
     * Loads a classpath resource as a URL.
     *
     * @param resourceName name/path of the resource
     * @return URL of the resource
     * @throws IllegalArgumentException if the resource is not found
     */
    public static URL getResource(String resourceName) {
        validateResourceName(resourceName);

        String normalizedName = normalizeResourceName(resourceName);

        URL url = ResourceUtil.class
                .getClassLoader()
                .getResource(normalizedName);

        if (url == null) {
            throw new IllegalArgumentException(
                    "Resource not found: " + resourceName
            );
        }

        return url;
    }

    /**
     * Loads a resource as a Reader.
     *
     * The caller is responsible for closing the returned Reader.
     *
     * @param resourceName name/path of the resource
     * @param charset charset used to decode the resource
     * @return Reader for the resource
     */
    public static Reader getResourceAsReader(
            String resourceName,
            Charset charset
    ) {
        Objects.requireNonNull(charset, "Charset cannot be null");

        return new InputStreamReader(
                getResourceAsStream(resourceName),
                charset
        );
    }

    /**
     * Loads a resource as a UTF-8 Reader.
     *
     * @param resourceName name/path of the resource
     * @return Reader for the resource
     */
    public static Reader getResourceAsReader(String resourceName) {
        return getResourceAsReader(resourceName, StandardCharsets.UTF_8);
    }

    /**
     * Reads the entire content of a resource as a String.
     *
     * @param resourceName name/path of the resource
     * @param charset charset used to decode the resource
     * @return resource content as a String
     * @throws IOException if an I/O error occurs
     */
    public static String getResourceAsString(
            String resourceName,
            Charset charset
    ) throws IOException {

        try (Reader reader = getResourceAsReader(resourceName, charset);
             BufferedReader bufferedReader = new BufferedReader(reader)) {

            return bufferedReader.lines()
                    .collect(Collectors.joining(System.lineSeparator()));
        }
    }

    /**
     * Reads the entire content of a resource as a UTF-8 String.
     *
     * @param resourceName name/path of the resource
     * @return resource content as a String
     * @throws IOException if an I/O error occurs
     */
    public static String getResourceAsString(
            String resourceName
    ) throws IOException {
        return getResourceAsString(
                resourceName,
                StandardCharsets.UTF_8
        );
    }

    /**
     * Reads the entire resource as a byte array.
     *
     * @param resourceName name/path of the resource
     * @return resource content as bytes
     * @throws IOException if an I/O error occurs
     */
    public static byte[] getResourceAsBytes(
            String resourceName
    ) throws IOException {

        try (InputStream stream = getResourceAsStream(resourceName)) {
            return stream.readAllBytes();
        }
    }


    public static String getResourceContent(String resourceName, Charset charset) throws IOException{
        try(InputStream is = getResourceAsStream(resourceName)) {
            return new String(is.readAllBytes(), charset);
        }
    }

    public static Properties loadProperties(String resourceName) throws IOException {
        Properties properties = new Properties();
        try(InputStream is = getResourceAsStream(resourceName)) {
            properties.load(is);
        }
        return properties;
    }

    public static byte[] getResourceAsByteArray(String resourceName) throws IOException {
        try(InputStream is = getResourceAsStream(resourceName)) {
            return is.readAllBytes();
        }
    }

    /**
     * Loads a .properties resource.
     *
     * @param resourceName name/path of the properties file
     * @return loaded Properties object
     * @throws IOException if an I/O error occurs
     */
    public static Properties getResourceAsProperties(
            String resourceName
    ) throws IOException {

        Properties properties = new Properties();

        try (InputStream stream = getResourceAsStream(resourceName)) {
            properties.load(stream);
        }

        return properties;
    }


    /**
     * Extract a resource to a temporary file
     * @param resourceName
     * @param prefix
     * @param suffix
     * @return
     */
    public static File extractResourceToTempFile(String resourceName, String prefix, String suffix) {
        try(InputStream is = getResourceAsStream(resourceName)) {
            File tempFile = File.createTempFile(prefix, suffix);
            tempFile.deleteOnExit();
            Files.copy(is, tempFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
            return tempFile;
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public static InputStream getResourceAsStream(String resourceName, ClassLoader loader) {
        InputStream stream = loader.getResourceAsStream(resourceName);
        if(stream == null) {
            throw new IllegalArgumentException("Resource not found: " + resourceName);
        }
        return stream;
    }

    public static File getResourceAsFile(String resourceName) {
        URL resourceUrl = getResource(resourceName);
        return new File(resourceUrl.getFile());
    }

    /**
     * Checks whether a classpath resource exists.
     *
     * @param resourceName name/path of the resource
     * @return true if the resource exists
     */
    public static boolean resourceExists(String resourceName) {
        if (resourceName == null || resourceName.isBlank()) {
            return false;
        }

        String normalizedName = normalizeResourceName(resourceName);

        return ResourceUtil.class
                .getClassLoader()
                .getResource(normalizedName) != null;
    }

    private static void validateResourceName(String resourceName) {
        if (resourceName == null || resourceName.isBlank()) {
            throw new IllegalArgumentException(
                    "Resource name cannot be null or blank"
            );
        }
    }

    private static String normalizeResourceName(String resourceName) {
        return resourceName.startsWith("/")
                ? resourceName.substring(1)
                : resourceName;
    }
}
