package com.example.lecturesummarizer;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

public class RecordingActivity extends AppCompatActivity {

    private static final int RECORD_AUDIO_PERMISSION_CODE = 100;

    private Button btnMic;
    private Button btnGenerateSummary;
    private TextView tvStatus;
    private EditText etTranscript;
    private ContinuousLectureRecorder recorder;
    private boolean isListening = false;
    private boolean recordingFinalizing = false;
    private String committedTranscript = "";
    private String lastAudioPath = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_recording);

        btnMic = findViewById(R.id.btnMic);
        btnGenerateSummary = findViewById(R.id.btnGenerateSummary);
        tvStatus = findViewById(R.id.tvStatus);
        etTranscript = findViewById(R.id.etTranscript);

        recorder = new ContinuousLectureRecorder(this, new ContinuousLectureRecorder.Listener() {
            @Override public void onStatus(String status) {
                runOnUiThread(() -> {
                    if (isFinishing()) return;
                    tvStatus.setText(status);
                    if ("Recording stopped.".equals(status)) {
                        isListening = false;
                        recordingFinalizing = false;
                        btnMic.setEnabled(true);
                        btnMic.setText("🎤  Start Listening");
                        btnGenerateSummary.setEnabled(!etTranscript.getText().toString().trim().isEmpty());
                    }
                });
            }

            @Override public void onPartialTranscript(String text) {
                runOnUiThread(() -> {
                    if (isFinishing() || !isListening) return;
                    String visible = joinTranscript(committedTranscript, text);
                    etTranscript.setText(visible);
                    etTranscript.setSelection(etTranscript.length());
                });
            }

            @Override public void onFinalTranscript(String text) {
                runOnUiThread(() -> {
                    if (isFinishing()) return;
                    committedTranscript = joinTranscript(committedTranscript, text);
                    etTranscript.setText(committedTranscript);
                    etTranscript.setSelection(etTranscript.length());
                });
            }

            @Override public void onRecordingSaved(String absolutePath) {
                runOnUiThread(() -> {
                    if (isFinishing()) return;
                    lastAudioPath = absolutePath;
                    recordingFinalizing = false;
                    btnGenerateSummary.setEnabled(true);
                    tvStatus.setText("Audio saved. You can generate the summary now.");
                    Toast.makeText(RecordingActivity.this, "Recording saved as WAV.", Toast.LENGTH_SHORT).show();
                });
            }

            @Override public void onError(String message) {
                runOnUiThread(() -> {
                    if (isFinishing()) return;
                    isListening = false;
                    recordingFinalizing = false;
                    btnMic.setText("🎤  Start Listening");
                    btnGenerateSummary.setEnabled(true);
                    tvStatus.setText(message);
                    Toast.makeText(RecordingActivity.this, message, Toast.LENGTH_LONG).show();
                });
            }
        });

        btnMic.setOnClickListener(v -> {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this,
                        new String[]{Manifest.permission.RECORD_AUDIO}, RECORD_AUDIO_PERMISSION_CODE);
            } else if (!isListening && !recordingFinalizing) {
                startListening();
            } else if (isListening) {
                stopListening();
            }
        });

        btnGenerateSummary.setOnClickListener(v -> {
            if (isListening || recordingFinalizing) {
                Toast.makeText(this, "Stop recording and wait for the audio to save first.", Toast.LENGTH_SHORT).show();
                return;
            }
            String transcript = etTranscript.getText().toString().trim();
            if (transcript.isEmpty()) {
                Toast.makeText(this, "Please record or enter some lecture text first.", Toast.LENGTH_SHORT).show();
                return;
            }
            Intent intent = new Intent(RecordingActivity.this, SummaryActivity.class);
            intent.putExtra("transcript", transcript);
            intent.putExtra("audioPath", lastAudioPath);
            startActivity(intent);
        });
    }

    private void startListening() {
        committedTranscript = etTranscript.getText().toString().trim();
        lastAudioPath = "";
        isListening = true;
        recordingFinalizing = false;
        btnMic.setText("⏹  Stop Listening");
        btnGenerateSummary.setEnabled(false);
        tvStatus.setText("Preparing offline English transcription...");
        recorder.start();
    }

    private void stopListening() {
        isListening = false;
        recordingFinalizing = true;
        btnMic.setText("🎤  Start Listening");
        btnMic.setEnabled(false);
        btnGenerateSummary.setEnabled(false);
        tvStatus.setText("Finishing transcript and saving audio...");
        recorder.stop();
        // The recorder callback enables summary generation when the WAV header is finalized.
        btnMic.postDelayed(() -> {
            if (!isFinishing()) btnMic.setEnabled(true);
        }, 250);
    }

    private String joinTranscript(String first, String second) {
        String a = first == null ? "" : first.trim();
        String b = second == null ? "" : second.trim();
        if (a.isEmpty()) return b;
        if (b.isEmpty()) return a;
        return a + " " + b;
    }

    @Override
    protected void onDestroy() {
        if (recorder != null) recorder.release();
        super.onDestroy();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == RECORD_AUDIO_PERMISSION_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startListening();
            } else {
                Toast.makeText(this, "Microphone permission is required.", Toast.LENGTH_LONG).show();
            }
        }
    }
}
