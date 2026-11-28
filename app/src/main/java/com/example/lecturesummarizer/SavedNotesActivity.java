package com.example.lecturesummarizer;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.Toast;
import android.widget.Button;

import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;

public class SavedNotesActivity extends AppCompatActivity {

    private ListView listSavedNotes;

    private ArrayList<String> noteTitles;
    private ArrayList<String> noteSummaries;

    private SharedPreferences preferences;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        setContentView(R.layout.activity_saved_notes);

        listSavedNotes = findViewById(R.id.listSavedNotes);
        Button btnHome = findViewById(R.id.btnHome);

        btnHome.setOnClickListener(v -> {
            Intent intent = new Intent(
                    SavedNotesActivity.this,
                    MainActivity.class
            );

            startActivity(intent);
        });
        preferences = getSharedPreferences(
                "LectureSummarizer",
                MODE_PRIVATE
        );

        loadSavedNotes();
    }

    private void loadSavedNotes() {

        noteTitles = new ArrayList<>();
        noteSummaries = new ArrayList<>();

        String savedData = preferences.getString(
                "saved_notes",
                "[]"
        );

        try {

            JSONArray notesArray = new JSONArray(savedData);

            for (int i = 0; i < notesArray.length(); i++) {

                JSONObject note = notesArray.getJSONObject(i);

                noteTitles.add(
                        note.getString("title")
                );

                noteSummaries.add(
                        note.getString("summary")
                );
            }

        } catch (Exception e) {

            Toast.makeText(
                    this,
                    "Could not load saved notes.",
                    Toast.LENGTH_SHORT
            ).show();
        }

        ArrayAdapter<String> adapter =
                new ArrayAdapter<String>(
                        this,
                        android.R.layout.simple_list_item_1,
                        noteTitles
                ) {
                    @Override
                    public android.view.View getView(
                            int position,
                            android.view.View convertView,
                            android.view.ViewGroup parent) {

                        android.view.View view = super.getView(
                                position, convertView, parent
                        );

                        android.widget.TextView title =
                                view.findViewById(android.R.id.text1);

                        title.setTextColor(
                                android.graphics.Color.rgb(35, 40, 55)
                        );

                        title.setTextSize(18);
                        title.setPadding(24, 24, 24, 24);

                        return view;
                    }
                };

        listSavedNotes.setAdapter(adapter);

        listSavedNotes.setOnItemClickListener(
                (parent, view, position, id) -> {

                    String currentsavedData =
                            preferences.getString(
                                    "saved_notes",
                                    "[]"
                            );

                    try {

                        JSONArray notesArray =
                                new JSONArray(currentsavedData);

                        JSONObject note =
                                notesArray.getJSONObject(position);

                        Intent intent = new Intent(
                                SavedNotesActivity.this,
                                NoteDetailsActivity.class
                        );

                        intent.putExtra(
                                "title",
                                note.getString("title")
                        );

                        intent.putExtra(
                                "summary",
                                note.getString("summary")
                        );

                        intent.putExtra(
                                "keyPoints",
                                note.optString("keyPoints", "")
                        );

                        intent.putExtra(
                                "transcript",
                                note.getString("transcript")
                        );

                        intent.putExtra(
                                "audioPath",
                                note.optString("audioPath", "")
                        );

                        intent.putExtra(
                                "position",
                                position
                        );

                        startActivity(intent);

                    } catch (Exception e) {

                        Toast.makeText(
                                this,
                                "Could not open note.",
                                Toast.LENGTH_SHORT
                        ).show();
                    }
                }
        );
    }

    @Override
    protected void onResume() {
        super.onResume();

        if (preferences != null) {
            loadSavedNotes();
        }
    }
}