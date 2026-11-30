package org.sun.testnexus.common;

import lombok.extern.slf4j.Slf4j;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.text.SimpleDateFormat;
import java.util.Date;

@Slf4j
public class ResponseTimeLogger {
    private static final String REST_LOG_FILE = "RestResponseTimeLogs.txt";
    private static final String GRPC_LOG_FILE = "GrpcResponseTimeLogs.txt";

    private static final Object REST_LOCK = new Object();
    private static final Object GRPC_LOCK = new Object();

    private static PrintWriter restWriter;
    private static PrintWriter grpcWriter;

    private static final SimpleDateFormat DATE_FORMAT = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss:SSS");

    static {

    }

    private static void initializeWriters() {
        try {
            String baseDir = System.getProperty("user.dir") + File.separator;
            restWriter = new PrintWriter(new FileWriter(baseDir + REST_LOG_FILE, false));
            grpcWriter = new PrintWriter(new FileWriter(baseDir + GRPC_LOG_FILE, false));
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }


    public static void logRest(String method, String url, long responseTimeMs) {
        if(restWriter == null) return;
        String timeStamp = DATE_FORMAT.format(new Date());
        String threadId = "Thread-" + Thread.currentThread().getId();
        String logLine =
                String.format("[%s] [%s] %s:%s,%d,milliseconds", timeStamp, threadId, method, url, responseTimeMs);
        synchronized (REST_LOCK) {
            restWriter.println(logLine);
            restWriter.flush();
        }
    }

    public static void logGrpc(String fullMethod, long responseTimeMs) {
        if(grpcWriter == null) return;

        String timeStamp = DATE_FORMAT.format(new Date());
        String threadId = "Thread-" + Thread.currentThread().getId();
        String logLine =
                String.format("[%s] [%s] GRPC:%s,%d,milliseconds", timeStamp, threadId, fullMethod, responseTimeMs);
        synchronized (GRPC_LOCK) {
            grpcWriter.println(logLine);
            grpcWriter.flush();
        }
    }

    private static void registerShutdownHook() {
        Runtime.getRuntime().addShutdownHook( new Thread(() -> {
            if(restWriter != null) {
                restWriter.flush();;
                restWriter.close();;
            }
            if(grpcWriter != null) {
                grpcWriter.flush();
                grpcWriter.close();
            }
        }));
    }

    public static void setRestLogFile(String filePath) {
        synchronized (REST_LOCK) {
            if(restWriter != null) {
                restWriter.close();;
            }
            try {
                restWriter = new PrintWriter(new FileWriter(filePath, false));
            } catch (IOException e) {
                log.error("Failed to set REST log file: " + e.getMessage());
            }
        }
    }

    public static void setGrpcLogFile(String filePath) {
        synchronized (GRPC_LOCK) {
            if(grpcWriter != null) {
                grpcWriter.close();;
            }
            try {
                grpcWriter = new PrintWriter(new FileWriter(filePath, false));
            } catch (IOException e) {
                log.error("Failed to set gRpc log file: " + e.getMessage());
            }
        }
    }
}
