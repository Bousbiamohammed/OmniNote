# OmniNote

An Android notes app that mixes Keep-style cards and checklists, Notion-style emoji and colours, and Obsidian-style `[[wiki links]]`, backlinks and a graph of your notes. Notes live on the phone first. The app works without an account.

> Status: experimental. This page describes what the source in this repository does. Debug builds are produced by CI and run next to any other OmniNote install under the name "OmniNote Exp". No store release is promised here. Cloud backup has not been verified on a real phone.

## Screenshots

Real captures from the Android emulator (320x640, API 34 image, from the emulator-screenshots job) in the CI run for this branch (run 46352876679, build 0203a22). They are PNG screenshots of the app wrapped in SVG files so they could be committed from the web editor; the pixels are unedited. Notes shown are the demo notes the app creates on a fresh install, not personal data. This is one small emulator, not a real phone.

| Screen | Where it comes from |
| --- | --- |
| ![Create menu](docs/screenshots/create-menu.svg) Create menu | Showcase step on a fresh install with demo notes. |
| ![Sample drawing](docs/screenshots/sample-drawing.svg) Sample drawing (demo note) | Showcase step, fresh install. Earlier builds drew this blank; this build shows the smiley and sun. |
| ![Typewriter writing mode](docs/screenshots/typewriter.svg) Typewriter writing mode | Showcase step, a demo letter. Our own design, not a copy of any particular app. |
| ![Settings](docs/screenshots/settings.svg) Settings, not signed in | Automated QA flow step on a fresh install. Shows that cloud sync covers notes only. |

Not shown or proven here: handwriting on a real phone, Graph View label layout (labels can still cover neighbouring icons), Arabic keyboard input, and cloud backup on a real device.

## What it does

- Markdown notes with a toolbar and a Preview tab, `[[links]]`, backlinks, `#tags`, colours, emoji, pin, archive, trash (optional auto-delete after 30 days, off by default).
- Home cards with previews and a To-do screen. Per-note Task Progress (done of total, percent) passed the emulator walkthrough.
- Graph View of notes and links with pan, zoom and a Center View button. Label layout on small screens is still being improved.
- Drawings and mind maps, shown on Home next to your notes.
- Typewriter writing mode with a machine view, paper options and a lamp.
- Create menu with Note, To-do list, Drawing, Mind map, Typewriter, Templates and Today's note.
- Demo notes on a fresh install only (a sample drawing, a sample mind map, a "My day" checklist). Existing installs are never seeded.
- Import from files (`.json`, Google Keep Takeout, `.enex`, `.md`, `.txt`). Your original files are not changed.
- App language is chosen per device and is not part of backups.

## Backup and cloud: what is covered

| Data | Cloud sync (signed in with Google, you turn it on) | Backup file |
| --- | --- | --- |
| Notes | Yes | Yes |
| Tasks | No, stay on this phone | Yes |
| Drawings and mind maps | No, stay on this phone | Yes |
| Pen annotations on a note | No, stay on this phone | Yes (stored by note, restored only for notes the restore adds) |

- The backup file is a JSON file you export and restore yourself. Restoring merges: it adds what is missing and never overwrites notes already on the phone.
- Cloud sync stores notes in this app's own cloud space for your Google account. It is not Google Drive. It never deletes a note on your phone because the cloud copy is missing, and a permanent delete elsewhere moves a note to Trash here instead of deleting it.
- Restore writes to two local databases (notes, and drawings plus annotations) and is not one atomic step. If the app is killed in the middle of a restore, some notes can be restored without their annotations. Restoring again does not add annotations to notes that are already on the phone, so those notes can stay without their pen annotations. Builds from this one on record the notes in a journal and re-attach missing annotations after an interrupted restore, at the next restore and at app start; this is tested in CI with simulated interruptions only. Restores interrupted by older builds are not repaired, and the app shows no status notice about recovery yet.
- Sign in with Outlook / Microsoft is not available (the button is disabled).
- Status of verification: unit tests, on-device instrumented tests (backup file write, read back, restore) and an emulator walkthrough run in CI. In the latest run (46352876679) the walkthrough had 96 steps pass, 0 fail and 1 unverified (typing Arabic text, which the emulator could not do). Per-note Task Progress (0 of 5, then 1 of 5 after ticking a task) passed in that walkthrough. A real-phone sign-in and backup test has not been done.

## Download the tested debug build

The debug APK built by CI for this branch is the artifact `omninote-debug-apk` in the Artifacts section of [run 46352876679](https://github.com/Bousbiamohammed/OmniNote/actions/runs/46352876679). Downloading Actions artifacts needs a signed-in GitHub account. The download is a zip: unzip it, then install the APK. It installs as "OmniNote Exp" next to other installs. It moves the Exp notes database to a newer version, so older Exp builds may not open that data afterwards. It is an experimental build, not a store release.

## How it is built

| Part | Technology |
| --- | --- |
| UI | Kotlin, Jetpack Compose, Material 3 |
| Local storage | Room (notes, links, tasks) plus a second Room file for drawings and mind maps |
| Markdown | Own parser in `app/src/main/java/com/example/markdown` |
| Graph | Force-directed layout, drawn on a Compose canvas |
| Cloud | Firebase Auth (Google) and Cloud Firestore |

## Build it yourself

1. Clone the repository and open it in Android Studio with a recent JDK.
2. Create your own Firebase project and add its `google-services.json` to `app/` (not in this repo). Without it the app compiles, but sign-in and cloud sync do not work.
3. Set the Firestore database ID in `app/src/main/res/values/firebase_applet_config.xml` and publish `firestore.rules` to your own project.
4. Run the `app` module (minSdk 23, Android 6.0 and newer). Debug builds use the package suffix `.exp`.

No keystore or `google-services.json` file name is in the tracked file list or in the history of file names (checked on 30 Nov 2026). This does not prove that no secret sits inside other files. The Firestore database ID is in a tracked config file. Never commit your own keys.

## Limitations

- Experimental: expect rough edges.
- Cloud sync depends on your own Firebase setup.
- Notes are Markdown text: no image or file attachments.
- Data is only as safe as your device and your own Firebase setup. Export a backup file regularly.

The repo was generated with Google AI Studio.
