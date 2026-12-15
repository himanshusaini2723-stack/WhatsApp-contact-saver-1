# WhatsApp Contact Saver (Android)

A small native Android app project. It reads a WhatsApp **Export Chat `.txt`** file selected by the user, extracts phone-like numbers, skips numbers already present in the phone's Contacts, and saves new numbers directly as `H1`, `H2`, `H3`… using the first available H-number.

## Build the APK
1. Install Android Studio (current stable) on a computer.
2. Open this `WhatsAppContactSaver` folder in Android Studio.
3. Allow Gradle sync and install Android SDK Platform 35 if prompted.
4. Choose **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
5. Android Studio creates the APK under `app/build/outputs/apk/debug/app-debug.apk`.
6. Transfer the APK to the Android phone and install it. Android may ask you to allow installation from that source.

## Use
1. Open the app and allow Contacts access.
2. Tap **WhatsApp TXT फाइल चुनें** and choose the exported chat `.txt` file.
3. Check the preview and duplicate count.
4. Tap **सभी नए नंबर Contacts में सेव करें**.

## Notes
- All parsing happens locally on the phone; the app has no internet permission and uploads no data.
- Phone number extraction is heuristic. Review the preview before saving. The current extractor accepts 10–15 digit phone-like sequences and treats an Indian `+91` prefix as equivalent to the corresponding 10-digit number for duplicate checks.
- H numbering uses the lowest available positive number (for example, if H1 and H3 exist but H2 is missing, the next contact will be H2).
- This starter project is source code, not a prebuilt APK. Build it with Android Studio as described above.
