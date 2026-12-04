# PaperSoft — Image to PDF Converter

PaperSoft is a native Android application developed in **Java** using **Android Studio**. It lets users select images, arrange their order, and combine them into a PDF document that can be opened or shared from the app.

> **Project scope:** This is a collaborative academic Android project. It demonstrates Android development, image handling, PDF generation, and document-sharing workflows; it is not presented as a production-ready release.

## Overview

PaperSoft provides a simple workflow for creating a PDF from photos or other images. Users can select multiple images, review and reorder them, choose an output filename, and generate a PDF with one page per selected image.

## Features

- **Multiple image selection** using Android's content picker
- **Image preview and management** with move-up, move-down, and delete controls
- **PDF generation** using Android's `PdfDocument` API, with images scaled to fit pages
- **Save as PDF** with a suggested filename and a destination chosen in Android’s document picker
- **Open generated PDFs** using an installed PDF viewer
- **Share generated PDFs** through Android's share sheet
- **Light, dark, and system-default theme options**, with the selected theme saved locally

## Technologies

- **Language:** Java
- **IDE:** Android Studio
- **UI:** Android XML layouts
- **Build:** Gradle with Kotlin DSL
- **Libraries / APIs:** AndroidX, Android `PdfDocument`, Activity Result APIs, the Storage Access Framework, AndroidX ViewModel, and `SharedPreferences`

## How it works

1. Launch PaperSoft and optionally enter a name for your PDF.
2. Tap **Select Images** to append one or more images. Cancelling keeps the current pages.
3. Use **Up**, **Down**, or **Delete** to arrange the selected images.
4. Tap **Generate PDF**, choose a destination, and confirm. The draft is locked while its pages are exported.
5. Use **Open PDF** or **Share PDF** to access or share the generated file.

## Project structure

```text
PaperSoft/
├── app/
│   ├── src/main/java/com/example/papersoft/MainActivity.java
│   ├── src/main/res/layout/activity_main.xml
│   ├── src/main/java/com/example/papersoft/PdfExportModel.java
│   ├── src/main/AndroidManifest.xml
│   └── build.gradle.kts
├── gradle/
├── build.gradle.kts
└── settings.gradle.kts
```

The activity handles pickers, previews, themes, and document actions. The ViewModel retains the ordered draft across configuration changes and writes a snapshot on a background thread. Open and Share use the last successfully closed export.

## Getting started

1. Clone this repository:
   ```bash
   git clone https://github.com/Arnav20072006/PaperSoft.git
   ```
2. Open the cloned project folder in **Android Studio**.
3. Allow Android Studio to sync the Gradle project and install any required SDK components.
4. Run the `app` configuration on an Android emulator or a connected device.

**Note:** A successful build and execution on every Android version has not been independently verified.

## Current limitations

- Maximum document size depends on device memory and page count. Images are sampled before decoding.
- A failed export identifies unreadable pages and requests deletion of the incomplete document. Some providers may decline deletion.

Run `gradlew.bat connectedDebugAndroidTest` with an emulator attached to exercise PDF rendering and the export workflow. The workflow instrumentation fixtures run on API 29 and later.

## Project status

**Academic project — initial portfolio version.** Core application code is available in this repository; further reliability and compatibility improvements are planned for future iterations.
