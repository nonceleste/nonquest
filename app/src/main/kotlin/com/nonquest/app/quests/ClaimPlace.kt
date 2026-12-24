package com.nonquest.app.quests

/** Where a reward is claimed. Nothing is stored until the user has answered once. */
enum class ClaimPlace { HERE, APP }

/** Null means the user has to be asked. Without the Discord app there is only one place. */
fun claimPlace(chosen: ClaimPlace?, appInstalled: Boolean): ClaimPlace? = if (appInstalled) chosen else ClaimPlace.HERE
