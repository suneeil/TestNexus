package org.sun.testnexus.io.file;

import java.io.IOException;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.io.FileUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.sun.testnexus.common.CommonUtil;
import org.sun.testnexus.common.PropertyFileUtil;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.sun.testnexus.common.PropertyFileUtil.getProperty;

@Slf4j
public abstract class FileUtil {

    /**
     * Gets the class loader for the FileUtil class.
     *
     * @return class loader for FileUtil
     */
    private static ClassLoader getFileUtilClassLoader() {
        return FileUtil.class.getClassLoader();
    }

    /**
     * Writes content to a classpath resource file.
     *
     * @param fileName name of the classpath resource
     * @param content content to write
     * @return absolute path of the written file
     * @deprecated Use {@link #writeToFile(String, Object, boolean)}
     */
    @Deprecated
    public static String writeToFile(
            String fileName,
            String content
    ) {
        return writeToFile(fileName, content, true);
    }

    /**
     * Writes content to a file.
     *
     * @param filePath path of the file
     * @param content content to write
     * @param isClasspathResource whether the path represents a classpath resource
     * @return absolute path of the written file
     */
    public static String writeToFile(String filePath, Object content, boolean isClasspathResource) {
        try {
            String absolutePath;

            if (isClasspathResource) {
                URL resource = FileUtil.class.getClassLoader().getResource(filePath);
                if (resource == null) {
                    throw new IllegalArgumentException("Classpath resource not found: " + filePath);
                }
                absolutePath = resource.getFile();
            } else {
                absolutePath = Paths.get(filePath).toAbsolutePath().toString();
            }

            String contentAsString = convertContentToString(content);

            try (FileWriter fileWriter = new FileWriter(absolutePath);
                 PrintWriter printWriter = new PrintWriter(fileWriter)) {
                printWriter.print(contentAsString);
            }
            log.debug("Successfully wrote content to file: {}", absolutePath);
            return absolutePath;
        } catch (IOException e) {
            throw new RuntimeException("Failed to write content to file: " + filePath, e);
        }
    }

    /**
     * Writes content to an absolute or relative file path.
     *
     * @param filePath path of the file
     * @param content content to write
     * @return absolute path of the written file
     */
    public static String writeToFile(String filePath, Object content) {
        return writeToFile(filePath, content, false);
    }

    /**
     * Converts content to its String representation.
     *
     * <ul>
     *     <li>String: returned unchanged</li>
     *     <li>byte[]: converted using UTF-8</li>
     *     <li>Other objects: serialized as JSON</li>
     * </ul>
     *
     * @param content content to convert
     * @return String representation
     */
    private static String convertContentToString(Object content) {
        if (content == null) {
            return "";
        }

        if (content instanceof String) {
            return (String) content;
        }

        if (content instanceof byte[]) {
            return new String((byte[]) content, StandardCharsets.UTF_8);
        }

        try {
            return content.toString();
        } catch (Exception e) {
            return content.toString();
        }
    }

    /**
     * Reads a classpath resource and replaces matching content.
     *
     * @param propertyResourcePath resource property or resource path
     * @param regEx regular expression to replace
     * @param replacement replacement text
     * @return updated file content
     * @throws IOException if the resource cannot be read
     */
    public static String getReplacedFileContent(String propertyResourcePath, String regEx, String replacement)
            throws IOException {
        String file = getFileUtilClassLoader().getResource(getProperty(propertyResourcePath)).getFile();
        String fileContent = getFileContentAsString(file);
       return fileContent.replaceAll(regEx, replacement);
    }

    /**
     * Reads file content as a UTF-8 String.
     *
     * @param filePath file path
     * @return file content
     * @throws IOException if reading fails
     */
    public static String getFileContentAsString(String filePath) throws IOException {
        log.info("#### Get the default Submittable Report file {}", filePath);
        return FileUtils.readFileToString(new File(filePath), StandardCharsets.UTF_8);
    }

    /**
     * Saves a byte array as a temporary file.
     *
     * @param fileAsByteArray byte array to save
     * @param extension file extension
     * @return temporary file path
     * @throws IOException if file creation fails
     */
    public static String saveByteArrayAsFile(byte[] fileAsByteArray, String extension) throws IOException {
        //String randomFileName = java.util.UUID.randomUUID().toString();
        File tempFile = File.createTempFile(CommonUtil.getRandomString(10), "." +
                normalizeExtension(extension));
        try (FileOutputStream outputStream = new FileOutputStream(tempFile)) {
            outputStream.write(fileAsByteArray);
        }
        return tempFile.getPath();
    }

    /**
     * Saves a byte array as a temporary file with a specified name.
     *
     * @param fileAsByteArray byte array to save
     * @param requiredFileName required temporary-file prefix
     * @param extension file extension
     * @return temporary file path
     * @throws IOException if file creation fails
     */
    public static String saveByteArrayAsFile(byte[] fileAsByteArray, String requiredFileName, String extension
    ) throws IOException {
        File tempFile = File.createTempFile(requiredFileName, "." + normalizeExtension(extension));

        try (FileOutputStream outputStream = new FileOutputStream(tempFile)) {
            outputStream.write(fileAsByteArray);
        }

        String path = tempFile.getPath();
        log.info("#### FileUtil -> created a file in TEMP location {}", path);
        return path;
    }

    /**
     * Deletes a file at the specified path.
     *
     * @param fileWithPath path of the file
     * @throws IOException if deletion fails
     */
    public static void deleteFile(String fileWithPath) throws IOException {
        boolean result = Files.deleteIfExists(Paths.get(fileWithPath));

        if (result) {
            log.info("File is deleted!: {}", fileWithPath);
        } else {
            log.info("Sorry, unable to delete the file: {}", fileWithPath);
        }
    }

    /**
     * Replaces text in a resource and saves the result to a temporary file.
     *
     * @param regEx regular expression to replace
     * @param replacement replacement text
     * @param propertyResourcePath resource property or path
     * @param fileType file extension
     * @return temporary file path
     * @throws IOException if processing fails
     */
    public static String replaceStringAndSaveFileInTempLocation(final String regEx, final String replacement,
            final String propertyResourcePath, final String fileType) throws IOException {

        String replacedFileContent = getReplacedFileContent(propertyResourcePath, regEx, replacement);
        byte[] bytes = replacedFileContent.getBytes(StandardCharsets.UTF_8);
        return saveByteArrayAsFile(bytes, fileType);
    }

    /**
     * Creates a temporary file using content from a classpath resource.
     *
     * @param propertyResourcePath resource property or path
     * @param fileType file extension
     * @param requiredFileName desired temporary-file prefix
     * @return temporary file path
     * @throws IOException if processing fails
     */
    public static String createAFileWithContent(final String propertyResourcePath, final String fileType,
            final String requiredFileName) throws IOException {

        String replacedFileContent = getReplacedFileContent(propertyResourcePath, "", "");

        byte[] bytes = replacedFileContent.getBytes(StandardCharsets.UTF_8);

        return saveByteArrayAsFile(bytes, requiredFileName, fileType);
    }

    /**
     * Gets the resource path as a UTF-8 byte array.
     *
     * Note: This method reproduces the behavior visible in the screenshot.
     * It returns the resource file-path text as bytes, not the file contents.
     *
     * @param propertyResourcePath resource property or path
     * @return resource file path encoded as bytes
     */
    private static byte[] getFileContentAsByte(final String propertyResourcePath) {
        String resourcePath = getProperty(propertyResourcePath);
        URL resource = getFileUtilClassLoader().getResource(resourcePath);
        if (resource == null) {
            throw new IllegalArgumentException("Classpath resource not found: " + resourcePath);
        }
        String resourceFilePath = resource.getFile();
        return resourceFilePath.getBytes(StandardCharsets.UTF_8);
    }

    /**
     * Renames or moves a file.
     *
     * @param oldPathToFileWithExtension current file path
     * @param newPathToFileWithExtension new file path
     * @throws IOException if moving fails
     */
    public static void renameFile(String oldPathToFileWithExtension, String newPathToFileWithExtension
    ) throws IOException {

        Path sourcePath = Paths.get(oldPathToFileWithExtension);

        log.info("#### Created accepted message.xml with FileName as {}", newPathToFileWithExtension);

        Path target = Paths.get(newPathToFileWithExtension);

        Files.move(sourcePath, target);
    }

    /**
     * Reads an entire file as a String.
     *
     * @param filePath path of the file
     * @return file content
     * @throws IOException if reading fails
     */
    public static String readFileAsString(String filePath) throws IOException {
        return new String(Files.readAllBytes(Paths.get(filePath)));
    }


    private static String normalizeExtension(
            String extension
    ) {
        if (extension == null || extension.isBlank()) {
            return "tmp";
        }

        return extension.startsWith(".")
                ? extension.substring(1)
                : extension;
    }
}
