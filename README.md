<p align="center"><img src="design/brand/nonquest-icon-256.png" width="112" alt="nonquest logo"></p>

<h1 align="center">nonquest</h1>

<p align="center">Discord quests on your Android phone. Pick quests, start the queue, and put your phone down.</p>

<p align="center">English | <a href="README.id.md">Indonesia</a></p>

<p align="center">
  <img src="docs/images/profile.webp" width="190" alt="A profile with its Orbs and open quests">
  <img src="docs/images/quests.webp" width="190" alt="Quest cards with the reward, the time, and the end date">
  <img src="docs/images/join.webp" width="190" alt="The steps join, run, and claim, with the quests that still have to be joined">
  <img src="docs/images/queue.webp" width="190" alt="The queue with a running quest and the next ones">
</p>

<p align="center"><sub>Real quests from Discord on 24 December 2026, shown with an example account. Game pictures belong to their publishers.</sub></p>

> [!WARNING]
> Discord does not allow quest automation. It sends the notice below to accounts with unusual quest activity, and may limit their quests if it keeps happening. This can happen with every quest type, also with Watch quests. If you get it, stop using nonquest. You use nonquest at your own risk.

<p align="center"><img src="docs/images/discord-notice.webp" width="640" alt="Quest Activity Notice from Discord: relying on scripts, tools, or other methods to fake Quest completion violates the Inauthentic Engagement policy, and Discord may limit Quest access if it keeps happening."></p>

<p align="center"><sub>A real notice from Discord. Read <a href="https://discord.com/safety/platform-manipulation-policy-explainer">Discord's policy</a>.</sub></p>

> [!NOTE]
> Found a problem? Please [report it](https://github.com/nonceleste/nonquest/issues).

## What it does

- **Joins first, then runs.** nonquest joins every quest you picked, then runs them one after another in real time. It goes on with the screen off when your phone allows it.
- **Waits out Discord's join limit.** Joined quests keep running. The others wait, with the time until you can join again. With nonquest open they go on by themselves, otherwise a notification brings you back.
- **Notifies you** with a countdown while a quest runs, when quests finish, and before a reward expires.
- **Looks like Discord.** Quests show the picture of the game, the reward, and the date they end.
- **Keeps profiles apart.** Each one signs in with its own Discord account. One is active at a time.
- **Shows only what Discord sends.** Quests, rewards, and Orbs come from the account itself.
- **Guides claims.** Claim opens Discord at that quest. You press the button and solve any captcha.
- **Has a safer way for game quests.** For those, nonquest tells Discord it is the desktop app, which Discord may punish. The app also shows how to finish them on a computer.
- **Shows a Discord status** if you turn it on: your own game, the game you play, or nonquest while quests run. nonquest asks first, because everyone who sees your profile sees it, and Discord does not officially support it.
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
4. When you start your first queue, allow notifications and let nonquest run in the background. You can change both later under More, Quests. Infinix, Xiaomi, OPPO, vivo, and similar phones also need autostart, or they stop the queue.

## Privacy

- You sign in on Discord's page. nonquest does not store your password or token. A token you paste goes straight to that page.
- Each profile keeps its Discord session on your phone, apart from the others.
- There is no nonquest server and no analytics. The app talks to Discord, and to GitHub for updates. A status picture you choose yourself goes to a public image host, because Discord only shows pictures from the internet.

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
