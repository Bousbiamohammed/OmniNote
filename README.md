# OmniNote

An Android notes app that mixes three ideas in one place: **Google Keep-style cards and checklists**, **Notion-style emoji and colored blocks**, and **Obsidian-style `[[wiki links]]`, backlinks and a graph of your notes**.

Notes are written in Markdown and stored on the device first. Signing in with Google adds optional cloud backup through Firebase.

> Status: early project. This page describes what the source code in this repository does. The app has not been tested here on every device, and no store release is promised by this page.

## What you can do

**Write notes in Markdown**
- Headings (`#`, `##`, `###`), bullet and numbered lists, `**bold**`, `*italic*`, `~~strikethrough~~`, `` `inline code` `` and fenced code blocks.
- Task lists with `- [ ]` and `- [x]`, quotes, callout blocks, tables, dividers and `[label](url)` links.
- An editor with a Markdown toolbar and a Preview tab.

**Link notes together**
- Type `[[Note title]]` to link to another note. A picker helps you choose the note.
- Open the backlinks panel in a note to see which notes link to it.
- Use `#tags` inside the text to group notes.

**Find and organize**
- Card grid on the home screen with pinned notes shown first.
- Pick a color and an emoji for each note.
- Archive and trash views, a "Today's Journal" shortcut, and tag and color filters.
- A search bar with suggestions and filters.

**See the connections**
- Graph View draws your notes as nodes and your `[[links]]` as edges, with pan, zoom and dragging nodes.
- You can search nodes, filter by tag, and hide notes that have no links.

**Track tasks**
- A To-Do screen with standalone tasks and tasks taken from checklists inside your notes.
- Tasks can have tags and can point to a note.

**Back up and sync**
- Export your vault as JSON and restore it from pasted JSON.
- Sign in with Google to sync notes to your own private Firestore collection (`users/{uid}/notes`).

## How it works

| Part | Technology |
| --- | --- |
| UI | Kotlin, Jetpack Compose, Material 3 |
| Local storage | Room database (notes, links, tasks) |
| Markdown | Own parser in `app/src/main/java/com/example/markdown` |
| Graph | Force-directed layout in `ui/graph/ForceSimulation.kt`, drawn on a Compose canvas |
| Cloud sync | Firebase Auth with Google sign-in, Cloud Firestore |

Everything you write is saved to the local database first, so the app is usable without an account.

## Build it yourself

You need Android Studio and a recent JDK.

1. Clone the repository.
2. Create your own Firebase project and add its `google-services.json` to `app/`. The file is not in this repo. Without it the app still compiles, but Google sign-in and cloud sync will not work.
3. Set the Firestore database ID in `app/src/main/res/values/firebase_applet_config.xml` and publish rules from `firestore.rules` to your own project.
4. Run the `app` module on a device or emulator (minSdk 24).

Release builds expect an upload keystore through the `KEYSTORE_PATH`, `STORE_PASSWORD` and `KEY_PASSWORD` environment variables. No keys or passwords are stored in this repository, and you should never commit yours.

The repo was generated with Google AI Studio and the project structure comes from Google's AI Studio repository template.

## Limitations

- Early stage: expect rough edges, and there is no guide for every feature yet.
- Cloud sync depends on your own Firebase setup and has not been verified against a live backend from this repository.
- Notes are plain Markdown, so there is no image or file attachment support described here.
- Data is only as safe as your device and Firebase configuration. Export a JSON backup regularly.

## Project layout

```
app/src/main/java/com/example/
  data/        Room entities, DAOs, repositories, Firestore sync
  markdown/    parser and renderer
  ui/          screens, components, graph view, view models
firestore.rules   security rules for the notes collection
```
