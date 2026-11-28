# LectureSummarizer

**An Android application for continuous lecture recording, English speech transcription, AI-powered summarization, and organized study notes.**

## Overview

LectureSummarizer helps students convert spoken lectures into readable transcripts, meaningful summaries, and important key points.

The application uses Vosk for continuous English speech recognition and Firebase AI with Google's Gemini model for AI-powered summarization.

## Features

- **Continuous Lecture Recording:** Captures microphone audio continuously using Android AudioRecord.
- **Live Speech Transcription:** Converts English speech into text using Vosk's streaming recognizer.
- **WAV Audio Storage:** Saves lecture recordings as WAV files in app-specific storage.
- **Audio Playback:** Play and pause saved lecture recordings.
- **Transcript Editing:** Review and edit generated transcripts.
- **AI-Powered Summarization:** Generate meaningful lecture summaries using Firebase AI and Gemini.
- **Key Point Extraction:** Extract important facts, concepts, and definitions.
- **Saved Notes:** Store and revisit lecture summaries using SharedPreferences.
- **Note Details:** View saved notes and access their associated recordings.

## Technology Stack

| Technology | Purpose |
|---|---|
| Java | Android application development |
| Android Studio | Development environment |
| Vosk Android | Continuous English speech recognition |
| Android AudioRecord | Continuous microphone audio capture |
| Firebase AI | AI integration |
| Google Gemini | Summary and key-point generation |
| SharedPreferences | Local note storage |
| Gradle Kotlin DSL | Build and dependency management |

## Application Workflow

1. Start a lecture recording.
2. Download the Vosk English model on the first run.
3. Capture audio continuously through the microphone.
4. Convert speech into text while recording.
5. Stop recording and save the WAV audio file.
6. Review and edit the transcript.
7. Generate a summary and key points using Firebase AI.
8. Save the notes and revisit them later.
9. Play the associated recording from the note details screen.

## First-Run Model Download

The application downloads the official Vosk small English model (approximately 40 MB) from alphacephei.com during the first recording.

The model is extracted into the application's private files directory.

After the initial download:
- Speech recognition uses the locally stored model.
- An internet connection is not required for subsequent speech recognition.
- AI summarization still requires internet access.

## Project Structure
LectureSummarizer/
├── app/
│   └── src/
│       └── main/
│           ├── java/
│           │   └── com/example/lecturesummarizer/
│           │       ├── MainActivity.java
│           │       ├── ContinuousLectureRecorder.java
│           │       ├── RecordingActivity.java
│           │       ├── SummaryActivity.java
│           │       ├── SavedNotesActivity.java
│           │       └── NoteDetailsActivity.java
│           ├── res/
│           └── AndroidManifest.xml
├── gradle/
├── build.gradle.kts
├── settings.gradle.kts
└── README.md


## Setup and Installation

1. Clone or download this repository.
2. Open the `LectureSummarizer` folder in Android Studio.
3. Allow Gradle to sync and download the required dependencies.
4. Configure your own Firebase project and register the Android application.
5. Place your Firebase `google-services.json` file inside the `app/` directory.
6. Connect an Android device with USB debugging enabled.
7. Run the application and grant microphone permission.
8. Keep internet enabled during the first recording so the Vosk model can download.

## Permissions

- `RECORD_AUDIO` – Required for microphone access and lecture recording.
- `INTERNET` – Required for the initial Vosk model download and online AI summarization.

## Important Limitations

- This version targets English speech recognition using the lightweight US English Vosk model.
- Recognition accuracy may vary with Indian accents, background noise, and microphone quality.
- The initial model download requires an internet connection.
- Saved audio files are stored in app-specific storage and are removed if the application is uninstalled or its app data is cleared.
- AI summarization requires an internet connection and Firebase AI configuration.
- A successful Gradle build and physical-device test should be verified in Android Studio before treating the project as fully validated.

## Project Purpose

This project explores Android application development, continuous speech recognition, audio processing, and AI-assisted learning through an integrated lecture management application.

---

**LectureSummarizer – Record. Transcribe. Summarize. Learn.**