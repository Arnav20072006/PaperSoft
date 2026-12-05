# PaperSoft — Image to PDF

Turn photos into a single PDF on Android. Pick images, arrange the numbered pages, then choose where to save the document. Each image becomes one page. You can open the result in a PDF viewer or share it from the editor.

**[Download the Android demo](https://github.com/Arnav20072006/PaperSoft/releases/tag/v1.0.0-demo)** · **[Watch the screen recording (MP4)](https://raw.githubusercontent.com/Arnav20072006/PaperSoft/v1.0.0-demo/docs/media/papersoft-demo.mp4)** · [Build and run the tests](#build-and-test-from-a-fresh-checkout)

| Light editor | Dark editor | Export opened in Drive |
| :---: | :---: | :---: |
| <img src="docs/media/editor-light.png" width="220" alt="Two numbered landscape pages with move and delete buttons"> | <img src="docs/media/editor-dark.png" width="220" alt="The same ordered draft and filename in the dark editor"> | <img src="docs/media/exported-pdf.png" width="220" alt="The first landscape page of Field Notes.pdf rendered in Drive"> |

## Try the demo

On Android 7.0 (API 24) or later, download `PaperSoft-1.0-demo.apk` from the release and open it to install. If Android asks, allow installation from the app you used to download it. With a connected test device, you can also run `adb install -r PaperSoft-1.0-demo.apk`. This is a debug-signed portfolio build. An existing PaperSoft install signed with a different key requires a separate device or removal of the old install, which clears its local app data.

To reproduce the recording, select two images, move the first page down, tap **Generate PDF**, and save. Tap **Open PDF** and check that the second image you selected appears first.

## Engineering contributions

PaperSoft began as a collaborative academic project. Arnav Chauhan’s subsequent contributions include:

- [Reliable export](https://github.com/Arnav20072006/PaperSoft/pull/1). The editor retains the draft through rotation. A background worker exports a fixed page order, samples large images before decoding, and makes the PDF available to other apps after the file closes successfully.
- [Build and verification](https://github.com/Arnav20072006/PaperSoft/pull/2). GitHub Actions builds the app and exercises PDF regressions on the minimum and target Android versions. A rendering test reopens the file and checks the page content and order.
- [Editor and photo orientation](https://github.com/Arnav20072006/PaperSoft/pull/3). The scrolling list recycles previews, gives each move and delete control a page-specific label, and uses the same orientation handling for thumbnails and exported pages.

## Features

- **Multiple image selection** using Android's content picker
- **Numbered page previews** with accessible move and delete controls, and camera-photo orientation correction
- **PDF generation** using Android's `PdfDocument` API, with upright images scaled to fit pages and visible export progress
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

The activity handles pickers, themes, and document actions. A recycled page list loads sampled thumbnails on demand. Previews and PDF pages use the same orientation-aware decoder. The ViewModel retains the ordered draft across configuration changes and writes a snapshot on a background thread. Open and Share use the last successfully closed export.

## Build and test from a fresh checkout

Use a 64-bit JDK 25 (Eclipse Temurin in CI) and put the Android SDK command-line tools, platform-tools, and emulator on your path. Set `JAVA_HOME` and `ANDROID_HOME`. The Gradle wrapper pins Gradle 9.6.0, and the app compiles against Android SDK 37, targets API 37, and supports API 24 and later.

```bash
git clone https://github.com/Arnav20072006/PaperSoft.git
cd PaperSoft
sdkmanager --licenses
sdkmanager "platforms;android-37.0" "build-tools;36.0.0" "platform-tools" emulator \
  "system-images;android-24;google_apis;x86_64" \
  "system-images;android-37.0;google_apis_playstore;x86_64"
./gradlew --no-daemon --continue :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

On Windows, use `sdkmanager.bat` and `.\gradlew.bat` in PowerShell. Use a single connected emulator when comparing API levels. Create one AVD per image in Android Studio Device Manager, or use the commands below. Start the other AVD after shutting down the first.

```bash
echo no | avdmanager create avd --name papersoft24 --package "system-images;android-24;google_apis;x86_64"
echo no | avdmanager create avd --name papersoft37 --package "system-images;android-37.0;google_apis_playstore;x86_64"
emulator -avd papersoft24
# In another terminal after the emulator has booted
adb shell getprop ro.build.version.sdk
./gradlew --no-daemon :app:assembleDebug :app:assembleDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -r -e notClass com.example.papersoft.PdfExportBenchmark com.example.papersoft.test/androidx.test.runner.AndroidJUnitRunner
```

The debug APK is at `app/build/outputs/apk/debug/app-debug.apk`. JVM XML results are under `app/build/test-results/testDebugUnitTest/`, lint reports are `app/build/reports/lint-results-debug.*`, and on-device results print to the terminal. The Actions job saves the instrumentation output as `android-test-results.txt`. GitHub Actions runs build, JVM tests, and lint on pull requests and pushes to `main`, with emulator jobs for both API levels. The workflow uploads reports and emulator logs even when checks fail.

## Device verification

The debug build and all three JVM tests passed on Windows with Android Studio’s JDK 25. Android lint passed with **0 errors and 30 warnings**. The workflow passed local `actionlint` validation. Direct Android instrumentation passed on both emulators. The local Gradle connected-test task reported a failure exit despite producing XML with zero failed test cases after excluding the benchmark. The workflow uses the verified ADB instrumentation command and checks its pass summary and PDF test name. See [Android verification runs](https://github.com/Arnav20072006/PaperSoft/actions/workflows/android.yml) for hosted results.

| API and emulator | PDF instrumentation | Native picker, reorder, and save | External Open | Share to a receiving app |
| --- | --- | --- | --- | --- |
| 24, `PaperSoft24` Android 7.0 Google APIs x86_64 | Rendered PDF regression passed. The two workflow tests require API 29 and were skipped. | Passed. Selected two PNGs, reordered them, and saved to Downloads. Repeating the move and export reversed the rendered order. | Passed. Drive PDF Viewer displayed both pages. | Passed. The separate PaperSoft PDF Test Receiver rendered blue then red, then red then blue after the second move. |
| 37, `PaperSoft37` Medium Phone Android 17 Google Play x86_64 | All three regression tests passed. | Passed. Selected two PNGs, moved the second page up, and saved through Android’s document picker. | Passed. Drive PDF Viewer opened the saved PDF. | Passed. PaperSoft PDF Test Receiver in the separate test APK read the content URI and rendered red then blue. |

### Repeat the native Open and Share checks

Build and install both APKs on one emulator. The test APK exposes **PaperSoft PDF Test Receiver** as an external viewer and as a share target. It opens each received URI with `PdfRenderer`, displays the rendered pages, and logs the page count and center pixel colors.

```bash
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am start -n com.example.papersoft/.MainActivity
```

Create two solid 320 × 480 PNGs, one red (`#FF0000`) and one blue (`#0000FF`). The following PowerShell commands generate them and make them visible to the system picker.

```powershell
Add-Type -AssemblyName System.Drawing
adb shell mkdir -p /sdcard/Pictures
foreach ($color in 'Red', 'Blue') {
    $name = "papersoft-$($color.ToLowerInvariant()).png"
    $bitmap = [Drawing.Bitmap]::new(320, 480)
    $graphics = [Drawing.Graphics]::FromImage($bitmap)
    $graphics.Clear([Drawing.Color]::FromName($color))
    $bitmap.Save((Join-Path (Get-Location) $name).ToString(), [Drawing.Imaging.ImageFormat]::Png)
    $graphics.Dispose()
    $bitmap.Dispose()
    adb push $name "/sdcard/Pictures/$name"
    adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file:///sdcard/Pictures/$name"
}
```

Put blue first and red second in PaperSoft, then move red up. Save it in Downloads, open it in the external viewer, return to PaperSoft, and share it to **PaperSoft PDF Test Receiver**. Run `adb logcat -d -s PaperSoftReceiver:I '*:S'` and look for `android.intent.action.SEND rendered 2 pages` followed by red and blue center pixels. The API 37 image returned `#FF0000 #0000FF`. The API 24 renderer returned `#FE0000 #0000FE` for the same color order. When the test viewer handles Open, it emits the same page count and colors with `android.intent.action.VIEW`.

### Check the compact editor

On the API 37 emulator, use a viewport around 340 dp wide and set font size to 200%. With TalkBack enabled, select two photos, move the second page up, delete a page, and save. Check that the reorder and delete controls announce their page numbers and that the draft survives a theme change. The Phase 3 orientation tests verify a mirrored thumbnail and a rendered PDF page from a rotated JPEG fixture.

## PDF export benchmark

The recorded timings below are the Phase 2 baseline.

The opt-in instrumentation benchmark generates eight deterministic 4,000 × 3,000 JPEGs at quality 90. Each has a different RGB pattern defined in `PdfExportBenchmark.createPhotos()`. Run it with both debug APKs installed using the commands above and close other emulators. The regression command excludes this opt-in class.

```bash
adb logcat -c
adb shell am instrument -w -e benchmark true \
  -e class com.example.papersoft.PdfExportBenchmark \
  com.example.papersoft.test/androidx.test.runner.AndroidJUnitRunner
adb logcat -d -s PaperSoftBenchmark:I '*:S'
```

The benchmark passes a preselected app-cache destination to the production writer on the instrumentation thread. The clock starts at writer entry after destination selection and stops after the output stream and PDF document close. It excludes picker interaction, worker queue time, fixture generation, and PDF verification. Each output is reopened to confirm eight pages. Run 0 warms up the process and is excluded from the median.

Measured on `PaperSoft37`, a Medium Phone x86_64 emulator running Android 17 (API 37), Google Play image revision 7, on Android Emulator 37.2.12 for Windows. The AVD had 6 virtual cores and 2 GiB of RAM. The benchmark used the debug app.

| Run | Export time | Peak sampled process PSS | Samples |
| --- | ---: | ---: | ---: |
| 0 (warm-up) | 2,465 ms | 153,917 KiB | 99 |
| 1 | 1,867 ms | 162,060 KiB | 75 |
| 2 | 1,699 ms | 158,976 KiB | 68 |
| 3 | 1,790 ms | 158,956 KiB | 72 |

**Measured median: 1,790 ms. Highest measured peak: 162,060 KiB (158.3 MiB).** The app samples its total process PSS with Android’s `Debug.getPss()` approximately every 25 ms. Sampling can miss shorter peaks. PSS includes the test runner and allocations still present in the app process, while the app-cache destination excludes storage-provider and cloud latency.

## Current limitations

- Maximum document size depends on device memory and page count. Images are sampled before decoding.
- A failed export identifies unreadable pages and requests deletion of the incomplete document. Some providers may decline deletion.
