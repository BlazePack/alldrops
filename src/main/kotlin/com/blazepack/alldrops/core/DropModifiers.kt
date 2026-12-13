package com.blazepack.alldrops.core

/**
 * Drop-rate modifiers and availability windows, loaded from data/drops/modifiers.json.
 * Every entry carries where its numbers come from ([sourceName]/[sourceUrl]) and whether they
 * are confirmed by Hypixel or only documented by the community wiki ([confidence]).
 * Fields are nullable because the file is parsed with Gson.
 */
data class ModifierDef(
    val id: String? = null,
    val title: String? = null,
    /** What it does, in one sentence ("Two dyes drop 2x as often all year, one 3x"). */
    val effect: String? = null,
    /** Documented chance multiplier, if there is a single one. Null when it depends on the player. */
    val multiplier: Double? = null,
    val multiplierNote: String? = null,
    /** permanent | temporary | event | conditional */
    val kind: String? = null,
    /** confirmed (Hypixel patch notes / in-game text) | community (wiki, not confirmed by Hypixel) */
    val confidence: String? = null,
    val requirement: String? = null,
    val sourceName: String? = null,
    val sourceUrl: String? = null,
    val appliesTo: ModifierTarget? = null,
    val activation: ModifierActivation? = null,
    /** Gates availability (the item can't drop at all outside the window) rather than scaling a chance. */
    val gatesAvailability: Boolean? = null,
)

data class ModifierTarget(
    val ids: List<String>? = null,
    val categories: List<String>? = null,
    val subgroups: List<String>? = null,
    /** Matches if any of the item's catalog sources contains one of these strings. */
    val sourceContains: List<String>? = null,
    val excludeSubgroups: List<String>? = null,
    /** Matches items detected by one of these chat formats (e.g. "magic_find" = a "RARE DROP!" line). */
    val detects: List<String>? = null,
    /** Matches items that can be selected in an RNG Meter. */
    val rngMeter: Boolean? = null,
) {
    fun matches(item: ModifierItem): Boolean {
        val (id, category, subgroup, sources) = item
        if (excludeSubgroups.orEmpty().any { it.equals(subgroup, ignoreCase = true) }) return false
        return id in ids.orEmpty() ||
            (rngMeter == true && item.onRngMeter) ||
            item.detect in detects.orEmpty() ||
            category in categories.orEmpty() ||
            subgroups.orEmpty().any { it.equals(subgroup, ignoreCase = true) } ||
            sourceContains.orEmpty().any { s -> sources.any { it.contains(s, ignoreCase = true) } }
    }

    /**
     * When only [sourceContains] matched and not every catalog source is covered, the sources
     * that did match; null when the whole item is covered.
     */
    fun partialSources(item: ModifierItem): List<String>? {
        val keys = sourceContains.orEmpty()
        if (keys.isEmpty() || item.id in ids.orEmpty() || item.category in categories.orEmpty()) return null
        if (subgroups.orEmpty().any { it.equals(item.subgroup, ignoreCase = true) }) return null
        val hit = item.sources.filter { src -> keys.any { src.contains(it, ignoreCase = true) } }
        return if (hit.size == item.sources.size) null else hit
    }
}

/**
 * When a modifier is in effect.
 * - always: a permanent / conditional mechanic (e.g. Magic Find), no live state needed.
 * - perk: one of [perks] is active for the current mayor or minister (Hypixel election API).
 * - calendar: a SkyBlock date window ([month] null = every month), optionally also needing a perk.
 * - vincent: the item is one of Vincent's chosen dyes for the current SkyBlock year.
 * Optional [realMonth]: also active during that real-world (UTC) month (Jerry's Workshop in December).
 */
data class ModifierActivation(
    val type: String? = null,
    val perks: List<String>? = null,
    val mayor: String? = null,
    /** Not active when this mayor is elected (Foxy's festival perk has the same name but other dates). */
    val notMayor: String? = null,
    val month: Int? = null,
    val fromDay: Int? = null,
    val toDay: Int? = null,
    val realMonth: Int? = null,
)

/** Vincent's chosen dyes per SkyBlock year: "2x" and "3x" lists of item ids. */
data class VincentYear(val x2: List<String>? = null, val x3: List<String>? = null)

data class ModifierFile(
    val version: Int? = null,
    val modifiers: List<ModifierDef>? = null,
    val vincent: Map<String, VincentYear>? = null,
    val vincentSource: String? = null,
)

/** The catalog facts a modifier can target. */
data class ModifierItem(
    val id: String,
    val category: String,
    val subgroup: String,
    val sources: List<String>,
    val detect: String = "",
    val onRngMeter: Boolean = false,
)

/** Live inputs. [perks]/[mayor] are null when the election API hasn't answered (status UNKNOWN). */
data class LiveState(
    val now: Long,
    val perks: Set<String>? = null,
    val mayor: String? = null,
    val minister: String? = null,
)

enum class ModifierStatus { ACTIVE, INACTIVE, ALWAYS, UNKNOWN }

/** A modifier as it applies to one item right now. */
data class AppliedModifier(
    val def: ModifierDef,
    val status: ModifierStatus,
    /** "Active now · ends in 42m", "Next: Early Spring 1 (in 3h 10m)", "Needs Marina's Fishing Festival perk". */
    val detail: String,
    /** Multiplier for this item (Vincent picks 2x or 3x per dye); null if not a fixed number. */
    val multiplier: Double?,
    /**
     * Catalog sources this modifier concerns, when it matched only some of them (e.g. a dye that
     * drops from sharks and from other sea creatures). A partial match never gates availability.
     */
    val partialSources: List<String>? = null,
) {
    /** True if the item can't drop at all while this modifier is inactive. */
    val gates: Boolean get() = def.gatesAvailability == true && partialSources == null
}

object DropModifiers {

    /**
     * Combines the copy shipped in the jar with one downloaded from the repo. The newer file
     * (by `version`, ties go to the download) supplies the modifier list; Vincent years are the
     * union of both, the download winning for a year present in both. A download with no
     * modifiers at all is treated as broken and only its Vincent years are used.
     */
    fun merge(bundled: ModifierFile, remote: ModifierFile?): ModifierFile {
        if (remote == null) return bundled
        val remoteUsable = !remote.modifiers.isNullOrEmpty() && (remote.version ?: 0) >= (bundled.version ?: 0)
        val base = if (remoteUsable) remote else bundled
        val years = LinkedHashMap<String, VincentYear>()
        bundled.vincent?.forEach { (y, v) -> if (v != null) years[y] = v }
        remote.vincent?.forEach { (y, v) -> if (v != null && (!v.x2.isNullOrEmpty() || !v.x3.isNullOrEmpty())) years[y] = v }
        return base.copy(vincent = years, vincentSource = base.vincentSource ?: bundled.vincentSource)
    }

    fun forItem(file: ModifierFile, item: ModifierItem, live: LiveState): List<AppliedModifier> =
        file.modifiers.orEmpty().mapNotNull { def ->
        val act = def.activation ?: ModifierActivation(type = "always")
        if (act.type == "vincent") return@mapNotNull if (item.category == "dyes") vincent(file, def, item.id, live) else null
        val target = def.appliesTo ?: return@mapNotNull null
        if (!target.matches(item)) return@mapNotNull null
        val (status, detail) = evaluate(act, live)
        AppliedModifier(def, status, detail, def.multiplier, target.partialSources(item))
    }

    /** True if any modifier boosting [id] is active right now (for the card badge). */
    fun boostedNow(applied: List<AppliedModifier>): Boolean =
        applied.any { it.status == ModifierStatus.ACTIVE && !it.gates && (it.multiplier ?: 0.0) > 1.0 }

    private fun vincent(file: ModifierFile, def: ModifierDef, id: String, live: LiveState): AppliedModifier? {
        val year = SkyBlockCalendar.at(live.now).year
        val picks = file.vincent?.get(year.toString())
        if (picks == null) {
            // Never show an old year's picks as current.
            return AppliedModifier(def, ModifierStatus.UNKNOWN, "Year $year's dyes aren't known to AllDrops yet; check Vincent's menu in game", null)
        }
        val mult = when (id) {
            in picks.x3.orEmpty() -> 3.0
            in picks.x2.orEmpty() -> 2.0
            else -> return null
        }
        val end = SkyBlockCalendar.EPOCH_MILLIS + (year + 1L) * SkyBlockCalendar.YEAR_MILLIS
        return AppliedModifier(def, ModifierStatus.ACTIVE, "Chosen for Year $year · ends in ${duration(end - live.now)}", mult)
    }

    fun evaluate(act: ModifierActivation, live: LiveState): Pair<ModifierStatus, String> {
        val perks = act.perks.orEmpty()
        val needsPerk = perks.isNotEmpty()
        if (act.realMonth != null && realMonthUtc(live.now) == act.realMonth) {
            return ModifierStatus.ACTIVE to "Active all real-world ${MONTH_NAMES[act.realMonth - 1]}"
        }
        if (needsPerk || act.mayor != null) {
            val active = live.perks ?: return ModifierStatus.UNKNOWN to "Mayor data unavailable right now"
            // Jerry's Perkpocalypse rotates another mayor's perks every 6 hours; the API doesn't say which.
            if (live.mayor.equals("Jerry", ignoreCase = true)) {
                return ModifierStatus.UNKNOWN to "Jerry is mayor; his rotating perks aren't in the API"
            }
            val mayorOk = (act.mayor == null || act.mayor.equals(live.mayor, ignoreCase = true)) &&
                (act.notMayor == null || !act.notMayor.equals(live.mayor, ignoreCase = true))
            val perkOk = !needsPerk || perks.any { p -> active.any { it.equals(p, ignoreCase = true) } }
            if (!mayorOk || !perkOk) {
                val who = act.mayor?.let { "$it as mayor" } ?: "the ${perks.joinToString(" / ")} perk"
                return ModifierStatus.INACTIVE to "Needs $who (now: ${live.mayor ?: "?"}${live.minister?.let { ", minister $it" } ?: ""})"
            }
            if (act.type == "perk") return ModifierStatus.ACTIVE to "Active now (${live.mayor}${live.minister?.let { " / minister $it" } ?: ""})"
        }
        return when (act.type) {
            "calendar" -> calendar(act, live.now)
            "always" -> ModifierStatus.ALWAYS to "Always applies when the condition is met"
            else -> ModifierStatus.UNKNOWN to "Unknown activation"
        }
    }

    private fun calendar(act: ModifierActivation, now: Long): Pair<ModifierStatus, String> {
        val from = act.fromDay ?: 1
        val to = act.toDay ?: 31
        val window = SkyBlockCalendar.nextWindow(now, act.month, from, to)
        if (window.isEmpty()) return ModifierStatus.UNKNOWN to "No upcoming window"
        return if (now in window) {
            ModifierStatus.ACTIVE to "Active now · ends in ${duration(window.last + 1 - now)}"
        } else {
            val d = SkyBlockCalendar.at(window.first)
            ModifierStatus.INACTIVE to "Next: ${d.monthName} ${d.day} (in ${duration(window.first - now)})"
        }
    }

    /** Chance after applying [multiplier] to a 1-in-[oneIn] base, capped at certainty. */
    fun modifiedOneIn(oneIn: Double, multiplier: Double): Double = (oneIn / multiplier).coerceAtLeast(1.0)

    fun duration(ms: Long): String {
        val m = (ms / 60_000).coerceAtLeast(0)
        return when {
            m < 60 -> "${m}m"
            m < 60 * 48 -> "${m / 60}h ${m % 60}m"
            else -> "${m / (60 * 24)}d ${(m / 60) % 24}h"
        }
    }

    private fun realMonthUtc(now: Long): Int =
        java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneOffset.UTC).monthValue

    private val MONTH_NAMES = listOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December",
    )
}
