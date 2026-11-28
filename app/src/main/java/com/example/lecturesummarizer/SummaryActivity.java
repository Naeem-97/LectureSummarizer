package com.example.lecturesummarizer;

import android.content.SharedPreferences;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import com.google.firebase.FirebaseApp;
import com.google.firebase.appcheck.FirebaseAppCheck;
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory;
import com.google.firebase.ai.FirebaseAI;
import com.google.firebase.ai.GenerativeModel;
import com.google.firebase.ai.type.GenerativeBackend;
import com.google.firebase.ai.java.GenerativeModelFutures;
import com.google.firebase.ai.type.Content;
import com.google.firebase.ai.type.GenerateContentResponse;

import com.google.common.util.concurrent.FutureCallback;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;

import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

public class SummaryActivity extends AppCompatActivity {

    private TextView tvSummary;
    private TextView tvTranscript;
    private Button btnSaveSummary;
    private Button btnCopySummary;
    private Button btnShareSummary;
    private EditText etTitle;

    private String transcript;
    private String audioPath;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        FirebaseApp.initializeApp(this);

        FirebaseAppCheck firebaseAppCheck = FirebaseAppCheck.getInstance();
        firebaseAppCheck.installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
        );

        setContentView(R.layout.activity_summary);

        tvSummary = findViewById(R.id.tvSummary);
        tvTranscript = findViewById(R.id.tvTranscript);
        btnSaveSummary = findViewById(R.id.btnSaveSummary);
        etTitle = findViewById(R.id.etTitle);
        btnCopySummary = findViewById(R.id.btnCopySummary);
        btnShareSummary = findViewById(R.id.btnShareSummary);
        transcript = getIntent().getStringExtra("transcript");
        audioPath = getIntent().getStringExtra("audioPath");

        if (transcript == null || transcript.trim().isEmpty()) {
            Toast.makeText(
                    this,
                    "No transcript available.",
                    Toast.LENGTH_LONG
            ).show();
            finish();
            return;
        }

        tvTranscript.setText(transcript);

        generateSummary();
        generateAiKeyPoints();


        btnSaveSummary.setOnClickListener(v -> {
            saveSummary();

        });
        btnCopySummary.setOnClickListener(v -> {
            copySummary();
        });

        btnShareSummary.setOnClickListener(v -> {
            shareSummary();
        });
    }



    private void generateSummary() {
        String cleanedText = transcript
                .replaceAll("\\s+", " ")
                .trim();

        if (cleanedText.isEmpty()) {
            tvSummary.setText("No transcript available to summarize.");
            return;
        }

        String[] sentences = cleanedText.split("(?<=[.!?])\\s+");

        if (sentences.length == 1) {
            tvSummary.setText("• " + cleanedText);
            return;
        }

        Set<String> stopWords = new HashSet<>(Arrays.asList(
                "a", "an", "the", "is", "are", "was", "were",
                "be", "been", "being", "to", "of", "in", "on",
                "for", "and", "or", "but", "with", "as", "at",
                "by", "from", "that", "this", "it", "its",
                "we", "you", "they", "he", "she", "i",
                "have", "has", "had", "do", "does", "did",
                "will", "would", "can", "could", "should",
                "about", "into", "than", "then", "there",
                "their", "our", "your", "not", "also"
        ));

        Map<String, Integer> wordFrequency = new HashMap<>();

        for (String sentence : sentences) {
            String[] words = sentence.toLowerCase(Locale.ROOT)
                    .replaceAll("[^a-z0-9 ]", "")
                    .split("\\s+");

            for (String word : words) {
                if (word.length() > 2 && !stopWords.contains(word)) {
                    wordFrequency.put(
                            word,
                            wordFrequency.getOrDefault(word, 0) + 1
                    );
                }
            }
        }

        List<SentenceScore> scoredSentences = new ArrayList<>();

        for (int i = 0; i < sentences.length; i++) {
            String sentence = sentences[i];

            String[] words = sentence.toLowerCase(Locale.ROOT)
                    .replaceAll("[^a-z0-9 ]", "")
                    .split("\\s+");

            double score = 0;
            int meaningfulWordCount = 0;

            for (String word : words) {
                if (word.length() > 2 && !stopWords.contains(word)) {
                    score += Math.log(
                            1 + wordFrequency.getOrDefault(word, 0)
                    );
                    meaningfulWordCount++;
                }
            }

            if (meaningfulWordCount > 0) {
                score = score / meaningfulWordCount;
            }

            // Slightly favor the opening sentence for context.
            if (i == 0) {
                score *= 1.10;
            }

            // Avoid selecting very long sentences just because they contain
            // many words.
            int wordCount = sentence.trim().split("\\s+").length;
            if (wordCount > 35) {
                score *= 0.85;
            }

            scoredSentences.add(
                    new SentenceScore(i, sentence, score)
            );
        }

        scoredSentences.sort(
                (a, b) -> Double.compare(b.score, a.score)
        );

        // Select fewer sentences as the transcript gets shorter.
        int summaryCount = Math.max(
                1,
                Math.min(
                        3,
                        (int) Math.ceil(sentences.length * 0.20)
                )
        );

        // Keep only sentences with useful words when possible.
        List<SentenceScore> selected = new ArrayList<>();

        for (SentenceScore sentence : scoredSentences) {
            if (sentence.score > 0 && selected.size() < summaryCount) {
                selected.add(sentence);
            }
        }

        // If no sentence received a meaningful score, keep the first sentence.
        if (selected.isEmpty()) {
            selected.add(scoredSentences.get(0));
        }

        // Restore the original order of selected sentences.
        selected.sort(
                (a, b) -> Integer.compare(a.index, b.index)
        );

        StringBuilder summary = new StringBuilder();

        for (SentenceScore sentence : selected) {
            if (summary.length() > 0) {
                summary.append(" ");
            }
            summary.append(sentence.text.trim());
        }

        StringBuilder keyPoints = new StringBuilder();

        for (SentenceScore sentence : selected) {
            keyPoints.append("• ")
                    .append(sentence.text.trim())
                    .append("\n\n");
        }

        tvSummary.setText(keyPoints.toString().trim());
    }


    private void saveSummary() {

        String summary = tvSummary.getText().toString().trim();

        if (summary.isEmpty()) {

            Toast.makeText(
                    this,
                    "There is no summary to save.",
                    Toast.LENGTH_SHORT
            ).show();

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

            JSONObject newNote = new JSONObject();

            String title = etTitle.getText().toString().trim();

            if (title.isEmpty()) {

                title =
                        "Lecture - " +
                                new SimpleDateFormat(
                                        "dd MMM yyyy, hh:mm a",
                                        Locale.getDefault()
                                ).format(new Date());
            }

            newNote.put("title", title);
            newNote.put("summary", summary);
            newNote.put("transcript", transcript);
            newNote.put("audioPath", audioPath == null ? "" : audioPath);

            notesArray.put(newNote);

            preferences.edit()
                    .putString(
                            "saved_notes",
                            notesArray.toString()
                    )
                    .apply();

            Toast.makeText(
                    this,
                    "Summary saved successfully!",
                    Toast.LENGTH_SHORT
            ).show();

        } catch (Exception e) {

            Toast.makeText(
                    this,
                    "Could not save summary.",
                    Toast.LENGTH_SHORT
            ).show();
        }
    }
    private void copySummary() {

        String summary = tvSummary.getText().toString().trim();

        ClipboardManager clipboard =
                (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);

        ClipData clip =
                ClipData.newPlainText(
                        "Lecture Summary",
                        summary
                );

        clipboard.setPrimaryClip(clip);

        Toast.makeText(
                this,
                "Summary copied to clipboard.",
                Toast.LENGTH_SHORT
        ).show();
    }
    private void shareSummary() {

        String title = etTitle.getText().toString().trim();
        String summary = tvSummary.getText().toString().trim();

        if (title.isEmpty()) {
            title = "Lecture Summary";
        }

        String shareText =
                title + "\n\n" +
                        "Summary:\n" +
                        summary;

        Intent shareIntent = new Intent(
                Intent.ACTION_SEND
        );

        shareIntent.setType("text/plain");
        shareIntent.putExtra(
                Intent.EXTRA_TEXT,
                shareText
        );

        startActivity(
                Intent.createChooser(
                        shareIntent,
                        "Share Summary"
                )
        );
    }

    // Helper class used by generateSummary()
    private static class SentenceScore {

        int index;
        String text;
        double score;

        SentenceScore(int index, String text, double score) {
            this.index = index;
            this.text = text;
            this.score = score;
        }
    }
    private void generateAiKeyPoints() {
        GenerativeModel ai = FirebaseAI.getInstance(
                GenerativeBackend.googleAI()
        ).generativeModel("gemini-3.5-flash-lite");

        GenerativeModelFutures model =
                GenerativeModelFutures.from(ai);

        String prompt =
                "Summarize the following lecture transcript into clear, meaningful key points. " +
                        "Use simple language, preserve important facts and definitions, avoid repetition, " +
                        "and do not invent information. Return only bullet points.\n\n" +
                        "Lecture transcript:\n" + transcript;

        Content content = new Content.Builder()
                .addText(prompt)
                .build();

        ListenableFuture<GenerateContentResponse> response =
                model.generateContent(content);

        Executor executor = Executors.newSingleThreadExecutor();

        Futures.addCallback(response, new FutureCallback<GenerateContentResponse>() {
            @Override
            public void onSuccess(GenerateContentResponse result) {
                String aiSummary = result.getText();

                runOnUiThread(() -> {
                    if (aiSummary != null && !aiSummary.trim().isEmpty()) {
                        tvSummary.setText(aiSummary.trim());
                    }
                });
            }

            @Override
            public void onFailure(Throwable t) {
                android.util.Log.e(
                        "GeminiAI",
                        "AI summarization failed",
                        t
                );

                runOnUiThread(() ->
                        Toast.makeText(
                                SummaryActivity.this,
                                "AI summarization failed. Check Logcat.",
                                Toast.LENGTH_LONG
                        ).show()
                );
            }
        }, executor);
    }
}