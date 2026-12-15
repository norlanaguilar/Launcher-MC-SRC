package com.pendejos.recuerdos.upload;

import com.google.gson.JsonObject;
import com.pendejos.recuerdos.RecuerdosMod;
import com.pendejos.recuerdos.config.RecuerdosConfig;
import net.minecraft.client.Minecraft;

import java.io.File;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.function.Consumer;

public class SupabaseUploader {
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .build();

    public static File saveLocally(File gameDir, File sourceFile) throws Exception {
        File recuerdosDir = new File(gameDir, "recuerdos");
        if (!recuerdosDir.exists()) recuerdosDir.mkdirs();
        File dest = new File(recuerdosDir, sourceFile.getName());
        Files.copy(sourceFile.toPath(), dest.toPath(), StandardCopyOption.REPLACE_EXISTING);
        return dest;
    }

    public static void uploadPostAsync(Minecraft mc, File mediaFile, boolean isVideo, String caption,
                                       Runnable onSuccess, Consumer<String> onError) {
        Thread t = new Thread(() -> {
            try {
                if (mc.isLocalServer() || mc.getCurrentServer() == null) {
                    throw new RuntimeException("Solo se pueden subir recuerdos desde el servidor multijugador.");
                }
                saveLocally(mc.gameDirectory, mediaFile);

                String baseUrl = RecuerdosConfig.SUPABASE_URL.get().replaceAll("/+$", "");
                String apiKey = RecuerdosConfig.SUPABASE_KEY.get();

                String author = mc.getUser().getName();
                String uuid = mc.getUser().getUuid();
                long now = System.currentTimeMillis();
                String safeAuthor = author.replaceAll("[^a-zA-Z0-9_-]", "_");
                String postId = now + "_" + safeAuthor;
                String ext = isVideo ? "mp4" : "png";
                String contentType = isVideo ? "video/mp4" : "image/png";
                String objectName = postId + "." + ext;

                // 1. Subir archivo a Supabase Storage (bucket: recuerdos)
                byte[] mediaBytes = Files.readAllBytes(mediaFile.toPath());
                String storageUrl = baseUrl + "/storage/v1/object/recuerdos/" + objectName;

                HttpRequest uploadReq = HttpRequest.newBuilder()
                        .uri(URI.create(storageUrl))
                        .timeout(Duration.ofSeconds(120))
                        .header("apikey", apiKey)
                        .header("Authorization", "Bearer " + apiKey)
                        .header("Content-Type", contentType)
                        .header("x-upsert", "true")
                        .POST(HttpRequest.BodyPublishers.ofByteArray(mediaBytes))
                        .build();

                HttpResponse<String> uploadResp = HTTP.send(uploadReq, HttpResponse.BodyHandlers.ofString());
                if (uploadResp.statusCode() < 200 || uploadResp.statusCode() >= 300) {
                    throw new RuntimeException("Supabase Storage HTTP " + uploadResp.statusCode() + ": " + uploadResp.body());
                }

                String publicMediaUrl = baseUrl + "/storage/v1/object/public/recuerdos/" + objectName;

                // 2. Insertar fila en public.recuerdos_posts
                JsonObject postJson = new JsonObject();
                postJson.addProperty("id", postId);
                postJson.addProperty("author", author);
                postJson.addProperty("uuid", uuid);
                postJson.addProperty("type", isVideo ? "video" : "photo");
                postJson.addProperty("media_url", publicMediaUrl);
                postJson.addProperty("caption", caption != null ? caption.trim() : "");

                String restUrl = baseUrl + "/rest/v1/recuerdos_posts";
                HttpRequest dbReq = HttpRequest.newBuilder()
                        .uri(URI.create(restUrl))
                        .timeout(Duration.ofSeconds(20))
                        .header("apikey", apiKey)
                        .header("Authorization", "Bearer " + apiKey)
                        .header("Content-Type", "application/json")
                        .header("Prefer", "return=minimal")
                        .POST(HttpRequest.BodyPublishers.ofString(postJson.toString(), StandardCharsets.UTF_8))
                        .build();

                HttpResponse<String> dbResp = HTTP.send(dbReq, HttpResponse.BodyHandlers.ofString());
                if (dbResp.statusCode() < 200 || dbResp.statusCode() >= 300) {
                    throw new RuntimeException("Supabase DB HTTP " + dbResp.statusCode() + ": " + dbResp.body());
                }

                mc.execute(onSuccess);
            } catch (Exception e) {
                RecuerdosMod.LOGGER.error("Error subiendo recuerdo a Supabase", e);
                mc.execute(() -> onError.accept(e.getMessage() != null ? e.getMessage() : "Error desconocido"));
            }
        }, "Recuerdos-SupabaseUpload");
        t.setDaemon(true);
        t.start();
    }
}
