package org.sun.testnexus.common;


import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class PropertyFileUtil {
    private static Properties prop;

    static {
        try {
            prop = new Properties();
            String propertyFilePath = System.getProperty("propertyFile");
            loadProp("common.properties", false);
            if(propertyFilePath != null) {
                loadProp(propertyFilePath, true);
            }
            //loadProp("proj/dev.properties");
            //loadProp("proj/stage.properties");
            prop.putAll(System.getProperties());
        }
        catch (IOException e) {
            //log.error("IOException in loading properties");
            throw new RuntimeException("error in loading properties");
        }
    }

    private static void loadProp(String fileName, boolean required) throws IOException {
        try (InputStream resource = PropertyFileUtil.class.getClassLoader().getResourceAsStream(fileName)) {
            if (resource != null) {
                prop.load(resource);
            } else if (required) {
                throw new FileNotFoundException("File not found: " + fileName);
            }
        }
    }

    public static String getProperty(String key, String defaultValue) {
        return prop.getProperty(key, defaultValue);
    }

    public static String getProperty(String key) {
        return prop.getProperty(key);
    }

    public static void setProperty(String key, String value) {
        prop.setProperty(key, value);
    }
}
