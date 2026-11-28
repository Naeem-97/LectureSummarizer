package com.example.lecturesummarizer;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;

import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {

    private Button btnStartRecording;
    private Button btnSavedNotes;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        setContentView(R.layout.activity_main);

        btnStartRecording = findViewById(R.id.btnStartRecording);
        btnSavedNotes = findViewById(R.id.btnSavedNotes);

        btnStartRecording.setOnClickListener(v -> {

            Intent intent = new Intent(
                    MainActivity.this,
                    RecordingActivity.class
            );

            startActivity(intent);
        });

        btnSavedNotes.setOnClickListener(v -> {

            Intent intent = new Intent(
                    MainActivity.this,
                    SavedNotesActivity.class
            );

            startActivity(intent);
        });
    }
}