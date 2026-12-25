# Architecture

Kotlin, Jetpack Compose, and one Android module.

```text
nonquest/
├── app/src/main/
│   ├── kotlin/com/nonquest/app/
│   │   ├── accounts/    Profile list, its rules, and storage
│   │   ├── discord/     WebView session, page messages, trusted addresses
│   │   ├── quests/      Quest model and list rules
│   │   ├── update/      Release check, download, and APK checks
│   │   ├── notice/      Notifications and their layouts
│   │   ├── queue/       Queue rules, runner, storage, background service
│   │   ├── i18n/        English and Indonesian texts
│   │   ├── navigation/  Tabs and page routes
│   │   └── ui/          Theme, shared components, one package per screen
│   └── assets/          Built engine script, never edited by hand
├── engine/
│   ├── src/             Page script: Discord access and quest data
│   ├── tests/           Node tests
│   └── build.js         Writes the script into app assets
├── design/brand/        Logo images
└── docs/                Architecture and screenshots
```

## Data flow

```mermaid
flowchart LR
  UI["Compose screens"] -->|commands| Queue["Queue state"]
  Queue -->|typed messages| Bridge["Page bridge"]
  Bridge --> Engine["Engine script in Discord page"]
  Engine -->|quests, progress, errors| Bridge
  Bridge --> Queue
  Queue --> UI
  Queue --> Service["Foreground service and notification"]
```

## Rules

- The queue joins every quest before it runs one. A quest that Discord has not accepted never counts as running or next.
- Kotlin owns the queue. The engine runs one task at a time and reports results, so two queues can never run.
- Only `discord/` knows about the WebView. Only `engine/src` knows about Discord's internal modules.
- The bridge accepts messages from the main frame of `https://discord.com` only. Each message is typed and validated. Unknown messages are rejected.
- Each profile uses its own WebView profile, so cookies and storage never mix. A deleted profile is wiped at once, and its files go at the next start.
- The token stays inside the page and never crosses the bridge. A pasted token only goes in.
- Other sites open in the system browser.
- Screens receive state and send events. They hold no quest logic.
- Quest rules are plain functions with unit tests.
