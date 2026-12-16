# Folio 3.1.1

[Русский](README.md)

<img src="docs/v31/light.png" width="260"> <img src="docs/v31/dark.png" width="260">

Offline Android 7+ utility for batch image conversion (JPEG, PNG, WebP), creating PDFs from photos, merging, splitting, reordering and rotating PDF pages, rendering pages as images, MP4 and M4A export and ZIP creation from multiple files.

Share photos from your gallery to Create PDF. Review the order, then create the document or create and share. Results go to Downloads/File Converter on Android 10+. Choose a folder first on older systems. The app has no internet permission. External document providers can use their own network access.

## Install and build

Open the universal APK on Android. Updates require the same signing certificate. For development, open this folder in Android Studio with JDK 21 and SDK 36. Run `gradlew.bat assembleDebug testDebugUnitTest lintDebug` on Windows. The installable test build is in `app/build/outputs/apk/debug/`. Release builds need signing.

## Limits

Up to 200 pages or files, 100 MiB per photo or PDF and 512 MiB batch checks. Animated images are unsupported. Video depends on device codecs. Software fallback is limited to 60 seconds.

[Third-party licences](docs/LIBRARIES.md)
