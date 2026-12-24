package com.nonquest.app.notice

import com.nonquest.app.accounts.Account

private const val HOUR = 3_600_000L
private const val LEAD = 48 * HOUR
private const val QUIET = 12 * HOUR

/** One reminder per deadline, two days ahead. Right after the app was open it waits, because the list was just on screen. */
fun nextReminder(accounts: List<Account>, now: Long): Long? = accounts
    .mapNotNull { account -> account.rewardUntil?.takeIf { account.signedIn && it > now && it != account.remindedOf } }
    .minOfOrNull { until -> maxOf(until - LEAD, minOf(now + QUIET, until - HOUR), now + HOUR / 60) }

fun dueReminders(accounts: List<Account>, now: Long): List<Account> = accounts
    .filter { account -> account.signedIn && account.remindedOf != account.rewardUntil && account.rewardUntil?.let { it > now && it - now <= LEAD } == true }
