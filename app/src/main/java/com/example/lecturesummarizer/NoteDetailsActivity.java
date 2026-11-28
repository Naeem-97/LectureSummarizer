package com.example.lecturesummarizer;

import android.content.SharedPreferences;
import android.media.MediaPlayer;
import java.io.IOException;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONArray;

public class NoteDetailsActivity extends AppCompatActivity {

    private TextView tvNoteTitle;
    private TextView tvNoteSummary;
    private TextView tvNoteTranscript;
    private Button btnDeleteNote;
    private Button btnPlayRecording;
    private MediaPlayer mediaPlayer;
    private String audioPath = "";

    private int notePosition;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        setContentView(R.layout.activity_note_details);

        tvNoteTitle = findViewById(R.id.tvNoteTitle);
        tvNoteSummary = findViewById(R.id.tvNoteSummary);
        tvNoteTranscript = findViewById(R.id.tvNoteTranscript);
        btnDeleteNote = findViewById(R.id.btnDeleteNote);
        btnPlayRecording = findViewById(R.id.btnPlayRecording);
        audioPath = getIntent().getStringExtra("audioPath");
        if (audioPath == null || audioPath.trim().isEmpty()) {
            btnPlayRecording.setEnabled(false);
            btnPlayRecording.setText("No Audio Recording Saved");
        } else {
            btnPlayRecording.setOnClickListener(v -> togglePlayback());
        }

        String title = getIntent().getStringExtra("title");
        String summary = getIntent().getStringExtra("summary");
        String transcript = getIntent().getStringExtra("transcript");

        notePosition = getIntent().getIntExtra(
                "position",
                -1
        );

        tvNoteTitle.setText(title);
        tvNoteSummary.setText(summary);
        tvNoteTranscript.setText(transcript);


        btnDeleteNote.setOnClickListener(v -> {

            new androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle("Delete Note")
                    .setMessage("Are you sure you want to delete this saved note?")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Delete", (dialog, which) -> {
                        deleteNote();
                    })
                    .show();
        });
    }


    private void togglePlayback() {
        if (audioPath.isEmpty()) return;
        if (mediaPlayer != null && mediaPlayer.isPlaying()) {
            mediaPlayer.pause();
            btnPlayRecording.setText("▶  Resume Recording");
            return;
        }
        if (mediaPlayer != null) {
            mediaPlayer.start();
            btnPlayRecording.setText("⏸  Pause Recording");
            return;
        }
        mediaPlayer = new MediaPlayer();
        try {
            mediaPlayer.setDataSource(audioPath);
            mediaPlayer.setOnPreparedListener(player -> {
                player.start();
                btnPlayRecording.setText("⏸  Pause Recording");
            });
            mediaPlayer.setOnCompletionListener(player -> {
                btnPlayRecording.setText("▶  Play Recording");
                player.release();
                mediaPlayer = null;
            });
            mediaPlayer.setOnErrorListener((player, what, extra) -> {
                Toast.makeText(this, "Could not play this recording.", Toast.LENGTH_SHORT).show();
                player.release();
                mediaPlayer = null;
                btnPlayRecording.setText("▶  Play Recording");
                return true;
            });
            mediaPlayer.prepareAsync();
        } catch (IOException e) {
            mediaPlayer.release();
            mediaPlayer = null;
            Toast.makeText(this, "Recording file is unavailable.", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onDestroy() {
        if (mediaPlayer != null) {
            try { mediaPlayer.stop(); } catch (Exception ignored) {}
            mediaPlayer.release();
            mediaPlayer = null;
        }
        super.onDestroy();
    }

    private void deleteNote() {

        if (notePosition < 0) {
            return;
        }

        SharedPreferences preferences =
                getSharedPreferences(
                        "LectureSummarizer",
                        MODE_PRIVATE
                );

        String savedData = preferences.getString(
                "saved_notes",
                "[]"
        );

        try {

            JSONArray notesArray =
                    new JSONArray(savedData);

            if (notePosition < notesArray.length()) {

                notesArray.remove(notePosition);

                preferences.edit()
                        .putString(
                                "saved_notes",
                                notesArray.toString()
                        )
                        .apply();

                Toast.makeText(
                        this,
                        "Note deleted successfully.",
                        Toast.LENGTH_SHORT
                ).show();

                finish();
            }

        } catch (Exception e) {

            Toast.makeText(
                    this,
                    "Could not delete note.",
                    Toast.LENGTH_SHORT
            ).show();
        }
    }
}