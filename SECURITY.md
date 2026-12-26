# Security Policy

## Supported versions

| Version | Supported |
|---|---|
| [Latest release](https://github.com/nonceleste/nonquest/releases/latest) | Yes |
| Older releases | No |

## Reporting a vulnerability

> [!IMPORTANT]
> Do not open a public GitHub issue for a security vulnerability. Use [Report a vulnerability](https://github.com/nonceleste/nonquest/security/advisories/new) instead. Your report stays private between you and the maintainer.

Include as much of the following as you can:

- nonquest version, phone model, and Android version
- Clear steps to reproduce the issue
- What an attacker could read or do with it

Never include any password or Discord token — not even your own.

nonquest is maintained by one person in their free time. Reports are reviewed as soon as possible, and credit is included in the release notes if you want it.

## Scope

| Category | Examples |
|---|---|
| **In scope (report privately)** | A Discord token or session leaving Discord's page or leaking across profiles/apps; a non-`https://discord.com` page messaging the app; an update installing without valid file/signature checks; an activity permission remaining on an account without a warning. |
| **Out of scope** | Warnings or quest limits issued by Discord for quest automation — this is a known risk documented in the README and app terms, not a vulnerability. |

## Verify your APK

Download nonquest only from [GitHub Releases](https://github.com/nonceleste/nonquest/releases). Every official release is signed with the same key.

| Field | Value |
|---|---|
| Signing certificate SHA-256 | `9f0fc0c110957f8e7deb21cf6e9bd51f80a1f301ca0a25f8ec8a02e9821943ab` |

You can verify an APK using `apksigner` from the Android SDK build tools:

```sh
apksigner verify --print-certs nonquest-<version>.apk
```
