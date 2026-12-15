package com.pendejos.imprytfix.loader;

import com.pendejos.imprytfix.ImprYtFixMod;
import dev.felnull.imp.client.music.loader.LavaMusicLoader;
import dev.felnull.imp.client.music.media.IMPMusicMedias;
import dev.felnull.imp.music.resource.MusicSource;
import net.minecraft.client.Minecraft;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

public class YtDlpMusicLoader extends LavaMusicLoader {
    private static final String YTDLP_URL = "https://github.com/yt-dlp/yt-dlp/releases/latest/download/yt-dlp.exe";
    private static final List<String> AUDIO_EXTS = List.of(".m4a", ".webm", ".opus", ".ogg", ".mp3");
    private static final ConcurrentHashMap<String, Object> LOCKS = new ConcurrentHashMap<>();
    private static final Object BINARY_LOCK = new Object();

    @Override
    public int priority() {
        return 10;
    }

    @Override
    protected boolean isSupportMedia(MusicSource source) {
        return IMPMusicMedias.YOUTUBE.getName().equals(source.getLoaderType()) && !source.isLive();
    }

    @Override
    protected String wrappedIdentifier(MusicSource source) throws Exception {
        String rawId = source.getIdentifier();
        if (rawId == null || rawId.isBlank()) {
            throw new RuntimeException("Empty YouTube identifier");
        }

        String watchUrl = (rawId.startsWith("http://") || rawId.startsWith("https://"))
                ? rawId
                : "https://www.youtube.com/watch?v=" + rawId;
        String safeId = rawId.replaceAll("[^a-zA-Z0-9_-]", "_");

        File gameDir = Minecraft.getInstance().gameDirectory;
        File baseDir = new File(gameDir, "impr_ytdlp");
        File cacheDir = new File(baseDir, "cache");
        if (!cacheDir.exists()) cacheDir.mkdirs();

        Object lock = LOCKS.computeIfAbsent(safeId, k -> new Object());
        synchronized (lock) {
            File cached = findCachedFile(cacheDir, safeId);
            if (cached != null) {
                return LocalAudioServer.registerAndGetUrl(cached);
            }

            File ytDlpExe = ensureYtDlp(baseDir);
            String outTemplate = new File(cacheDir, safeId + ".%(ext)s").getAbsolutePath();

            ProcessBuilder pb = new ProcessBuilder(
                    ytDlpExe.getAbsolutePath(),
                    "-4",
                    "--no-playlist",
                    "--no-part",
                    "-f", "bestaudio[ext=m4a]/bestaudio[ext=webm]/bestaudio",
                    "-o", outTemplate,
                    watchUrl
            );
            pb.redirectErrorStream(true);

            Process proc = pb.start();
            ByteArrayOutputStream logBuf = new ByteArrayOutputStream();
            Thread drain = new Thread(() -> {
                try (InputStream is = proc.getInputStream()) {
                    byte[] buf = new byte[4096];
                    int n;
                    while ((n = is.read(buf)) != -1) {
                        if (logBuf.size() < 16384) {
                            logBuf.write(buf, 0, n);
                        }
                    }
                } catch (Exception ignored) {}
            }, "IMPR-YtFix-Drain");
            drain.setDaemon(true);
            drain.start();

            boolean finished = proc.waitFor(45, TimeUnit.SECONDS);
            if (!finished) {
                proc.destroyForcibly();
                throw new RuntimeException("yt-dlp timed out for " + safeId);
            }
            drain.join(1000);

            int exit = proc.exitValue();
            if (exit != 0) {
                String output = logBuf.toString(StandardCharsets.UTF_8);
                ImprYtFixMod.LOGGER.error("[IMPR-YtFix] yt-dlp exited with {}: {}", exit, output);
                throw new RuntimeException("yt-dlp failed (" + exit + ")");
            }

            File downloaded = findCachedFile(cacheDir, safeId);
            if (downloaded == null) {
                throw new RuntimeException("yt-dlp finished but output audio file was not found for " + safeId);
            }

            return LocalAudioServer.registerAndGetUrl(downloaded);
        }
    }

    private static File findCachedFile(File cacheDir, String safeId) {
        for (String ext : AUDIO_EXTS) {
            File candidate = new File(cacheDir, safeId + ext);
            if (candidate.isFile() && candidate.length() > 1024) {
                return candidate;
            }
        }
        File[] matches = cacheDir.listFiles((dir, name) ->
                name.startsWith(safeId + ".") && !name.endsWith(".part") && !name.endsWith(".ytdl"));
        if (matches != null) {
            for (File f : matches) {
                if (f.isFile() && f.length() > 1024) {
                    return f;
                }
            }
        }
        return null;
    }

    private static File ensureYtDlp(File baseDir) throws Exception {
        File localExe = new File(baseDir, "yt-dlp.exe");
        if (localExe.isFile() && localExe.length() > 1_000_000) {
            return localExe;
        }

        // Check WaterMedia temp directory
        String tempDir = System.getProperty("java.io.tmpdir");
        if (tempDir != null) {
            File wmDir = new File(tempDir, "watermedia");
            if (wmDir.isDirectory()) {
                try (Stream<Path> walk = Files.walk(wmDir.toPath(), 4)) {
                    var found = walk.filter(p -> p.getFileName().toString().equalsIgnoreCase("yt-dlp.exe"))
                            .map(Path::toFile)
                            .filter(f -> f.isFile() && f.length() > 1_000_000)
                            .findFirst();
                    if (found.isPresent()) {
                        return found.get();
                    }
                } catch (Exception ignored) {}
            }
        }

        // Check PATH
        String pathEnv = System.getenv("PATH");
        if (pathEnv != null) {
            for (String dir : pathEnv.split(File.pathSeparator)) {
                File f = new File(dir, "yt-dlp.exe");
                if (f.isFile() && f.length() > 1_000_000) return f;
            }
        }

        synchronized (BINARY_LOCK) {
            if (localExe.isFile() && localExe.length() > 1_000_000) {
                return localExe;
            }
            if (!baseDir.exists()) baseDir.mkdirs();

            File tmpExe = new File(baseDir, "yt-dlp.exe.tmp");
            ImprYtFixMod.LOGGER.info("[IMPR-YtFix] Downloading yt-dlp.exe to {}", localExe.getAbsolutePath());

            URL url = new URL(YTDLP_URL);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setInstanceFollowRedirects(true);
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(60000);
            conn.setRequestProperty("User-Agent", "IMPR-YtFix/1.0");

            if (conn.getResponseCode() >= 400) {
                throw new RuntimeException("HTTP " + conn.getResponseCode() + " downloading yt-dlp.exe");
            }

            try (InputStream is = conn.getInputStream();
                 FileOutputStream fos = new FileOutputStream(tmpExe)) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = is.read(buf)) > 0) {
                    fos.write(buf, 0, n);
                }
            }

            if (localExe.exists()) localExe.delete();
            if (!tmpExe.renameTo(localExe)) {
                throw new RuntimeException("Failed to move yt-dlp.exe into place");
            }
            return localExe;
        }
    }
}
