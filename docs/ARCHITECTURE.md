# Architecture

Kotlin, Jetpack Compose, and one Android module.

```text
nonquest/
├── app/src/main/
│   ├── kotlin/com/nonquest/app/
│   │   ├── accounts/    Profile list, its rules, and storage
│   │   ├── discord/     WebView session, page messages, trusted addresses
│   │   ├── quests/      Quest model, list rules, global quests, activity quests
│   │   ├── status/      Discord status: game, music, picture, and their sources
│   │   ├── update/      Release check, download, and APK checks
│   │   ├── notice/      Notifications and their layouts
│   │   ├── queue/       Queue rules, runner, storage, background service
│   │   ├── i18n/        English and Indonesian texts
│   │   ├── navigation/  Tabs and page routes
│   │   └── ui/          Theme, shared components, one package per screen
│   └── assets/          Built page scripts, never edited by hand, and the flags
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
- Quests run in real time. Only a video can run faster, by the speed the user picked, and it goes back to 1x when Discord refuses.
- Kotlin owns the queue. The engine runs one task at a time and reports results, so two queues can never run.
- Only `discord/` knows about the WebView. Only `engine/src` knows about Discord's internal modules.
- The bridge accepts messages from the main frame of `https://discord.com` only. Each message is typed and validated. Unknown messages are rejected.
- Each profile uses its own WebView profile, so cookies and storage never mix. A deleted profile is wiped at once, and its files go at the next start.
- The token stays inside the page and never crosses the bridge. A pasted token only goes in.
- Other sites open in the system browser.
- `GlobalQuestWatcher` reads the public list of discordquest.com without the token, cookies, or account data. When enabled, it refreshes when opened and checks every two hours in the background for new quests.
- `ActivityDesk` runs activity quests apart from the queue. It lives with the app, so a rebuilt screen does not stop the permission from being taken back.
- `StatusDesk` owns the Discord status. The user puts game, music, and nonquest in order, and the first one that has something shows.
- `MusicWatcher` needs notification access only because Android gives the media players to such apps. It never reads a notification.
- Screens receive state and send events. They hold no quest logic.
- Quest rules are plain functions with unit tests.
