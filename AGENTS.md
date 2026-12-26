# nonquest

Android app for Discord quests, in Kotlin and Jetpack Compose. Read [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) before coding. If `AGENTS.local.md` exists, read it too: it holds the rules of one machine and is never committed.

## Commands

- Build the page script: `node engine/build.js`
- Test the page script: `node --test "engine/tests/*.test.js"`
- Test, build, and lint the app: `./gradlew testDebugUnitTest assembleDebug lintDebug`

## Code

- Edit the page script in `engine/src` and rebuild it. Never edit `app/src/main/assets` by hand.
- Every visible text goes through `tr()` and needs an entry in `i18n/IndonesianStrings.kt`. A test checks this.
- `queue/QuestQueue.kt` owns the timing, because page timers slow down with the screen off.
- Discord's class name endings change. Select by role, label, or the readable start of a class name.
- Discord's page has several module loaders. Search all of them, and check changes against the real page, not only mocks.
- Chromium pauses a page that was shown and then closed. `DiscordWebView` prevents this, so test on a device after changing how the page is attached.
- Full-screen changes use the water wipe in `ui/theme/Puddle.kt`. Backgrounds are pure black or white, and controls use the brand blue `#5b63ff`.
- Never use gradients, in the app or in videos and images. Use flat colors, and put text beside or on a solid area instead of on a fade.
- The name is always lowercase `nonquest`. Use the files in `design/brand` as they are.

## Limits

- Page scripts never press Discord's claim button. The user presses it and solves any captcha.
- Show only numbers and quests that Discord sent for that account. The global quests page is a separate public list, off by default, and marks what the account does not have as view only.
- An activity quest runs only through `ActivityDesk`, after the user agrees to a dialog that names the permission, the method, and the risk. A permission that may be left behind is remembered and shown until the user says it is gone.
- The Discord token never leaves the page. A token the user pastes goes straight into it and is never stored, logged, or saved in state.
- Never commit keystores, tokens, or `local.properties`.
- Keep the terms of `NOTICE.md` visible in the app's credits screen.
