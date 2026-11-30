package com.anztdree.anztdroid.proactive

import com.anztdree.anztdroid.core.proactive.ContactPool
import com.anztdree.anztdroid.core.proactive.ContactType
import com.anztdree.anztdroid.core.proactive.DigestNote
import com.anztdree.anztdroid.core.proactive.DigestPool
import com.anztdree.anztdroid.core.proactive.LearnTuning
import com.anztdree.anztdroid.core.proactive.NoticeJournal
import com.anztdree.anztdroid.core.proactive.LearnLevel
import com.anztdree.anztdroid.core.proactive.ObservedContext
import com.anztdree.anztdroid.core.proactive.SourceTier
import com.anztdree.anztdroid.core.proactive.NoticeView
import com.anztdree.anztdroid.core.proactive.SpanKind
import java.time.Instant
import kotlinx.coroutines.CancellationException
import com.anztdree.anztdroid.proactive.LearnRunner.Companion.MARK_ALL
import com.anztdree.anztdroid.proactive.LearnRunner.Companion.LIVE_WINDOW_MS
import com.anztdree.anztdroid.proactive.LearnRunner.Companion.OBSERVED_TOPICS
import com.anztdree.anztdroid.proactive.LearnRunner.Companion.OBSERVED_PEOPLE

internal fun LearnRunner.loadedJournal(): NoticeJournal? {
    journal?.let { return it }
    return try {
        NoticeJournal(journalStore.load(), clock = clock).also {
            journal = it
            val pending = purges.journalPurges
            if (pending.isNotEmpty()) {
                it.removePackages { p -> MARK_ALL !in pending && p !in pending }
                for (w in pending) keyIn(w)?.let { (keyId, since) -> it.removeKey(keyId, since, since + LIVE_WINDOW_MS) }
                journalPurgesApplied = journalPurgesApplied + pending
            }
            if (it.expiredOnLoad || pending.isNotEmpty()) saveJournal() else publish(status)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log("learn journal unavailable: ${e.javaClass.simpleName}")
        null
    }
}

internal fun LearnRunner.tendJournal() {
    if (!on() || !digest()) return
    val j = loadedJournal() ?: return
    if (j.expire() || journalUnsaved > 0) saveJournal()
}

internal fun LearnRunner.saveJournal() {
    val j = journal ?: return
    j.expire()
    try {
        journalStore.save(j.data())
        journalUnsaved = 0
        if (journalPurgesApplied.isNotEmpty()) {
            purges.journalPurges = purges.journalPurges - journalPurgesApplied
            journalPurgesApplied = emptySet()
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log("learn journal save failed: ${e.javaClass.simpleName}")
        if (journalUnsaved == 0) journalUnsaved = 1
    }
    publish(status)
}

internal fun LearnRunner.dropJournal() {
    if (notesApp != null) stopRequest()
    val had = journal?.size ?: 0
    journal = null
    journalUnsaved = 0
    journalPurgesApplied = emptySet()
    if (wipe("journal") { journalStore.wipe() }) {
        if (purges.journalPurges.isNotEmpty()) purges.journalPurges = emptySet()
    } else if (purges.journalPurges != setOf(MARK_ALL)) {
        purges.journalPurges = setOf(MARK_ALL)
    }
    if (had > 0) publish(status)
}

/**
 */
internal fun LearnRunner.journalRemove(packages: Set<String>) {
    if (packages.isEmpty()) return
    val j = loadedJournal()
    if (j == null) {
        if (!purges.journalPurges.containsAll(packages)) purges.journalPurges = purges.journalPurges + packages
        return
    }
    if (j.removePackages { it !in packages }) {
        if (!purges.journalPurges.containsAll(packages)) purges.journalPurges = purges.journalPurges + packages
        journalPurgesApplied = journalPurgesApplied + packages
        saveJournal()
    } else if (packages.any { it in purges.journalPurges }) {
        saveJournal()
    }
}

/**
 *
 */
internal fun LearnRunner.observed(level: LearnLevel, tier: (String) -> SourceTier): String? {
    if (!on() || suspended() || level.intoTasks.isEmpty()) return null
    val ok: (String) -> Boolean = { eligible(it) && tier(it) in level.intoTasks }
    val now = clock()
    val today = dayOf(now)
    val digests = if (digest()) freshDigest() else null
    fun linesOf(day: Long): List<String> =
        digests?.day(day)?.lines.orEmpty().filter { it.apps.isNotEmpty() && it.apps.all(ok) }.map { it.text }
    val allowSensitive = sensitive()
    val topics = loadedPool()?.all().orEmpty()
        .filter { (allowSensitive || !it.sensitive) && it.retention(now) >= LearnTuning.FORGET_BELOW && ObservedContext.qualifiedTopic(it, level, ok) }
        .sortedByDescending { it.score(now) }.take(OBSERVED_TOPICS)
    val people = loadedContacts()?.all().orEmpty()
        .filter { ok(it.packageName) && it.established && (allowSensitive || !it.sensitive) }
        .filter { it.userSet || it.retention(now) >= LearnTuning.FORGET_BELOW }
        .sortedByDescending { it.score(now) }.take(OBSERVED_PEOPLE)
        .map { ObservedContext.Person(it.name, it.type == ContactType.Group, it.relation, it.userSet) }
    val asOf = digests?.day(today)?.let { java.time.Instant.ofEpochMilli(it.madeAtMs).atZone(zone()).toLocalTime() }
        ?.let { "%02d:%02d".format(java.util.Locale.ENGLISH, it.hour, it.minute) }
    fun earlier(kind: SpanKind, key: Long, days: LongRange): ObservedContext.Earlier? =
        digests?.span(kind, key)?.takeIf { !it.partial }?.lines.orEmpty()
            .filter { it.apps.isNotEmpty() && it.apps.all(ok) }.map { it.text }
            .takeIf { it.isNotEmpty() }?.let { ObservedContext.Earlier(days.first, days.last, it, digests?.span(kind, key)?.leftOut ?: 0) }
    val lastWeek = DigestPool.weekOf(today) - 7
    val lastMonth = DigestPool.monthOf(DigestPool.monthOf(today) - 1)
    return ObservedContext.render(
        linesOf(today), linesOf(today - 1), topics, people, asOf,
        lastWeek = earlier(SpanKind.Week, lastWeek, lastWeek..lastWeek + 6),
        lastMonth = earlier(SpanKind.Month, lastMonth, DigestPool.monthCover(lastMonth)),
        todayLeftOut = digests?.day(today)?.leftOut ?: 0,
        yesterdayLeftOut = digests?.day(today - 1)?.leftOut ?: 0,
    )
}

/**
 */
internal fun LearnRunner.notices(fromMs: Long, toMs: Long, level: LearnLevel, tier: (String) -> SourceTier): NoticeView? {
    if (!on() || suspended() || !digest() || level.intoTasks.isEmpty()) return null
    val ok: (String) -> Boolean = { eligible(it) && tier(it) in level.intoTasks }
    val j = loadedJournal() ?: return null
    if (j.expire()) saveJournal()
    val pool = freshDigest()
    val notes = pool?.all().orEmpty()
        .filter { ok(it.packageName) && it.toMs in fromMs until toMs }.sortedBy { it.fromMs }
    val (given, rest) = j.between(fromMs, toMs).partition { ok(it.packageName) }
    val withheld = rest.filter { eligible(it.packageName) }.mapTo(HashSet()) { it.packageName }.size
    return NoticeView(j.completeSinceMs, given, notes, withheld, notesUnavailable = pool == null)
}

/**
 */
internal fun LearnRunner.rawFor(note: DigestNote): RawNotices {
    if (!on() || !digest()) return RawNotices.Off
    if (suspended()) return RawNotices.Unavailable
    val j = loadedJournal() ?: return RawNotices.Unavailable
    if (j.expire()) saveJournal()
    return RawNotices.Found(j.around(note.packageName, note.title, note.fromMs, note.toMs))
}
