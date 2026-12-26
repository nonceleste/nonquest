# Contributing

Thank you for helping improve nonquest. Bug reports, translations, and code are all welcome.

## Where to go

| Topic | Channel |
|---|---|
| Bug reports & feature requests | Search [open issues](https://github.com/nonceleste/nonquest/issues) first, then open a new issue |
| Questions & discussion | [nonquest Discord server](https://discord.gg/aBjZRuzmFA) |
| Security vulnerabilities | Report privately via [SECURITY.md](SECURITY.md) — never open a public issue |
| Larger changes | Open an issue to align on scope before writing code |

> [!NOTE]
> Remove account names and private messages from screenshots before posting. Never share a Discord password or token.

## Pull request workflow

1. Fork the repository and branch off `main`.
2. Follow the [Build](README.md#build) setup and read [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).
3. Keep each pull request focused on a single, small change.
4. Run the same checks as CI before opening your PR:

```sh
node engine/build.js
node --test "engine/tests/*.test.js"
./gradlew testDebugUnitTest assembleDebug lintDebug
```

5. Open a pull request describing what changes for the user, and include screenshots for any UI change.

## Project rules

| Area | Rule |
|---|---|
| **Page script** | Edit sources in `engine/src` and rebuild with `node engine/build.js`. Never edit `app/src/main/assets` by hand. |
| **Translations** | Every visible UI string goes through `tr()` with a matching entry in `IndonesianStrings.kt` (verified by unit tests). |
| **Quest logic** | Keep quest rules as plain functions with unit tests. New behavior requires tests. |
| **Claims & auth** | nonquest never presses Discord's claim button and never solves captchas. The Discord token never leaves Discord's page. |
| **Visual style** | Use flat colors without gradients, with pure black or pure white backgrounds. |
| **Secrets** | Never commit tokens, keystores, or `local.properties`. |

## License

nonquest is licensed under [GPL-3.0 with attribution terms](NOTICE.md). By contributing, you agree that your work is shared under the same license. Participation is governed by the [Code of Conduct](CODE_OF_CONDUCT.md).
