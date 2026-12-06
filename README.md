# PaperSoft — Image to PDF

Turn photos into a single PDF on Android. Pick images, arrange the numbered pages, then choose where to save the document. Each image becomes one page. You can open the result in a PDF viewer or share it from the editor.

**[Download the Android demo](https://github.com/Arnav20072006/PaperSoft/releases/tag/v1.0.0-demo)** · **[Watch the screen recording (MP4)](https://raw.githubusercontent.com/Arnav20072006/PaperSoft/v1.0.0-demo/docs/media/papersoft-demo.mp4)** · [Developer guide](docs/development.md)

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

## Build and testing

PaperSoft uses Java and XML. GitHub Actions builds the app and runs PDF regression tests on Android API 24 and 37. The [developer guide](docs/development.md) covers setup, test commands, device verification, and the export benchmark.
