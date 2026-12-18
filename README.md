# Reddit Deep Dive (Android)

An AI-powered Reddit research agent built with **Kotlin**, **Jetpack Compose**, **Material Design 3**, and **Firebase AI Logic** (`gemini-4-hydrogen` with automatic `gemini-3.5-flash-lite` failover).

## Features

- **Autonomous Reddit Research Loop**: Uses Gemini function calling (`discover_subreddits`, `search_reddit`, `browse_subreddit`, `fetch_thread_comments`) against Reddit's public JSON endpoints to discover relevant subreddits, harvest top-all-time and recent threads, and read nested comment discussions.
- **Structured Findings & Permalinks**: Streams Markdown briefings with thematic sections, notable quotes, comparison tables, clickable Reddit permalinks, and one-tap follow-up directions.
- **Multi-Turn Session Persistence**: Saves research sessions and excavated sources locally on device, with full conversation memory across follow-up questions.
- **Thread & Source Inspector**: Browse discovered subreddits and harvested threads, read full post bodies and comment trees in-app, or export findings as Markdown.
- **Adaptive Layout**: Supports compact phones (drawer + bottom sheets) and expanded tablet/foldable screens (persistent sessions rail, workspace, and sources pane).

## Setup

1. Ensure Firebase AI Logic is provisioned (`app/google-services.json` and `app/src/main/res/values/firebase_applet_config.xml`).
2. Build and run with Android Gradle (`./gradlew assembleDebug`).
