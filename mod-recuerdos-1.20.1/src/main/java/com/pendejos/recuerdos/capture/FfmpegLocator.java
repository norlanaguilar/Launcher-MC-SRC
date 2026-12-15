package com.pendejos.recuerdos.capture;

import com.pendejos.recuerdos.RecuerdosMod;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class FfmpegLocator {
    private static final String FFMPEG_ZIP_URL = "https://www.gyan.dev/ffmpeg/builds/ffmpeg-release-essentials.zip";
    private static final AtomicBoolean downloading = new AtomicBoolean(false);

    public static File findFfmpeg(File gameDir) {
        File localBin = new File(gameDir, "recuerdos_bin/ffmpeg.exe");
        if (localBin.isFile() && localBin.length() > 1_000_000) {
            return localBin;
        }

        // Check WinGet links
        String localAppData = System.getenv("LOCALAPPDATA");
        if (localAppData != null) {
            File wingetFfmpeg = new File(localAppData, "Microsoft/WinGet/Links/ffmpeg.exe");
            if (wingetFfmpeg.isFile()) return wingetFfmpeg;
        }

        // Check PATH
        String pathEnv = System.getenv("PATH");
        if (pathEnv != null) {
            for (String dir : pathEnv.split(File.pathSeparator)) {
                File f = new File(dir, "ffmpeg.exe");
                if (f.isFile()) return f;
                File fUnix = new File(dir, "ffmpeg");
                if (fUnix.isFile() && fUnix.canExecute()) return fUnix;
            }
        }

        return null;
    }

    public static boolean isDownloading() {
        return downloading.get();
    }

    public static void ensureFfmpegAsync(File gameDir, Consumer<File> onSuccess, Consumer<String> onError) {
        File existing = findFfmpeg(gameDir);
        if (existing != null) {
            onSuccess.accept(existing);
            return;
        }

        if (!downloading.compareAndSet(false, true)) {
            onError.accept("Ya se está descargando FFmpeg, espera unos segundos...");
            return;
        }

        Thread t = new Thread(() -> {
            try {
                File binDir = new File(gameDir, "recuerdos_bin");
                if (!binDir.exists()) binDir.mkdirs();
                File targetExe = new File(binDir, "ffmpeg.exe");
                File tempExe = new File(binDir, "ffmpeg.exe.tmp");

                URL url = new URL(FFMPEG_ZIP_URL);
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setInstanceFollowRedirects(true);
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(60000);
                conn.setRequestProperty("User-Agent", "RecuerdosMod/1.0");

                if (conn.getResponseCode() >= 400) {
                    throw new RuntimeException("HTTP " + conn.getResponseCode() + " al descargar FFmpeg");
                }

                boolean extracted = false;
                try (InputStream is = conn.getInputStream();
                     ZipInputStream zis = new ZipInputStream(is)) {
                    ZipEntry entry;
                    byte[] buf = new byte[65536];
                    while ((entry = zis.getNextEntry()) != null) {
                        if (!entry.isDirectory() && entry.getName().endsWith("/bin/ffmpeg.exe")) {
                            try (FileOutputStream fos = new FileOutputStream(tempExe)) {
                                int len;
                                while ((len = zis.read(buf)) > 0) {
                                    fos.write(buf, 0, len);
                                }
                            }
                            extracted = true;
                            break;
                        }
                    }
                }

                if (!extracted || !tempExe.isFile()) {
                    throw new RuntimeException("No se encontró ffmpeg.exe dentro del paquete descargado");
                }
                if (targetExe.exists()) targetExe.delete();
                if (!tempExe.renameTo(targetExe)) {
                    throw new RuntimeException("No se pudo mover ffmpeg.exe a " + targetExe.getAbsolutePath());
                }

                downloading.set(false);
                onSuccess.accept(targetExe);
            } catch (Exception e) {
                downloading.set(false);
                RecuerdosMod.LOGGER.error("Error descargando FFmpeg", e);
                onError.accept("No se pudo descargar FFmpeg: " + e.getMessage());
            }
        }, "Recuerdos-FFmpeg-Downloader");
        t.setDaemon(true);
        t.start();
    }
}
