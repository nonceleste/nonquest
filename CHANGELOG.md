# Changelog

## 1.2.0

New

- Global quests: a public list of quests in other countries, with the country you choose. It is off by default and gets no account data
- Activity quests can run on the phone. nonquest asks first, names the permission and the risk, and reminds you if a permission may be left on Discord
- Your Discord status can follow the music you play, with the cover of the song. You choose which apps count, and Spotify can stay with Discord's own link
- Choose what your status shows first: the game, the music, or nonquest
- Video speed for Watch quests in the Queue tab. 2x and 4x carry more risk, and nonquest goes back to 1x when Discord refuses
- Swipe a profile to the left to edit or delete it
- A link to the nonquest Discord server under About, opened with the profile you pick or in the Discord app

Better

- Claim leads you to each reward in turn, and every profile remembers where you want to claim
- Running queues use exact wake alarms and keep the WebView renderer prioritized in the background
- Shorter texts, flags beside the countries, and a public token console copy page (`docs/token.html`)

Fixed

- Queue notifications show confirmed remaining time instead of a chronometer that could tick below zero when paused by the system
- New quest notifications also fire in the background when global quests are enabled and detect new account quests
- Music and Discord status update immediately on track changes and restore after Discord reconnects
- The token console snippet no longer breaks when shared through chat apps that parse `||` as spoiler tags
- Switching accounts while a quest runs no longer touches the other account
- The page of Discord no longer gets stuck after a reload

## 1.1.0

New

- nonquest joins every picked quest first and only then runs them. Quests that still wait for Discord's join limit are no longer shown as paused
- The queue shows the steps join, run, and claim, with the pictures of the waiting quests. Tap them to see all or to take some out
- The message Discord sends for unusual quest activity is part of the terms, in the app and in the README
- Your Discord status can show nonquest while quests run. nonquest asks once for each profile
- A Discord status with your own game, the game you play, your own picture, and buttons
- Steps to get a token, with a command to copy

Better

- Notifications can be allowed when the first queue starts, and later under More. Before, only the welcome screens asked
- More names what your phone does not allow yet
- The join limit is a small clock beside the quests that need it
- One row for sorting, picking several quests, and filtering

Fixed

- A joined quest starts at once while others wait for the join limit
- The help no longer says that Watch quests are without risk

## 1.0.0

First stable version.

New

- Play quests run on the phone. nonquest tells Discord it is the desktop app for them, so they carry more account risk than Watch quests
- Stream and activity quests can be started too, but they are not yet confirmed with a real quest
- Quests only for Xbox or PlayStation say so, because Discord does not accept them from a phone
- New look after the Discord app: a page for each profile, an Orb balance, large quest cards with the pictures of the games, and a queue you can edit
- Notifications with a running countdown that open the queue or the rewards
- Sign in with a token, as an option for a new profile

Better

- The first claim asks whether to use nonquest or the Discord app, and remembers the answer
- The first queue asks for permission to run in the background
- The queue goes on by itself when Discord's join limit ends, or a notification brings you back
- A reminder comes two days before a reward expires
- Short quests show their time in seconds
- Clearer terms of use, a button back to the top of long lists, and a question before the queue stops

## 0.0.1-beta

First public beta.

- Run Watch quests one after another in real time, also with the screen off
- Keep several Discord profiles apart and see the quests of each
- Pick quests by reward and status, or sort and filter the list
- Claim on Discord with the right button marked
- See when a quest ends, until when a reward can be claimed, and what was claimed already
- Wait out a lost connection instead of failing quests
- Join game quests on the phone and follow the steps for a computer
- Sign in with a password, a password manager, or Discord's QR code
- Dark and light themes, English and Indonesian
- Updates from GitHub releases with file and signature checks
