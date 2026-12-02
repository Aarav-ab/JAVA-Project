package com.nagrikconnect.util;

import javax.sound.sampled.*;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Native Java Sound API voice recorder & WAV playback helper for complaint Step 1 evidence.
 */
public class AudioRecorderUtil {

    private static final AudioFormat FORMAT = new AudioFormat(16000.0f, 16, 1, true, false);

    private TargetDataLine targetLine;
    private Thread captureThread;
    private volatile boolean recording;
    private File outputFile;
    private Clip activeClip;

    public boolean isRecording() {
        return recording;
    }

    public void startRecording(Path destinationDir) throws LineUnavailableException, IOException {
        if (recording) return;
        Files.createDirectories(destinationDir);
        outputFile = destinationDir.resolve("voice-note-" + System.currentTimeMillis() + ".wav").toFile();

        DataLine.Info info = new DataLine.Info(TargetDataLine.class, FORMAT);
        if (!AudioSystem.isLineSupported(info)) {
            throw new LineUnavailableException("No compatible audio capture device found.");
        }

        targetLine = (TargetDataLine) AudioSystem.getLine(info);
        targetLine.open(FORMAT);
        targetLine.start();
        recording = true;

        captureThread = new Thread(() -> {
            try (AudioInputStream audioStream = new AudioInputStream(targetLine)) {
                AudioSystem.write(audioStream, AudioFileFormat.Type.WAVE, outputFile);
            } catch (IOException ignored) {
                // Recording stopped or closed
            }
        }, "nagrik-audio-recorder");
        captureThread.setDaemon(true);
        captureThread.start();
    }

    public File stopRecording() {
        recording = false;
        if (targetLine != null) {
            try {
                targetLine.stop();
                targetLine.close();
            } catch (Exception ignored) {
                // ignore
            }
        }
        if (captureThread != null) {
            try {
                captureThread.join(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        return outputFile;
    }

    public void playWav(File wavFile, Runnable onComplete) throws Exception {
        stopPlayback();
        try (AudioInputStream stream = AudioSystem.getAudioInputStream(wavFile)) {
            activeClip = AudioSystem.getClip();
            activeClip.open(stream);
            activeClip.addLineListener(event -> {
                if (event.getType() == LineEvent.Type.STOP && onComplete != null) {
                    onComplete.run();
                }
            });
            activeClip.start();
        }
    }

    public void stopPlayback() {
        if (activeClip != null) {
            try {
                activeClip.stop();
                activeClip.close();
            } catch (Exception ignored) {
                // ignore
            }
            activeClip = null;
        }
    }
}
