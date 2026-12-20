package com.xalitoria.vote.db.repository

import com.xalitoria.util.time.Period
import com.xalitoria.util.time.PeriodClock
import com.xalitoria.util.time.Window
import com.xalitoria.vote.db.tables.VoteCountTable
import com.xalitoria.vote.db.tables.VoteLogTable
import org.jetbrains.exposed.v1.core.Case
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.count
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greaterEq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.less
import org.jetbrains.exposed.v1.core.longLiteral
import org.jetbrains.exposed.v1.core.plus
import org.jetbrains.exposed.v1.core.sum
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.insertIgnore
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.update
import java.util.Locale

/** Database operations for per-player vote totals, timestamped vote logs, and period leaderboards. */
object VoteCountRepository {
    /**
     * Counts a vote for [playerName] made at [at] (milliseconds since the epoch) on [serviceName]: the all-time total is raised and the
     * vote is logged with its time, in the caller's transaction, and the new total is returned. The total is raised in the database,
     * not read and written back, so two votes at once (or from two servers) get two numbers. Call inside a transaction.
     */
    fun increment(playerName: String, at: Long = System.currentTimeMillis(), serviceName: String = ""): Long {
        val boundedName = playerName.take(MAX_PLAYER)
        val lower = boundedName.lowercase(Locale.ROOT)
        val canonical = VoteCountTable.select(VoteCountTable.playerName)
            .where { VoteCountTable.playerNameLower eq lower }
            .firstOrNull()?.get(VoteCountTable.playerName) ?: boundedName
        val raise = { VoteCountTable.update({ VoteCountTable.playerNameLower eq lower }) { it[total] = total + 1 } }
        if (raise() == 0) {
            val inserted = VoteCountTable.insertIgnore {
                it[VoteCountTable.playerName] = canonical
                it[VoteCountTable.playerNameLower] = lower
                it[total] = 1
            }
            // Another vote made the row in the meantime.
            if (inserted.insertedCount == 0) raise().run {}
        }
        VoteLogTable.insert {
            it[VoteLogTable.playerName] = canonical
            it[VoteLogTable.playerNameLower] = lower
            it[VoteLogTable.serviceName] = serviceName.take(MAX_SERVICE)
            it[VoteLogTable.at] = at
        }
        return VoteCountTable.select(VoteCountTable.total)
            .where { VoteCountTable.playerNameLower eq lower }
            .orderBy(VoteCountTable.total to SortOrder.DESC)
            .first()[VoteCountTable.total]
    }

    /** One place of the leaderboard. */
    data class Place(val position: Int, val name: String, val votes: Long)

    /**
     * The [limit] players with the most votes in [window], the most first; players with as many are in the order of their names. The
     * default window is all of time, which is read from the totals; any other counts the votes of the log whose time is inside it.
     * Call inside a transaction.
     */
    fun top(limit: Int, window: Window = Window.ALL): List<Place> {
        val max = limit.coerceAtLeast(0)
        if (window == Window.ALL) {
            return VoteCountTable.select(VoteCountTable.playerName, VoteCountTable.total)
                .orderBy(VoteCountTable.total to SortOrder.DESC, VoteCountTable.playerName to SortOrder.ASC)
                .limit(max)
                .mapIndexed { index, row -> Place(index + 1, row[VoteCountTable.playerName], row[VoteCountTable.total]) }
        }
        val votes = VoteLogTable.id.count()
        return VoteLogTable.select(VoteLogTable.playerName, votes)
            .where { (VoteLogTable.at greaterEq window.from) and (VoteLogTable.at less window.until) }
            .groupBy(VoteLogTable.playerName)
            .orderBy(votes to SortOrder.DESC, VoteLogTable.playerName to SortOrder.ASC)
            .limit(max)
            .mapIndexed { index, row -> Place(index + 1, row[VoteLogTable.playerName], row[votes]) }
    }

    private val TIMED_PERIODS = Period.entries.filter { it != Period.ALL }

    /**
     * Loads the top [limit] voters for every [Period] in one [VoteCountTable] query + one single-pass conditional aggregation
     * over [VoteLogTable] (replacing 8 separate timed scans). Call inside a transaction.
     */
    fun allTops(limit: Int, clock: PeriodClock, now: Long = System.currentTimeMillis()): Map<Period, List<Place>> {
        val max = limit.coerceAtLeast(0)
        val result = HashMap<Period, List<Place>>(Period.entries.size * 2)
        result[Period.ALL] = top(max, Window.ALL)
        if (max == 0) {
            for (period in TIMED_PERIODS) result[period] = []
            return result
        }
        val windows = TIMED_PERIODS.associateWith { clock.window(it, now) }
        val earliest = windows.values.minOf { it.from }
        val sums = windows.mapValues { entry ->
            Case().When((VoteLogTable.at greaterEq entry.value.from) and (VoteLogTable.at less entry.value.until), longLiteral(1))
                .Else(longLiteral(0)).sum()
        }
        val perPeriod = TIMED_PERIODS.associateWith { ArrayList<Pair<String, Long>>() }
        VoteLogTable.select(listOf(VoteLogTable.playerName) + sums.values.toList())
            .where { VoteLogTable.at greaterEq earliest }
            .groupBy(VoteLogTable.playerName)
            .forEach { row ->
                val name = row[VoteLogTable.playerName]
                for ([period, expr] in sums) {
                    val v = row[expr] ?: 0L
                    if (v > 0L) perPeriod[period]!!.add(name to v)
                }
            }
        val order = compareByDescending<Pair<String, Long>> { it.second }.thenBy { it.first }
        for ([period, entries] in perPeriod) {
            entries.sortWith(order)
            result[period] = entries.take(max).mapIndexed { index, pair -> Place(index + 1, pair.first, pair.second) }
        }
        return result
    }

    /**
     * How many votes [playerName] has made in every period on [clock] as of [now], all of time included, in one query over the log.
     * Call inside a transaction.
     */
    fun votesIn(playerName: String, clock: PeriodClock, now: Long = System.currentTimeMillis()): Map<Period, Long> {
        val windows = TIMED_PERIODS.associateWith { clock.window(it, now) }
        val sums = windows.mapValues { entry ->
            Case().When((VoteLogTable.at greaterEq entry.value.from) and (VoteLogTable.at less entry.value.until), longLiteral(1))
                .Else(longLiteral(0)).sum()
        }
        val earliest = windows.values.minOf { it.from }
        val lower = playerName.lowercase(Locale.ROOT)
        val row = VoteLogTable.select(sums.values.toList())
            .where { (VoteLogTable.playerNameLower eq lower) and (VoteLogTable.at greaterEq earliest) }
            .single()
        return sums.mapValues { row[it.value] ?: 0L } + (Period.ALL to total(playerName))
    }

    /** How many votes [playerName] has made in all; 0 if none. Call inside a transaction. */
    fun total(playerName: String): Long = VoteCountTable.select(VoteCountTable.total)
        .where { VoteCountTable.playerNameLower eq playerName.lowercase(Locale.ROOT) }
        .sumOf { it[VoteCountTable.total] }

    /** Batched all-time totals for [playerNames] keyed by lowercased player name. Call inside a transaction. */
    fun totals(playerNames: Collection<String>): Map<String, Long> {
        val distinct = playerNames.map { it.lowercase(Locale.ROOT) }.distinct()
        if (distinct.isEmpty()) return emptyMap()
        val result = HashMap<String, Long>(distinct.size)
        distinct.forEach { result[it] = 0L }
        for (chunk in distinct.chunked(500)) {
            VoteCountTable.select(VoteCountTable.playerNameLower, VoteCountTable.total)
                .where { VoteCountTable.playerNameLower inList chunk }
                .forEach { row ->
                    val key = row[VoteCountTable.playerNameLower]
                    result[key] = (result[key] ?: 0L) + row[VoteCountTable.total]
                }
        }
        return result
    }

    private const val MAX_PLAYER = 64

    /** The length of the service column. */
    private const val MAX_SERVICE = 64
}
