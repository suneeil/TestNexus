package org.sun.testnexus.common;

import groovy.util.logging.Slf4j;

import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static java.lang.String.format;

@lombok.extern.slf4j.Slf4j
@Slf4j
public class CommonUtil {

    public static UUID generateRandonUUID() {
        return UUID.randomUUID();
    }

    public static UUID generateNameBasedUUID(String name) {
        return UUID.nameUUIDFromBytes(name.getBytes());
    }

    public static String getTimeStamp() {
        return getTimeStamp("ddMMyyyyHHmmssSSS");
    }

    public static String getTimeStamp(String pattern) {
        DateTimeFormatter formatter = new DateTimeFormatterBuilder()
                .appendPattern(pattern)
                .toFormatter()
                .withZone(ZoneOffset.UTC);
        return formatter.format(Instant.now());
    }

    public static String getRandomAlphaNum() {
        int leftLimit = 'a';
        int rightLimit = 'z';
        int targetStringLength = 10;
        Random random = new Random();
        StringBuilder builder = new StringBuilder(targetStringLength);
        for(int i = 0; i < targetStringLength; i++) {
            int randomLimitedInt = leftLimit + (int) (random.nextFloat() * (rightLimit - leftLimit + 1));
            builder.append((char) randomLimitedInt);
        }
        return builder.toString().concat(getTimeStamp());
    }

    public static int getRandomInt(int bound) {
        return new Random().nextInt(bound);
    }

    public static String getRandomString(int length) {
        String characters =
                "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
        Random random = new Random();
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(characters.charAt(random.nextInt(characters.length())));
        }
        return sb.toString();
    }

   public static String convertDateTo(String dateAsString, String oldFormat, String newFormat) {
       DateTimeFormatter oldPattern = DateTimeFormatter.ofPattern(oldFormat);
       DateTimeFormatter newPattern = DateTimeFormatter.ofPattern(newFormat);
       LocalDateTime dateTime = LocalDateTime.parse(dateAsString, oldPattern);
       return dateTime.format(newPattern);
   }

   public static List<String> listAllFilePaths(String resourcePath) throws IOException {
        URL resource = CommonUtil.class.getClassLoader().getResource(resourcePath);
       assert resource != null;
       try(Stream<Path> walk = Files.walk(Paths.get(new File(resource.getPath()).getAbsolutePath()))){
            return walk.filter(Files::isRegularFile).map(Path::toString).toList();
        } catch(IOException e) {
           log.error(format("Exception in listing all file paths %s", e.getMessage(), e));
           throw e;
       }
   }

    public static String getResourceFilePath(String propertyNameRelativePath) throws URISyntaxException {
        String filePath = PropertyFileUtil.getProperty(propertyNameRelativePath);
        URL classLoader = CommonUtil.class.getClassLoader().getResource(filePath);

        assert classLoader != null;
        return new File(classLoader.toURI()).getPath();
    }

   public static long getFileInBytes(String filePath) throws IOException {
        return Files.size(Paths.get(filePath));
   }
    public static Path getFileNameFromPath(String fileWithPath) {
        return Paths.get(fileWithPath).getFileName();
    }

    public static String getFileFromResourcePath(String filePropName) throws URISyntaxException {
        String filePath = getResourceFilePath(filePropName);
        return getFileNameFromPath(filePath).toString();
    }


}
