<p align="center"><img src="design/brand/nonquest-icon-256.png" width="112" alt="nonquest logo"></p>

<h1 align="center">nonquest</h1>

<p align="center">Discord quests on your Android phone. Pick quests, start the queue, and put your phone down.</p>

<p align="center">English | <a href="README.id.md">Indonesia</a></p>

<p align="center">
  <img src="docs/images/profile.webp" width="190" alt="A profile with its Orbs and open quests">
  <img src="docs/images/quests.webp" width="190" alt="Quest cards with the reward, the time, and the end date">
  <img src="docs/images/queue.webp" width="190" alt="The queue with a running quest and the next one">
  <img src="docs/images/claim.webp" width="190" alt="A finished quest that is ready to claim">
</p>

<p align="center"><sub>Real quests from Discord on 24 December 2026, shown with an example account. Game pictures belong to their publishers.</sub></p>

> [!WARNING]
> Discord discourages quest automation and may warn or restrict accounts. Use nonquest at your own risk.

> [!NOTE]
> Found a problem? Please [report it](https://github.com/nonceleste/nonquest/issues).

## What it does

- **Runs quests one after another** in real time, with a countdown in the notification. It goes on with the screen off when your phone allows it.
- **Looks like Discord.** Quests show the picture of the game, the reward, and the date they end.
- **Keeps profiles apart.** Each one signs in with its own Discord account. One is active at a time.
- **Shows only what Discord sends.** Quests, rewards, and Orbs come from the account itself.
- **Guides claims.** Claim opens Discord at that quest. You press the button and solve any captcha.
- **Has a safer way for game quests.** For those, nonquest tells Discord it is the desktop app, which Discord may punish. The app also shows how to finish them on a computer.
- **Updates itself** from GitHub releases, after checking the file and its signature.

| Quest type | On the phone |
|---|---|
| Watch | Runs in nonquest |
| Play | Runs in nonquest, with more account risk |
| Stream, activity | Built in, but not yet confirmed with a real quest |
| Console only | Join here, play on your Xbox or PlayStation |
| Achievement | Join here, play in the game |

## Install

1. Get the APK from [Releases](https://github.com/nonceleste/nonquest/releases). You need Android 8.0 or newer.
2. Open the file and allow the installation.
3. Open your profile in nonquest, tap **Sign in**, and sign in on Discord's own page.
4. When you start your first queue, allow nonquest to run in the background. Infinix, Xiaomi, OPPO, vivo, and similar phones also need autostart, or they stop the queue.

## Privacy

- You sign in on Discord's page. nonquest does not store your password or token. A token you paste goes straight to that page.
- Each profile keeps its Discord session on your phone, apart from the others.
- There is no nonquest server and no analytics. The app talks to Discord, and to GitHub for updates.

## Build

You need Android Studio with SDK 35 and Node.js 22 or newer.

```sh
node engine/build.js
node --test "engine/tests/*.test.js"
./gradlew testDebugUnitTest assembleDebug
```

Read the [architecture](docs/ARCHITECTURE.md) before changing something. All changes are listed in the [changelog](CHANGELOG.md).

## License

GPL-3.0 with attribution terms. You may use, study, change, and share nonquest, but you must keep the original credit, mark your changes, and share your source under the same license. See [NOTICE.md](NOTICE.md).

nonquest is not affiliated with or endorsed by Discord.
