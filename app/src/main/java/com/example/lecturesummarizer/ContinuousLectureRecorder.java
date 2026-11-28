package com.example.lecturesummarizer;

import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Environment;

import org.json.JSONObject;
import org.vosk.Model;
import org.vosk.Recognizer;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.Arrays;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Captures microphone audio continuously, saves it as WAV, and feeds the same PCM stream to Vosk. */
public class ContinuousLectureRecorder {

    public interface Listener {
        void onStatus(String status);
        void onPartialTranscript(String text);
        void onFinalTranscript(String text);
        void onRecordingSaved(String absolutePath);
        void onError(String message);
    }

    private static final int SAMPLE_RATE = 16000;
    private static final String MODEL_NAME = "vosk-model-small-en-us-0.15";
    private static final String MODEL_URL = "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip";

    private final Context appContext;
    private final Listener listener;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private volatile boolean stopRequested = false;
    private volatile AudioRecord activeRecorder;
    private volatile boolean running = false;
    private Model model;

    public ContinuousLectureRecorder(Context context, Listener listener) {
        this.appContext = context.getApplicationContext();
        this.listener = listener;
    }

    public boolean isRunning() {
        return running;
    }

    public void start() {
        if (running) return;
        stopRequested = false;
        running = true;
        worker.execute(() -> {
            File wavFile = null;
            Recognizer recognizer = null;
            AudioRecord recorder = null;
            FileOutputStream output = null;
            Thread recognitionThread = null;
            BlockingQueue<byte[]> audioQueue = null;
            AtomicBoolean recognitionEnabled = new AtomicBoolean(true);
            long pcmBytesWritten = 0;
            try {
                notifyStatus("Preparing offline English speech recognition...");
                ensureModelAvailable();
                if (stopRequested) {
                    running = false;
                    return;
                }
                if (model == null) model = new Model(new File(appContext.getFilesDir(), MODEL_NAME).getAbsolutePath());
                recognizer = new Recognizer(model, SAMPLE_RATE);

                int minBuffer = AudioRecord.getMinBufferSize(
                        SAMPLE_RATE,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT);
                if (minBuffer <= 0) throw new IOException("The phone's microphone could not be initialized.");
                int bufferSize = Math.max(minBuffer * 2, 8192);
                recorder = new AudioRecord(
                        MediaRecorder.AudioSource.VOICE_RECOGNITION,
                        SAMPLE_RATE,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        bufferSize);
                if (recorder.getState() != AudioRecord.STATE_INITIALIZED) {
                    recorder.release();
                    throw new IOException("Microphone initialization failed. Check microphone permission.");
                }

                File musicDir = appContext.getExternalFilesDir(Environment.DIRECTORY_MUSIC);
                if (musicDir == null) musicDir = new File(appContext.getFilesDir(), "Music");
                if (!musicDir.exists() && !musicDir.mkdirs()) throw new IOException("Could not create the recording folder.");
                String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
                wavFile = new File(musicDir, "lecture_" + stamp + ".wav");
                output = new FileOutputStream(wavFile);
                output.write(new byte[44]); // WAV header is filled in after recording stops.

                audioQueue = new LinkedBlockingQueue<>();
                final BlockingQueue<byte[]> queueForRecognition = audioQueue;
                final Recognizer recognizerForThread = recognizer;
                recognitionThread = new Thread(() -> {
                    try {
                        while (true) {
                            byte[] chunk = queueForRecognition.take();
                            if (chunk.length == 0) break; // end-of-stream marker
                            if (!recognitionEnabled.get()) continue;
                            try {
                                if (recognizerForThread.acceptWaveForm(chunk, chunk.length)) {
                                    publishFinalResult(recognizerForThread.getResult());
                                } else {
                                    publishPartialResult(recognizerForThread.getPartialResult());
                                }
                            } catch (Exception recognitionError) {
                                recognitionEnabled.set(false);
                                notifyStatus("Live transcription stopped; audio recording is continuing. " + safeMessage(recognitionError));
                                break;
                            }
                        }
                    } catch (InterruptedException ignored) {
                        Thread.currentThread().interrupt();
                    }
                }, "LectureSpeechRecognition");
                recognitionThread.start();

                activeRecorder = recorder;
                recorder.startRecording();
                notifyStatus("Recording continuously. Pauses are okay.");
                byte[] buffer = new byte[4096];

                while (!stopRequested) {
                    int count = recorder.read(buffer, 0, buffer.length);
                    if (count > 0) {
                        // Audio is written to disk first; ASR runs on a separate thread.
                        output.write(buffer, 0, count);
                        pcmBytesWritten += count;
                        if (recognitionEnabled.get()) audioQueue.offer(Arrays.copyOf(buffer, count));
                    } else if (count < 0 && !stopRequested) {
                        throw new IOException("Microphone audio capture stopped unexpectedly (code " + count + ").");
                    }
                }

                if (audioQueue != null) audioQueue.offer(new byte[0]);
                if (recognitionThread != null) recognitionThread.join();
                if (recognizer != null && recognitionEnabled.get()) {
                    try { publishFinalResult(recognizer.getFinalResult()); } catch (Exception ignored) {}
                }
            } catch (Exception e) {
                if (!stopRequested) notifyError("Recording failed: " + safeMessage(e));
            } finally {
                if (audioQueue != null) audioQueue.offer(new byte[0]);
                if (recognitionThread != null && recognitionThread.isAlive()) {
                    try { recognitionThread.join(3000); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
                }
                activeRecorder = null;
                if (recorder != null) {
                    try { if (recorder.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) recorder.stop(); } catch (Exception ignored) {}
                    try { recorder.release(); } catch (Exception ignored) {}
                }
                if (output != null) {
                    try { output.close(); } catch (Exception ignored) {}
                }
                if (wavFile != null && wavFile.exists()) {
                    try {
                        writeWavHeader(wavFile, pcmBytesWritten);
                        notifyRecordingSaved(wavFile.getAbsolutePath());
                    } catch (Exception e) {
                        notifyError("Audio was captured but the WAV file could not be finalized: " + safeMessage(e));
                    }
                }
                if (recognizer != null) {
                    try { recognizer.close(); } catch (Exception ignored) {}
                }
                running = false;
                notifyStatus("Recording stopped.");
            }
        });
    }

    public void stop() {
        stopRequested = true;
        AudioRecord recorder = activeRecorder;
        if (recorder != null) {
            try {
                if (recorder.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) recorder.stop();
            } catch (Exception ignored) {}
        }
    }

    public void release() {
        stop();
        // Queue cleanup behind any active recording task, then reject new work.
        worker.execute(() -> {
            if (model != null) {
                try { model.close(); } catch (Exception ignored) {}
                model = null;
            }
        });
        worker.shutdown();
    }

    private void ensureModelAvailable() throws IOException {
        File modelDir = new File(appContext.getFilesDir(), MODEL_NAME);
        File modelConfig = new File(modelDir, "am/final.mdl");
        if (modelConfig.exists()) return;

        notifyStatus("Downloading the English model once (about 40 MB)...");
        File zipFile = new File(appContext.getFilesDir(), "vosk-english-model.zip");
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(MODEL_URL).openConnection();
            connection.setConnectTimeout(20000);
            connection.setReadTimeout(60000);
            connection.setInstanceFollowRedirects(true);
            connection.connect();
            int responseCode = connection.getResponseCode();
            if (responseCode < 200 || responseCode >= 300) throw new IOException("Model download returned HTTP " + responseCode);
            try (InputStream in = new BufferedInputStream(connection.getInputStream());
                 FileOutputStream out = new FileOutputStream(zipFile)) {
                byte[] bytes = new byte[16384];
                int count;
                while ((count = in.read(bytes)) != -1) {
                    if (stopRequested) throw new IOException("Model download cancelled.");
                    out.write(bytes, 0, count);
                }
            }
        } finally {
            if (connection != null) connection.disconnect();
        }

        File canonicalRoot = appContext.getFilesDir().getCanonicalFile();
        try (ZipInputStream zis = new ZipInputStream(new BufferedInputStream(new java.io.FileInputStream(zipFile)))) {
            ZipEntry entry;
            byte[] buffer = new byte[16384];
            while ((entry = zis.getNextEntry()) != null) {
                File outputFile = new File(appContext.getFilesDir(), entry.getName());
                if (!outputFile.getCanonicalPath().startsWith(canonicalRoot.getPath() + File.separator)) {
                    throw new IOException("Invalid path in downloaded speech model.");
                }
                if (entry.isDirectory()) {
                    if (!outputFile.exists() && !outputFile.mkdirs()) throw new IOException("Could not unpack speech model.");
                } else {
                    File parent = outputFile.getParentFile();
                    if (parent != null && !parent.exists() && !parent.mkdirs()) throw new IOException("Could not unpack speech model.");
                    try (FileOutputStream out = new FileOutputStream(outputFile)) {
                        int count;
                        while ((count = zis.read(buffer)) != -1) out.write(buffer, 0, count);
                    }
                }
                zis.closeEntry();
            }
        } finally {
            // Keep no redundant archive after extraction.
            //noinspection ResultOfMethodCallIgnored
            zipFile.delete();
        }
        if (!modelConfig.exists()) throw new IOException("The English speech model could not be unpacked correctly. Please retry with internet access.");
    }

    private void publishPartialResult(String json) {
        try {
            String text = new JSONObject(json).optString("partial", "").trim();
            if (!text.isEmpty()) listener.onPartialTranscript(text);
        } catch (Exception ignored) {}
    }

    private void publishFinalResult(String json) {
        try {
            String text = new JSONObject(json).optString("text", "").trim();
            if (!text.isEmpty()) listener.onFinalTranscript(text);
        } catch (Exception ignored) {}
    }

    private void notifyStatus(String status) { listener.onStatus(status); }
    private void notifyError(String message) { listener.onError(message); }
    private void notifyRecordingSaved(String path) { listener.onRecordingSaved(path); }

    private String safeMessage(Exception e) {
        String message = e.getMessage();
        return message == null || message.trim().isEmpty() ? e.getClass().getSimpleName() : message;
    }

    private void writeWavHeader(File file, long pcmLength) throws IOException {
        RandomAccessFile wav = new RandomAccessFile(file, "rw");
        try {
            wav.seek(0);
            writeAscii(wav, "RIFF"); writeIntLE(wav, (int) (36 + pcmLength)); writeAscii(wav, "WAVE");
            writeAscii(wav, "fmt "); writeIntLE(wav, 16); writeShortLE(wav, (short) 1);
            writeShortLE(wav, (short) 1); writeIntLE(wav, SAMPLE_RATE);
            writeIntLE(wav, SAMPLE_RATE * 2); writeShortLE(wav, (short) 2); writeShortLE(wav, (short) 16);
            writeAscii(wav, "data"); writeIntLE(wav, (int) pcmLength);
        } finally { wav.close(); }
    }

    private void writeAscii(RandomAccessFile out, String value) throws IOException {
        out.write(value.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
    }
    private void writeIntLE(RandomAccessFile out, int value) throws IOException {
        out.write(value & 0xff); out.write((value >> 8) & 0xff); out.write((value >> 16) & 0xff); out.write((value >> 24) & 0xff);
    }
    private void writeShortLE(RandomAccessFile out, short value) throws IOException {
        out.write(value & 0xff); out.write((value >> 8) & 0xff);
    }
}
