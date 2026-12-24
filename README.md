<p align="center"><img src="design/brand/nonquest-icon-256.png" width="112" alt="nonquest logo"></p>

<h1 align="center">nonquest</h1>

<p align="center">Discord quests on your Android phone. Pick quests, start the queue, and put your phone down.</p>

<p align="center">English | <a href="README.id.md">Indonesia</a></p>

<p align="center">
  <img src="docs/images/profiles.webp" width="190" alt="A list of three profiles, each with its own quests">
  <img src="docs/images/quests.webp" width="190" alt="One open profile with quests ready to claim and quests to run">
  <img src="docs/images/queue.webp" width="190" alt="The queue with one running quest and two waiting">
  <img src="docs/images/pc.webp" width="190" alt="Steps for finishing a game quest on a computer">
</p>

<p align="center"><sub>The screenshots use invented accounts and games.</sub></p>

> [!WARNING]
> Discord discourages quest automation and may warn or restrict accounts. Use nonquest at your own risk.

> [!NOTE]
> This is version 0.0.1 beta. Expect bugs, and please [report them](https://github.com/nonceleste/nonquest/issues).

## What it does

- **Runs Watch quests** one after another in real time, also with the screen off.
- **Keeps profiles apart.** Each one signs in with its own Discord account. One is active at a time.
- **Shows only what Discord sends.** Quests, rewards, and Orbs come from the account itself.
- **Guides claims.** Claim opens Discord at that quest. You press the button and solve any captcha.
- **Helps with game quests.** Discord counts them only on a computer, so nonquest lets you join and shows the steps.
- **Updates itself** from GitHub releases, after checking the file and its signature.

| Quest type | On the phone |
|---|---|
| Watch | Runs in nonquest |
| Play, Stream | Join here, play on a computer |
| Console, achievement | Join here, play in the game |

## Install

1. Get the APK from [Releases](https://github.com/nonceleste/nonquest/releases). You need Android 8.0 or newer.
2. Open the file and allow the installation.
3. Open your profile in nonquest, tap **Sign in**, and sign in on Discord's own page.

## Privacy

- You sign in on Discord's page. nonquest does not read or store your password or token.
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
