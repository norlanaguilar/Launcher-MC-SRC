package com.pendejos.recuerdos.capture;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.pendejos.recuerdos.RecuerdosMod;
import com.pendejos.recuerdos.config.RecuerdosConfig;
import com.pendejos.recuerdos.ui.PostPreviewScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.network.chat.Component;
import org.lwjgl.opengl.GL11;
import org.lwjgl.system.MemoryUtil;

import java.io.File;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public class VideoRecorder {
    private static final AtomicBoolean recording = new AtomicBoolean(false);
    private static final AtomicBoolean encoding = new AtomicBoolean(false);
    private static int pendingStartDelay = -1;

    private static File ffmpegExe;
    private static File workDir;
    private static File videoOnlyFile;
    private static File finalMp4File;
    private static File thumbFile;

    private static int recWidth;
    private static int recHeight;
    private static int targetFps;
    private static int maxDurationSeconds;
    private static long startNanos;
    private static long nextFrameNanos;
    private static long frameIntervalNanos;

    private static ByteBuffer readBuffer;
    private static byte[] lastFrameBytes;
    private static BlockingQueue<byte[]> frameQueue;
    private static Process ffmpegVideoProc;
    private static Thread writerThread;
    private static AudioCaptureManager audioManager;

    public static boolean isRecording() {
        return recording.get();
    }

    public static boolean isEncoding() {
        return encoding.get();
    }

    public static float getElapsedSeconds() {
        if (!recording.get()) return 0f;
        return (System.nanoTime() - startNanos) / 1_000_000_000f;
    }

    public static int getMaxDurationSeconds() {
        return maxDurationSeconds;
    }

    public static void requestStart(Minecraft mc) {
        if (recording.get() || encoding.get()) return;

        File found = FfmpegLocator.findFfmpeg(mc.gameDirectory);
        if (found == null) {
            if (mc.player != null) {
                mc.player.displayClientMessage(Component.literal("§e[Recuerdos] Descargando FFmpeg por primera vez para grabar video con audio..."), false);
            }
            FfmpegLocator.ensureFfmpegAsync(mc.gameDirectory,
                    file -> mc.execute(() -> {
                        if (mc.player != null) {
                            mc.player.displayClientMessage(Component.literal("§a[Recuerdos] ¡FFmpeg listo! Presiona la tecla de Recuerdos para grabar."), false);
                        }
                    }),
                    err -> mc.execute(() -> {
                        if (mc.player != null) {
                            mc.player.displayClientMessage(Component.literal("§c[Recuerdos] " + err), false);
                        }
                    })
            );
            return;
        }

        ffmpegExe = found;
        pendingStartDelay = 2;
    }

    public static void onRenderTick(Minecraft mc) {
        if (pendingStartDelay >= 0) {
            if (pendingStartDelay > 0) {
                pendingStartDelay--;
                return;
            }
            pendingStartDelay = -1;
            beginRecording(mc);
            return;
        }

        if (!recording.get()) return;

        long now = System.nanoTime();
        double elapsedSec = (now - startNanos) / 1_000_000_000.0;
        if (elapsedSec >= maxDurationSeconds) {
            stopRecording(true);
            return;
        }

        if (now < nextFrameNanos) return;

        RenderTarget rt = mc.getMainRenderTarget();
        if (rt.width != recWidth || rt.height != recHeight) {
            // If window was resized mid-recording, reuse last frame to keep stream valid
            while (now >= nextFrameNanos && recording.get()) {
                if (lastFrameBytes != null) {
                    frameQueue.offer(lastFrameBytes);
                }
                nextFrameNanos += frameIntervalNanos;
            }
            return;
        }

        try {
            rt.bindRead();
            readBuffer.clear();
            GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 1);
            GL11.glReadPixels(0, 0, recWidth, recHeight, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, readBuffer);
            byte[] frame = new byte[recWidth * recHeight * 4];
            readBuffer.get(frame);
            lastFrameBytes = frame;

            // Push frame (and duplicate if a lag spike skipped a slot so A/V stays synced)
            while (now >= nextFrameNanos && recording.get()) {
                frameQueue.offer(frame);
                nextFrameNanos += frameIntervalNanos;
            }
        } catch (Exception e) {
            RecuerdosMod.LOGGER.error("Error capturando frame de video", e);
        }
    }

    private static void beginRecording(Minecraft mc) {
        try {
            RenderTarget rt = mc.getMainRenderTarget();
            recWidth = rt.width;
            recHeight = rt.height;
            targetFps = RecuerdosConfig.VIDEO_FPS.get();
            maxDurationSeconds = RecuerdosConfig.VIDEO_DURATION_SECONDS.get();
            frameIntervalNanos = 1_000_000_000L / targetFps;

            File pendingDir = new File(mc.gameDirectory, "recuerdos/pending");
            if (!pendingDir.exists()) pendingDir.mkdirs();

            String stamp = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss").format(new Date());
            workDir = new File(pendingDir, "tmp_" + stamp);
            if (!workDir.exists()) workDir.mkdirs();

            videoOnlyFile = new File(workDir, "video_only.mp4");
            finalMp4File = new File(pendingDir, "video_" + stamp + ".mp4");
            thumbFile = new File(pendingDir, "video_" + stamp + "_thumb.png");

            // Capture thumbnail of first frame
            try {
                NativeImage thumbImg = Screenshot.takeScreenshot(rt);
                Thread thumbThread = new Thread(() -> {
                    try {
                        thumbImg.writeToFile(thumbFile);
                    } catch (Exception ignored) {
                    } finally {
                        thumbImg.close();
                    }
                }, "Recuerdos-ThumbSave");
                thumbThread.setDaemon(true);
                thumbThread.start();
            } catch (Exception ignored) {}

            readBuffer = MemoryUtil.memAlloc(recWidth * recHeight * 4);
            frameQueue = new ArrayBlockingQueue<>(32);
            lastFrameBytes = null;

            List<String> cmd = new ArrayList<>();
            cmd.add(ffmpegExe.getAbsolutePath());
            cmd.add("-y");
            cmd.add("-f");
            cmd.add("rawvideo");
            cmd.add("-pixel_format");
            cmd.add("rgba");
            cmd.add("-video_size");
            cmd.add(recWidth + "x" + recHeight);
            cmd.add("-framerate");
            cmd.add(String.valueOf(targetFps));
            cmd.add("-i");
            cmd.add("pipe:0");
            cmd.add("-vf");
            cmd.add("vflip,scale=trunc(iw/2)*2:trunc(ih/2)*2,format=yuv420p");
            cmd.add("-c:v");
            cmd.add("libx264");
            cmd.add("-preset");
            cmd.add("ultrafast");
            cmd.add("-crf");
            cmd.add("23");
            cmd.add(videoOnlyFile.getAbsolutePath());

            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.redirectErrorStream(true);
            ffmpegVideoProc = pb.start();

            // Drain ffmpeg stdout/stderr so it never blocks
            Thread drainThread = new Thread(() -> {
                try (var is = ffmpegVideoProc.getInputStream()) {
                    byte[] buf = new byte[4096];
                    while (is.read(buf) != -1) {}
                } catch (Exception ignored) {}
            }, "Recuerdos-FFmpegDrain");
            drainThread.setDaemon(true);
            drainThread.start();

            writerThread = new Thread(() -> {
                try (OutputStream os = ffmpegVideoProc.getOutputStream()) {
                    while (recording.get() || !frameQueue.isEmpty()) {
                        byte[] frame = frameQueue.poll(50, TimeUnit.MILLISECONDS);
                        if (frame != null) {
                            os.write(frame);
                        }
                    }
                    os.flush();
                } catch (Exception e) {
                    RecuerdosMod.LOGGER.error("Error escribiendo frames a FFmpeg", e);
                }
            }, "Recuerdos-VideoWriter");
            writerThread.setDaemon(true);

            audioManager = new AudioCaptureManager(mc.gameDirectory, workDir);
            audioManager.start();

            startNanos = System.nanoTime();
            nextFrameNanos = startNanos;
            recording.set(true);
            writerThread.start();
        } catch (Exception e) {
            RecuerdosMod.LOGGER.error("No se pudo iniciar grabación de video", e);
            recording.set(false);
            if (mc.player != null) {
                mc.player.displayClientMessage(Component.literal("§c[Recuerdos] Error iniciando grabación: " + e.getMessage()), false);
            }
        }
    }

    public static void stopRecording(boolean autoStopped) {
        if (!recording.compareAndSet(true, false)) return;
        encoding.set(true);

        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.displayClientMessage(Component.literal("§e[Recuerdos] Procesando video y audio..."), false);
        }

        Thread finalizeThread = new Thread(() -> {
            try {
                if (audioManager != null) {
                    audioManager.stop();
                }
                if (writerThread != null) {
                    writerThread.join(4000);
                }
                if (ffmpegVideoProc != null) {
                    ffmpegVideoProc.waitFor(10, TimeUnit.SECONDS);
                }
                if (readBuffer != null) {
                    MemoryUtil.memFree(readBuffer);
                    readBuffer = null;
                }

                muxAudioAndVideo(mc);
            } catch (Exception e) {
                RecuerdosMod.LOGGER.error("Error finalizando video", e);
                encoding.set(false);
                mc.execute(() -> {
                    if (mc.player != null) {
                        mc.player.displayClientMessage(Component.literal("§c[Recuerdos] Error procesando el video: " + e.getMessage()), false);
                    }
                });
            }
        }, "Recuerdos-VideoFinalize");
        finalizeThread.setDaemon(true);
        finalizeThread.start();
    }

    private static void muxAudioAndVideo(Minecraft mc) throws Exception {
        File micWav = audioManager != null ? audioManager.getMicWavFile() : null;
        File loopWav = audioManager != null ? audioManager.getLoopbackWavFile() : null;

        if (!videoOnlyFile.isFile() || videoOnlyFile.length() == 0) {
            throw new RuntimeException("No se generó el archivo de video temporal");
        }

        if (micWav == null && loopWav == null) {
            if (!videoOnlyFile.renameTo(finalMp4File)) {
                java.nio.file.Files.copy(videoOnlyFile.toPath(), finalMp4File.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        } else {
            List<String> cmd = new ArrayList<>();
            cmd.add(ffmpegExe.getAbsolutePath());
            cmd.add("-y");
            cmd.add("-i");
            cmd.add(videoOnlyFile.getAbsolutePath());

            if (loopWav != null && micWav != null) {
                cmd.add("-i");
                cmd.add(loopWav.getAbsolutePath());
                cmd.add("-i");
                cmd.add(micWav.getAbsolutePath());
                cmd.add("-filter_complex");
                cmd.add("[1:a]volume=1.0[a1];[2:a]volume=1.35[a2];[a1][a2]amix=inputs=2:duration=longest:dropout_transition=0[aout]");
                cmd.add("-map");
                cmd.add("0:v");
                cmd.add("-map");
                cmd.add("[aout]");
            } else {
                File singleAudio = loopWav != null ? loopWav : micWav;
                cmd.add("-i");
                cmd.add(singleAudio.getAbsolutePath());
                cmd.add("-map");
                cmd.add("0:v");
                cmd.add("-map");
                cmd.add("1:a");
            }

            cmd.add("-c:v");
            cmd.add("copy");
            cmd.add("-c:a");
            cmd.add("aac");
            cmd.add("-b:a");
            cmd.add("128k");
            cmd.add("-shortest");
            cmd.add("-movflags");
            cmd.add("+faststart");
            cmd.add(finalMp4File.getAbsolutePath());

            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.redirectErrorStream(true);
            Process p = pb.start();
            try (var is = p.getInputStream()) {
                byte[] buf = new byte[4096];
                while (is.read(buf) != -1) {}
            }
            int code = p.waitFor();
            if (code != 0 || !finalMp4File.isFile()) {
                throw new RuntimeException("FFmpeg falló al combinar audio y video (código " + code + ")");
            }
        }

        // Clean up temp workDir
        deleteRecursive(workDir);
        encoding.set(false);

        mc.execute(() -> mc.setScreen(new PostPreviewScreen(finalMp4File, PostPreviewScreen.MediaType.VIDEO, thumbFile)));
    }

    private static void deleteRecursive(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] children = f.listFiles();
            if (children != null) {
                for (File c : children) deleteRecursive(c);
            }
        }
        f.delete();
    }
}
