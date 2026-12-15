package com.pendejos.imprytfix.loader;

import com.pendejos.imprytfix.ImprYtFixMod;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;

public class LocalAudioServer {
    private static HttpServer server;
    private static File rootCacheDir;
    private static int port = -1;

    public static synchronized void ensureStarted(File cacheDir) throws IOException {
        rootCacheDir = cacheDir;
        if (server != null) return;

        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        port = server.getAddress().getPort();
        server.createContext("/", LocalAudioServer::handleRequest);
        server.setExecutor(Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "IMPR-YtFix-HTTP");
            t.setDaemon(true);
            return t;
        }));
        server.start();
        ImprYtFixMod.LOGGER.info("[IMPR-YtFix] Local audio HTTP server started on 127.0.0.1:{}", port);
    }

    public static String registerAndGetUrl(File file) throws IOException {
        ensureStarted(file.getParentFile());
        String encoded = URLEncoder.encode(file.getName(), StandardCharsets.UTF_8).replace("+", "%20");
        return "http://127.0.0.1:" + port + "/" + encoded;
    }

    private static void handleRequest(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        if (!"GET".equalsIgnoreCase(method) && !"HEAD".equalsIgnoreCase(method)) {
            exchange.sendResponseHeaders(405, -1);
            exchange.close();
            return;
        }

        String rawPath = exchange.getRequestURI().getRawPath();
        if (rawPath == null || rawPath.length() <= 1) {
            exchange.sendResponseHeaders(404, -1);
            exchange.close();
            return;
        }

        String fileName = URLDecoder.decode(rawPath.substring(1), StandardCharsets.UTF_8);
        if (fileName.contains("/") || fileName.contains("\\") || fileName.contains("..")) {
            exchange.sendResponseHeaders(403, -1);
            exchange.close();
            return;
        }

        File file = new File(rootCacheDir, fileName);
        if (!file.isFile()) {
            exchange.sendResponseHeaders(404, -1);
            exchange.close();
            return;
        }

        long fileLen = file.length();
        long start = 0;
        long end = fileLen - 1;
        boolean isPartial = false;

        String rangeHeader = exchange.getRequestHeaders().getFirst("Range");
        if (rangeHeader != null && rangeHeader.startsWith("bytes=")) {
            String spec = rangeHeader.substring(6).trim();
            int dash = spec.indexOf('-');
            if (dash >= 0) {
                try {
                    String startStr = spec.substring(0, dash).trim();
                    String endStr = spec.substring(dash + 1).trim();
                    if (!startStr.isEmpty()) {
                        start = Long.parseLong(startStr);
                        end = endStr.isEmpty() ? fileLen - 1 : Math.min(fileLen - 1, Long.parseLong(endStr));
                    } else if (!endStr.isEmpty()) {
                        long suffix = Long.parseLong(endStr);
                        start = Math.max(0, fileLen - suffix);
                    }
                    if (start > end || start >= fileLen) {
                        exchange.getResponseHeaders().set("Content-Range", "bytes */" + fileLen);
                        exchange.sendResponseHeaders(416, -1);
                        exchange.close();
                        return;
                    }
                    isPartial = true;
                } catch (NumberFormatException ignored) {}
            }
        }

        long contentLen = (end - start) + 1;
        Headers resp = exchange.getResponseHeaders();
        resp.set("Content-Type", getMimeType(fileName));
        resp.set("Accept-Ranges", "bytes");
        if (isPartial) {
            resp.set("Content-Range", "bytes " + start + "-" + end + "/" + fileLen);
            exchange.sendResponseHeaders(206, "HEAD".equalsIgnoreCase(method) ? -1 : contentLen);
        } else {
            exchange.sendResponseHeaders(200, "HEAD".equalsIgnoreCase(method) ? -1 : contentLen);
        }

        if (!"HEAD".equalsIgnoreCase(method)) {
            try (RandomAccessFile raf = new RandomAccessFile(file, "r");
                 OutputStream os = exchange.getResponseBody()) {
                raf.seek(start);
                byte[] buf = new byte[16384];
                long remaining = contentLen;
                while (remaining > 0) {
                    int read = raf.read(buf, 0, (int) Math.min(buf.length, remaining));
                    if (read == -1) break;
                    os.write(buf, 0, read);
                    remaining -= read;
                }
                os.flush();
            } catch (IOException ignored) {
                // Client closed stream early (e.g. seek/stop)
            }
        }
        exchange.close();
    }

    private static String getMimeType(String name) {
        String low = name.toLowerCase();
        if (low.endsWith(".m4a") || low.endsWith(".mp4")) return "audio/mp4";
        if (low.endsWith(".webm")) return "audio/webm";
        if (low.endsWith(".ogg") || low.endsWith(".opus")) return "audio/ogg";
        if (low.endsWith(".mp3")) return "audio/mpeg";
        return "application/octet-stream";
    }
}
