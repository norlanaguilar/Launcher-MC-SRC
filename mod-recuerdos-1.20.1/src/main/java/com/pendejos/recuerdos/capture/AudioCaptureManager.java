package com.pendejos.recuerdos.capture;

import com.pendejos.recuerdos.RecuerdosMod;
import com.pendejos.recuerdos.config.RecuerdosConfig;

import javax.sound.sampled.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

public class AudioCaptureManager {
    private final File gameDir;
    private final File micWavFile;
    private final File loopbackWavFile;

    private final AtomicBoolean recording = new AtomicBoolean(false);
    private Thread micThread;
    private TargetDataLine micLine;
    private Process loopbackProcess;

    private boolean micActive = false;
    private boolean loopbackActive = false;

    public AudioCaptureManager(File gameDir, File workDir) {
        this.gameDir = gameDir;
        this.micWavFile = new File(workDir, "mic.wav");
        this.loopbackWavFile = new File(workDir, "loopback.wav");
    }

    public static List<String> listAvailableMicrophones() {
        List<String> mics = new ArrayList<>();
        AudioFormat fmt = new AudioFormat(48000, 16, 1, true, false);
        DataLine.Info info = new DataLine.Info(TargetDataLine.class, fmt);
        for (Mixer.Info mixerInfo : AudioSystem.getMixerInfo()) {
            try {
                Mixer mixer = AudioSystem.getMixer(mixerInfo);
                if (mixer.isLineSupported(info)) {
                    mics.add(mixerInfo.getName());
                }
            } catch (Exception ignored) {}
        }
        return mics;
    }

    public void start() {
        recording.set(true);
        if (RecuerdosConfig.RECORD_MICROPHONE.get()) {
            startMicrophoneCapture();
        }
        if (RecuerdosConfig.RECORD_GAME_AUDIO.get()) {
            startLoopbackCapture();
        }
    }

    private void startMicrophoneCapture() {
        try {
            AudioFormat format = new AudioFormat(48000, 16, 1, true, false);
            DataLine.Info info = new DataLine.Info(TargetDataLine.class, format);

            String preferredMic = RecuerdosConfig.MICROPHONE_NAME.get();
            TargetDataLine selectedLine = null;

            if (preferredMic != null && !preferredMic.isBlank()) {
                for (Mixer.Info mixerInfo : AudioSystem.getMixerInfo()) {
                    if (mixerInfo.getName().equalsIgnoreCase(preferredMic)) {
                        Mixer mixer = AudioSystem.getMixer(mixerInfo);
                        if (mixer.isLineSupported(info)) {
                            selectedLine = (TargetDataLine) mixer.getLine(info);
                            break;
                        }
                    }
                }
            }

            if (selectedLine == null) {
                if (!AudioSystem.isLineSupported(info)) {
                    format = new AudioFormat(44100, 16, 1, true, false);
                    info = new DataLine.Info(TargetDataLine.class, format);
                }
                if (AudioSystem.isLineSupported(info)) {
                    selectedLine = (TargetDataLine) AudioSystem.getLine(info);
                }
            }

            if (selectedLine == null) {
                RecuerdosMod.LOGGER.warn("No se encontró micrófono compatible para grabar.");
                return;
            }

            micLine = selectedLine;
            micLine.open(format, 8192);
            micLine.start();
            micActive = true;

            final AudioFormat finalFmt = format;
            micThread = new Thread(() -> {
                long totalAudioBytes = 0;
                try (RandomAccessFile raf = new RandomAccessFile(micWavFile, "rw")) {
                    raf.write(new byte[44]); // placeholder WAV header
                    byte[] buffer = new byte[4096];
                    while (recording.get()) {
                        int read = micLine.read(buffer, 0, buffer.length);
                        if (read > 0) {
                            raf.write(buffer, 0, read);
                            totalAudioBytes += read;
                        }
                    }
                    writeWavHeader(raf, finalFmt, totalAudioBytes);
                } catch (Exception e) {
                    RecuerdosMod.LOGGER.error("Error grabando micrófono", e);
                }
            }, "Recuerdos-MicCapture");
            micThread.setDaemon(true);
            micThread.start();
        } catch (Exception e) {
            RecuerdosMod.LOGGER.error("No se pudo iniciar la captura de micrófono", e);
        }
    }

    private void startLoopbackCapture() {
        try {
            File exe = extractLoopbackExe();
            if (exe == null || !exe.isFile()) return;

            ProcessBuilder pb = new ProcessBuilder(exe.getAbsolutePath(), loopbackWavFile.getAbsolutePath());
            pb.redirectErrorStream(true);
            loopbackProcess = pb.start();
            loopbackActive = true;
        } catch (Exception e) {
            RecuerdosMod.LOGGER.error("No se pudo iniciar la captura de audio del juego (WASAPI Loopback)", e);
        }
    }

    private File extractLoopbackExe() {
        try {
            File binDir = new File(gameDir, "recuerdos_bin");
            if (!binDir.exists()) binDir.mkdirs();
            File exe = new File(binDir, "loopback.exe");
            if (exe.isFile() && exe.length() > 1000) {
                return exe;
            }
            try (InputStream is = AudioCaptureManager.class.getResourceAsStream("/assets/recuerdos/bin/loopback.exe")) {
                if (is == null) {
                    RecuerdosMod.LOGGER.warn("No se encontró /assets/recuerdos/bin/loopback.exe en el JAR");
                    return null;
                }
                try (FileOutputStream fos = new FileOutputStream(exe)) {
                    byte[] buf = new byte[8192];
                    int len;
                    while ((len = is.read(buf)) > 0) {
                        fos.write(buf, 0, len);
                    }
                }
            }
            return exe;
        } catch (Exception e) {
            RecuerdosMod.LOGGER.error("Error extrayendo loopback.exe", e);
            return null;
        }
    }

    public void stop() {
        recording.set(false);

        if (micLine != null) {
            try {
                micLine.stop();
                micLine.close();
            } catch (Exception ignored) {}
        }
        if (micThread != null) {
            try {
                micThread.join(1500);
            } catch (InterruptedException ignored) {}
        }

        if (loopbackProcess != null && loopbackProcess.isAlive()) {
            try (OutputStream os = loopbackProcess.getOutputStream()) {
                os.write('\n');
                os.flush();
            } catch (Exception ignored) {}
            try {
                if (!loopbackProcess.waitFor(2, java.util.concurrent.TimeUnit.SECONDS)) {
                    loopbackProcess.destroyForcibly();
                }
            } catch (InterruptedException ignored) {
                loopbackProcess.destroyForcibly();
            }
        }
    }

    public File getMicWavFile() {
        return (micActive && micWavFile.isFile() && micWavFile.length() > 44) ? micWavFile : null;
    }

    public File getLoopbackWavFile() {
        return (loopbackActive && loopbackWavFile.isFile() && loopbackWavFile.length() > 44) ? loopbackWavFile : null;
    }

    private static void writeWavHeader(RandomAccessFile raf, AudioFormat fmt, long audioBytes) throws IOException {
        int sampleRate = (int) fmt.getSampleRate();
        int channels = fmt.getChannels();
        int bits = fmt.getSampleSizeInBits();
        int byteRate = sampleRate * channels * (bits / 8);
        int blockAlign = channels * (bits / 8);

        ByteBuffer hdr = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        hdr.put(new byte[]{'R', 'I', 'F', 'F'});
        hdr.putInt((int) (36 + audioBytes));
        hdr.put(new byte[]{'W', 'A', 'V', 'E'});
        hdr.put(new byte[]{'f', 'm', 't', ' '});
        hdr.putInt(16);
        hdr.putShort((short) 1);
        hdr.putShort((short) channels);
        hdr.putInt(sampleRate);
        hdr.putInt(byteRate);
        hdr.putShort((short) blockAlign);
        hdr.putShort((short) bits);
        hdr.put(new byte[]{'d', 'a', 't', 'a'});
        hdr.putInt((int) audioBytes);

        raf.seek(0);
        raf.write(hdr.array());
    }
}
