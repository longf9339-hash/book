# LeafBooks · 书页

An independent, offline Android ebook reader inspired by the simplicity of Apple Books. No Apple assets, affiliation, account, analytics, or Internet permission.

## v0.1.0
- Bookshelf and recently read books, search, local file import, and deletion.
- EPUB (DRM-free, text chapters in spine order), PDF (page rendering), TXT (UTF-8).
- Three reading themes, text size, chapter/page navigation, and saved reading position.
- Native Java Android UI without third-party runtime libraries. Android 8.0+.

## APK
Open [Actions](https://github.com/longf9339-hash/book/actions), select a successful **Build APK** run, and download the **LeafBooks-0.1.0-APK** artifact. Extract the ZIP and install the APK. GitHub sign-in may be required.

## Build locally
Install JDK 17, Android SDK platform 35, build-tools 35.0.0, and Gradle 8.9. Configure ANDROID_HOME or local.properties. Run `gradle :app:assembleDebug`. The output is app/build/outputs/apk/debug/app-debug.apk.

## Current limitations
The initial EPUB renderer displays text, not rich layout or illustrations; no DRM, annotations, full-text search, cloud sync or store. TXT expects UTF-8. PDF uses Android PdfRenderer, one page at a time. Imported books are copied into private local storage. Debug signing is not intended for stable upgrades across CI runners; use a persistent private release key before public distribution.

MIT License.
