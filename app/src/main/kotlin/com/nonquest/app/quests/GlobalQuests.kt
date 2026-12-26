package com.nonquest.app.quests

import java.time.OffsetDateTime
import java.util.Locale
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

enum class RegionAvailability { AVAILABLE, OTHER_REGION, UNKNOWN }

data class RegionRule(
    val isGlobal: Boolean = false,
    val include: Set<String> = emptySet(),
    val exclude: Set<String> = emptySet(),
    val ageGate: Boolean? = null
)

data class GlobalQuest(
    val id: String,
    val name: String,
    val game: String = "",
    val startsAt: Long = 0,
    val expiresAt: Long = 0,
    val rewards: List<String> = emptyList(),
    val orbs: Int = 0,
    val tasks: List<String> = emptyList(),
    val hero: String = "",
    val logo: String = "",
    val region: RegionRule = RegionRule()
)

data class GlobalCatalogState(
    val quests: List<GlobalQuest> = emptyList(),
    val syncedAt: Long = 0,
    val warning: String? = null,
    val refreshing: Boolean = false
)

private val countryPattern = Regex("^[A-Z]{2}$")
private val questIdPattern = Regex("^\\d{1,24}$")
private val json = Json { ignoreUnknownKeys = true }

fun normalizeCountryCode(raw: String?): String {
    val clean = raw?.trim()?.uppercase(Locale.ROOT).orEmpty()
    val mapped = if (clean == "UK") "GB" else clean
    return mapped.takeIf(countryPattern::matches).orEmpty()
}

fun RegionRule.availabilityFor(country: String): RegionAvailability {
    val code = normalizeCountryCode(country)
    if (code.isNotEmpty() && code in exclude) return RegionAvailability.OTHER_REGION
    if (isGlobal) return if (code.isEmpty() && exclude.isNotEmpty()) RegionAvailability.UNKNOWN else RegionAvailability.AVAILABLE
    if (include.isNotEmpty()) {
        return if (code.isNotEmpty() && code in include) RegionAvailability.AVAILABLE else RegionAvailability.OTHER_REGION
    }
    return RegionAvailability.UNKNOWN
}

fun GlobalQuest.isViewOnly(accountQuestIds: Set<String>, country: String): Boolean =
    region.availabilityFor(country) != RegionAvailability.AVAILABLE || id !in accountQuestIds

/** The same quest in the shape the quest cards draw. */
fun GlobalQuest.asQuest(): Quest = Quest(
    id = id, name = name, game = game, reward = rewards.firstOrNull().orEmpty(), orbs = orbs, hero = hero, logo = logo,
    task = TaskKind.entries.firstNotNullOfOrNull { kind -> tasks.find { it in kind.tasks } }.orEmpty(), startsAt = startsAt, expiresAt = expiresAt
)

private fun JsonElement?.stringOrNull(): String? = (this as? JsonPrimitive)?.contentOrNull
private fun JsonElement?.intOrNull(): Int? = (this as? JsonPrimitive)?.intOrNull
private fun JsonElement?.booleanOrNull(): Boolean? = (this as? JsonPrimitive)?.booleanOrNull

private fun parseIsoOrZero(raw: String?): Long? =
    if (raw.isNullOrBlank()) 0L else runCatching { OffsetDateTime.parse(raw).toInstant().toEpochMilli() }.getOrNull()

private val picturePattern = Regex("^(quests|assets)/[\\w/-]+\\.(png|jpe?g|webp)$", RegexOption.IGNORE_CASE)
private val HERO_KEYS = listOf("hero", "quest_bar_hero")
private val LOGO_KEYS = listOf("logotype_dark", "logotype", "logotype_light")

private fun pictureUrl(assets: JsonElement?, keys: List<String>, size: String): String =
    keys.firstNotNullOfOrNull { key -> (assets as? JsonObject)?.get(key).stringOrNull()?.takeIf(picturePattern::matches) }
        ?.let { "https://cdn.discordapp.com/$it?format=webp&$size" }.orEmpty()

private fun countrySet(element: JsonElement?): Set<String> =
    (element as? JsonArray).orEmpty()
        .mapNotNull { normalizeCountryCode(it.stringOrNull()).ifBlank { null } }
        .toSet()

private fun extractList(root: JsonElement): JsonArray? = when (root) {
    is JsonArray -> root
    is JsonObject -> root["quests"] as? JsonArray
    else -> null
}

fun parseGlobalQuests(rawJson: String): List<GlobalQuest>? {
    val list = runCatching { extractList(json.parseToJsonElement(rawJson)) }.getOrNull() ?: return null
    return list.mapNotNull { element ->
        runCatching {
            val obj = element as? JsonObject ?: return@runCatching null
            val id = obj["id"].stringOrNull()?.takeIf(questIdPattern::matches) ?: return@runCatching null
            val config = (obj["config"] as? JsonObject) ?: obj
            val messages = config["messages"] as? JsonObject
            val app = config["application"] as? JsonObject
            val name = messages?.get("quest_name").stringOrNull()
                ?: obj["name"].stringOrNull()
                ?: app?.get("name").stringOrNull()
                ?: return@runCatching null
            val game = messages?.get("game_title").stringOrNull()
                ?: app?.get("name").stringOrNull()
                ?: ""
            val taskMap = buildSet {
                (config["task_config"] as? JsonObject)?.get("tasks")?.let { (it as? JsonObject)?.keys?.let(::addAll) }
                (config["task_config_v2"] as? JsonObject)?.get("tasks")?.let { (it as? JsonObject)?.keys?.let(::addAll) }
            }
            val rewardArray = (config["rewards_config"] as? JsonObject)?.get("rewards") as? JsonArray
                ?: obj["rewards"] as? JsonArray
            val orbs = rewardArray.orEmpty().maxOfOrNull { reward ->
                val ro = reward as? JsonObject ?: return@maxOfOrNull 0
                ro["orb_quantity"].intOrNull() ?: ro["amount"].intOrNull() ?: 0
            } ?: 0
            val rewardNames = rewardArray.orEmpty().mapNotNull { reward ->
                val ro = reward as? JsonObject ?: return@mapNotNull null
                (ro["messages"] as? JsonObject)?.get("name").stringOrNull()
            }
            val expiresAt = parseIsoOrZero(config["expires_at"].stringOrNull()) ?: return@runCatching null
            GlobalQuest(
                id = id,
                name = name.take(120),
                game = game.take(120),
                startsAt = parseIsoOrZero(config["starts_at"].stringOrNull()) ?: 0L,
                expiresAt = expiresAt,
                rewards = rewardNames,
                orbs = orbs.coerceAtLeast(0),
                tasks = taskMap.toList(),
                hero = pictureUrl(config["assets"], HERO_KEYS, "width=1320&height=370"),
                logo = pictureUrl(config["assets"], LOGO_KEYS, "quality=lossless&width=480")
            )
        }.getOrNull()
    }
}

fun parseGlobalRegions(rawJson: String): Map<String, RegionRule>? {
    val list = runCatching { extractList(json.parseToJsonElement(rawJson)) }.getOrNull() ?: return null
    val out = linkedMapOf<String, RegionRule>()
    for (element in list) {
        val obj = element as? JsonObject ?: continue
        val id = (obj["quest_id"] ?: obj["id"]).stringOrNull()?.takeIf(questIdPattern::matches) ?: continue
        val countries = obj["regions"] ?: obj["countries"]
        val include = when (countries) {
            is JsonObject -> countrySet(countries["include"])
            is JsonArray -> countrySet(countries)
            else -> countrySet(obj["include"])
        }
        val exclude = when (countries) {
            is JsonObject -> countrySet(countries["exclude"])
            else -> countrySet(obj["exclude"])
        }
        val isGlobal = obj["is_global"].booleanOrNull() == true
        val ageGate = obj["show_age_gate"].booleanOrNull()
        out[id] = RegionRule(isGlobal = isGlobal, include = include, exclude = exclude, ageGate = ageGate)
    }
    return out
}

fun mergeGlobalCatalog(quests: List<GlobalQuest>, regions: Map<String, RegionRule>, now: Long): List<GlobalQuest> =
    quests
        .filter { it.expiresAt == 0L || it.expiresAt > now }
        .map { quest -> regions[quest.id]?.let { quest.copy(region = it) } ?: quest }
        .sortedWith(compareByDescending<GlobalQuest> { it.startsAt }.thenByDescending { it.id })

fun detectNewSupportedQuests(
    catalog: List<GlobalQuest>,
    seenIds: Set<String>,
    seeded: Boolean,
    country: String,
    now: Long,
    accountQuestIds: Set<String> = emptySet()
): Pair<Set<String>, List<GlobalQuest>> {
    val active = catalog.filter { it.expiresAt == 0L || it.expiresAt > now }
    fun available(quest: GlobalQuest): Boolean {
        val status = quest.region.availabilityFor(country)
        return status == RegionAvailability.AVAILABLE || (status == RegionAvailability.UNKNOWN && quest.id in accountQuestIds)
    }
    val known = if (seeded) active.filter { it.region.availabilityFor(country) != RegionAvailability.UNKNOWN || it.id in accountQuestIds } else active
    val knownIds = known.map { it.id }.distinct()
    val knownSet = knownIds.toSet()
    val nextSeen = (knownIds + (seenIds - knownSet)).take(MAX_SEEN_IDS).toSet()
    if (!seeded) return nextSeen to emptyList()
    val fresh = known.filter { it.id !in seenIds && available(it) }
    return nextSeen to fresh
}

/** Detects newly arrived open quests from the user's own Discord account list. Silent-seeds on first sync. */
fun detectNewAccountQuests(
    quests: List<Quest>,
    seenIds: Set<String>,
    seeded: Boolean,
    now: Long
): Pair<Set<String>, List<Quest>> {
    val active = quests.filter { it.expiresAt == 0L || it.expiresAt > now }
    val activeIds = active.map { it.id }.distinct()
    val activeSet = activeIds.toSet()
    val nextSeen = (activeIds + (seenIds - activeSet)).take(MAX_SEEN_IDS).toSet()
    if (!seeded) return nextSeen to emptyList()
    val fresh = active.filter { it.id !in seenIds && !it.completed && !it.enrolled }
    return nextSeen to fresh
}

/** Next background check time for the public catalog, or null when global quests are turned off. */
fun nextGlobalPollAt(enabled: Boolean, syncedAt: Long, now: Long, intervalMs: Long = GLOBAL_POLL_MS, minDelayMs: Long = GLOBAL_POLL_MIN_MS): Long? {
    if (!enabled) return null
    val scheduled = if (syncedAt > 0L) syncedAt + intervalMs else now + intervalMs
    return maxOf(scheduled, now + minDelayMs)
}

const val GLOBAL_POLL_MS = 2 * 60 * 60_000L
const val GLOBAL_POLL_MIN_MS = 15 * 60_000L
private const val MAX_SEEN_IDS = 500
