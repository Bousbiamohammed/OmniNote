# OmniNote

An Android notes app that mixes Keep-style cards and checklists, Notion-style emoji and colours, and Obsidian-style `[[wiki links]]`, backlinks and a graph of your notes. Notes live on the phone first. The app works without an account.

> Status: experimental. This page describes what the source in this repository does. Debug builds are produced by CI and run next to any other OmniNote install under the name "OmniNote Exp". No store release is promised here. Cloud backup has not been verified on a real phone.

## Screenshots

Real emulator captures of this branch (home, create menu, typewriter machine view, drawing, settings, templates) exist from CI runs. They are not in the repository yet, so this page has no images for now. Not shown or proven yet in this build: per-note Task Progress on a device walkthrough beyond the CI check, handwriting on notes, and the Graph View label layout. The typewriter view is our own design, not a copy of any particular app.

## What it does

- Markdown notes with a toolbar and a Preview tab, `[[links]]`, backlinks, `#tags`, colours, emoji, pin, archive, trash (optional auto-delete after 30 days, off by default).
- Home cards with previews and a To-do screen. Per-note Task Progress (done of total, percent) is in the code and still being verified.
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
- Restore writes to two local databases (notes, and drawings plus annotations) and is not one atomic step. If the app is killed in the middle of a restore, some notes can be restored without their annotations. Restoring again does not add annotations to notes that are already on the phone, so those notes can stay without their pen annotations. There is no repair step in the app for this yet.
- Sign in with Outlook / Microsoft is not available (the button is disabled).
- Status of verification: unit tests, on-device instrumented tests (backup file write, read back, restore) and an emulator walkthrough run in CI. The walkthrough is not fully green on this branch yet. A real-phone sign-in and backup test has not been done.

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

The tracked files contain no keystore, password or `google-services.json` (checked against the tracked file list and the history of this repository's file names on 30 Nov 2026). The Firestore database ID is in a tracked config file. Never commit your own keys.

## Limitations

- Experimental: expect rough edges.
- Cloud sync depends on your own Firebase setup.
- Notes are Markdown text: no image or file attachments.
- Data is only as safe as your device and your own Firebase setup. Export a backup file regularly.

The repo was generated with Google AI Studio.
