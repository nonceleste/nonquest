<p align="center"><img src="design/brand/nonquest-icon-256.png" width="96" height="96" alt="nonquest logo"></p>

<h1 align="center">nonquest</h1>

<p align="center">Discord quests on your Android phone. Pick quests, start the queue, and put your phone down.</p>

<p align="center">
  <a href="https://github.com/nonceleste/nonquest/releases/latest"><img src="https://img.shields.io/github/v/release/nonceleste/nonquest?style=for-the-badge&amp;label=release&amp;color=3f46d6&amp;labelColor=12131a" alt="Latest release"></a>
  <a href="#install"><img src="https://img.shields.io/badge/Android-8.0%2B-3f46d6?style=for-the-badge&amp;labelColor=12131a&amp;logo=android&amp;logoColor=white" alt="Android 8.0 or newer"></a>
  <a href="https://discord.gg/aBjZRuzmFA"><img src="https://img.shields.io/badge/Discord-Join-3f46d6?style=for-the-badge&amp;labelColor=12131a&amp;logo=discord&amp;logoColor=white" alt="Join the Discord server"></a>
</p>

<p align="center">English | <a href="README.id.md">Indonesia</a></p>

## How it works

| Step | What happens |
|---|---|
| **1. Pick** | Open a profile to view only the quests, rewards, and Orbs Discord sends for that account. Pick one or several at once. |
| **2. Queue** | nonquest joins every picked quest first, handles Discord's join limit with a countdown, and runs them one by one — even with the screen off. |
| **3. Claim** | When rewards are ready, Claim opens Discord (or the built-in page, saved per profile) directly at the quest. You press Claim and solve any captcha yourself. |

<p align="center">
  <img src="docs/images/profile.webp" width="185" alt="A profile with its Orbs and open quests">
  <img src="docs/images/quests.webp" width="185" alt="Quest cards with the reward, the time, and the end date">
  <img src="docs/images/join.webp" width="185" alt="The steps join, run, and claim, with the quests that still have to be joined">
  <img src="docs/images/queue.webp" width="185" alt="The queue with a running quest, video speed, and the next ones">
</p>

<p align="center"><sub>Real quests from Discord on 26 December 2026, shown with an example account. Game pictures belong to their publishers.</sub></p>

## Before you use it

> [!WARNING]
> Discord does not allow quest automation. It sends the notice below to accounts with unusual quest activity, and may limit their quests if it keeps happening. This can happen with every quest type, including Watch quests. If you receive it, stop using nonquest. You use nonquest at your own risk.

<p align="center"><img src="docs/images/discord-notice.webp" width="640" alt="Quest Activity Notice from Discord: relying on scripts, tools, or other methods to fake Quest completion violates the Inauthentic Engagement policy, and Discord may limit Quest access if it keeps happening."></p>

<p align="center"><sub>A real notice from Discord. Read <a href="https://discord.com/safety/platform-manipulation-policy-explainer">Discord's policy</a>.</sub></p>

## More than a queue

<p align="center">
  <img src="docs/images/global.webp" width="195" alt="Global quests by country, showing what is on your account and what is view only">
  <img src="docs/images/status.webp" width="195" alt="Discord status settings with the order of game, music, and quests">
  <img src="docs/images/activity.webp" width="195" alt="The permission and risk dialog shown before an activity quest runs">
</p>

| Feature | Details |
|---|---|
| **Global quests** | Optional public catalog from `discordquest.com`, off by default and filtered by country. Quests outside your account are marked view only. |
| **Discord status** | Optional status showing your custom game, the game you play, the music you listen to (with album cover), or nonquest while quests run. Drag to choose which shows first. |
| **Video speed** | Watch quests run at `1x` by default, or `2x` / `4x` with higher account risk. Automatically falls back to `1x` if Discord rejects faster progress. |
| **Multi-profile** | Each profile keeps its own isolated Discord session on your device, one active at a time, with per-profile claim place preferences. |
| **Notifications** | Remaining time updates while a quest runs, completion alerts, join-limit reminders, new quest alerts, and warnings before a reward expires. |
| **Safer PC guide** | Play quests also show steps to complete them on a computer instead of mimicking the desktop app on your phone. |
| **Signed updates** | Checks GitHub releases and installs only after you confirm, verifying the APK and signing certificate first. |

## Quest support

| Quest type | On Android (nonquest) | Risk & notes |
|---|---|---|
| **Watch** | Runs in nonquest (`1x`, `2x`, or `4x`) | Lower risk at `1x`; higher at `2x` / `4x` (auto-fallback to `1x` if rejected) |
| **Play** | Runs in nonquest (real time) | Higher risk — reports as the desktop app; PC steps are also shown |
| **Stream** | Built in (real time) | Not yet confirmed with a real quest |
| **Activity** | Runs on demand after consent dialog | Higher risk — temporary permission revoked afterwards; not yet confirmed with a real quest |
| **Console only** | Join in nonquest, play on Xbox or PlayStation | Discord rejects console progress from a phone |
| **Achievement** | Join in nonquest, play in the game | Completed manually in the game |

## Install

Requires **Android 8.0 (API 26)** or newer.

1. Download the latest APK from [Releases](https://github.com/nonceleste/nonquest/releases).
2. Open the APK and allow installation from your browser or file manager.
3. Open a profile in nonquest, tap **Sign in**, and sign in on Discord's own page.
4. When starting your first queue, allow notifications and unrestricted background activity. Both can be changed later under **More > Quests**.

> [!TIP]
> On Infinix, Xiaomi, OPPO, vivo, and similar phones, also enable **Autostart** for nonquest so the system does not stop a running queue with the screen off.

## Privacy

- **Credentials stay with Discord.** You sign in on Discord's own page. nonquest never stores your password or token; a pasted token goes straight to Discord's page.
- **Isolated profiles.** Each profile keeps its own local WebView session on your phone, apart from the others.
- **No nonquest server or analytics.** By default the app only talks to Discord and checks GitHub for updates. Optional features contact only the services below:

| Optional feature | Service contacted | Data sent |
|---|---|---|
| Global quests | `discordquest.com` | Only the request itself (checked every 2 hours when enabled) — no account data and no country |
| Activity quests | Activity server on `discordsays.com` | Authorization code for a temporary account permission and the finished achievement; permission is revoked afterwards (with a warning if revocation fails) |
| Music in Discord status | Apple (iTunes catalog) | Song title and artist, to fetch the album cover |
| Game search / game status | Google Play, Apple, or Microsoft | Search query, installed game package name, or Xbox product ID (plus device region for Apple) to fetch its title and artwork |
| Custom status picture | `catbox.moe` (public image host) | That image file, because Discord only displays public image URLs |

## Build

Requires **Android Studio (SDK 35)** and **Node.js 22+**.

```sh
node engine/build.js
node --test "engine/tests/*.test.js"
./gradlew testDebugUnitTest assembleDebug
```

See [CHANGELOG.md](CHANGELOG.md) for release history and [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for how the app is structured.

## Contributors

Thanks to everyone who helps build and improve nonquest.

<p>
  <a href="https://github.com/nonceleste/nonquest/graphs/contributors">
    <img src="https://contrib.rocks/image?repo=nonceleste/nonquest" alt="Contributors to nonquest">
  </a>
</p>

| Want to help? | Where to go |
|---|---|
| Report a bug or request a feature | [GitHub Issues](https://github.com/nonceleste/nonquest/issues) |
| Ask questions or join the community | [nonquest Discord server](https://discord.gg/aBjZRuzmFA) |
| Send code or translations | [CONTRIBUTING.md](CONTRIBUTING.md) & [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md) |
| Report a security issue privately | [SECURITY.md](SECURITY.md) |

## License

Licensed under **GPL-3.0 with attribution terms** ([LICENSE](LICENSE), [NOTICE.md](NOTICE.md)). You may use, study, modify, and share nonquest. If you distribute it or a modified version, you must keep the original credit, mark your changes, and make the source available under the same license.

nonquest is not affiliated with or endorsed by Discord.
