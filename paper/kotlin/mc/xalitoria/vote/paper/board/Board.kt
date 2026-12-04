package mc.xalitoria.vote.paper.board

import com.xalitoria.util.cache.OfflineCache
import com.xalitoria.util.kotlin.parseDuration
import com.xalitoria.util.time.Period
import com.xalitoria.util.time.Snapshot
import com.xalitoria.vote.db.DatabaseManager.dbQuery
import com.xalitoria.vote.db.repository.PartyRepository
import com.xalitoria.vote.db.repository.VoteCountRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import mc.xalitoria.vote.paper.XaliVote
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference
import kotlin.time.Duration.Companion.seconds

/**
 * What is answered from memory: the top voters of every [Period], how far the party is, and the votes of the players (those who are online, and the
 * others as they were last read in the background). A menu, a placeholder on a scoreboard and the commands read these, so none of
 * them waits for the database. It reads them again every
 * `top.refresh`, which is how votes that another server counted show up, and straight away for a vote counted here.
 */
class Board(private val plugin: XaliVote) {
    private val tops = AtomicReference<Map<Period, Snapshot<VoteCountRepository.Place>>>(emptyMap())

    /**
     * The top voters of [period] on the server's clock as of the last read; empty for a calendar period that ended since (yesterday's top
     * is not today's) until it is read again, which happens at midnight.
     */
    fun top(period: Period = Period.ALL): List<VoteCountRepository.Place> = tops.get()[period]?.at().orEmpty()

    /** The place of [name] among the top voters of [period], or 0 when they are not among the places kept. */
    fun position(name: String, period: Period = Period.ALL): Int =
        top(period).firstOrNull { it.name.equals(name, ignoreCase = true) }?.position ?: 0

    /** The clock of the top, from `top.time-zone` and `top.week-starts-on`. */
    private val clock get() = plugin.voteConfig.top.clock()

    @Volatile
    var party = PartyRepository.Status(0, 0)
        private set

    private val totals = ConcurrentHashMap<String, Long>()

    /** The votes of players who are not online here, as the database held them when it was last read in the background. */
    private val offline = OfflineCache<String, Long>(plugin.scope, { OFFLINE_MAX_AGE_MILLIS }, { name, e -> plugin.logger.warning("Could not read the votes of $name: ${e.message}") }) {
        dbQuery { VoteCountRepository.total(it) }
    }

    /** What the database held of the votes of players in every period, as it was last read in the background. */
    private val periods = OfflineCache<String, Map<Period, Long>>(plugin.scope, { OFFLINE_MAX_AGE_MILLIS }, { name, e -> plugin.logger.warning("Could not read the votes of $name: ${e.message}") }) {
        val clock = clock
        dbQuery { VoteCountRepository.votesIn(it, clock) }
    }

    /**
     * The votes of [name] in [period]: what was last read of them in the background, so empty (null) until the first read is done and up to
     * 30 seconds behind a vote counted here. 0 for a player who has no votes in it.
     */
    fun votes(name: String, period: Period): Long? {
        if (period == Period.ALL) return votes(name)
        return periods.get(name)?.let { it.value?.get(period) ?: 0L }
    }

    /**
     * The votes of [name]: from memory for a player who is online here and known, and for anyone else what the database held of them
     * when it was last read in the background. Null until that first read is done; 0 for a player who has never voted.
     */
    fun votes(name: String): Long? {
        totals[name.lowercase()]?.let { return it }
        return offline.get(name)?.let { it.value ?: 0L }
    }

    fun counted(name: String, total: Long) {
        // A vote for a player who is away is not kept as a total of its own that nothing would update: it is read again when asked for.
        if (plugin.server.getPlayerExact(name) != null) totals[name.lowercase()] = total else offline.invalidate(name)
        periods.invalidate(name)
        scheduleRefresh()
    }

    fun forget(name: String) {
        totals.remove(name.lowercase())
        // What was read of them while they were away is older than what they have now.
        offline.invalidate(name)
        periods.invalidate(name)
    }

    fun start() {
        plugin.scope.launch {
            while (isActive) {
                refresh()
                offline.sweep()
                periods.sweep()
                val every = runCatching { parseDuration("top.refresh", plugin.voteConfig.top.refresh) }.getOrNull()
                // Not past midnight, when the top of the day (and of a week, month or year that ends with it) starts over.
                val now = System.currentTimeMillis()
                val untilMidnight = runCatching { clock.nextBoundary(now) - now + 1_000 }.getOrDefault(Long.MAX_VALUE)
                delay(minOf((every ?: 60.seconds).coerceAtLeast(5.seconds).inWholeMilliseconds, untilMidnight.coerceAtLeast(1_000)))
            }
        }
    }

    /** Loads just [name]'s all-time vote total into memory (used on join instead of refreshing all 9 leaderboards). */
    suspend fun loadPlayer(name: String) {
        try {
            val total = dbQuery { VoteCountRepository.total(name) }
            if (plugin.server.getPlayerExact(name) != null) {
                totals[name.lowercase()] = total
            }
        } catch (e: Exception) {
            plugin.logger.warning("Could not read the votes of $name: ${e.message}")
        }
    }

    /** Reads the places, the party and the players who are online again. */
    suspend fun refresh() {
        try {
            val names = plugin.server.onlinePlayers.map { it.name }
            val size = plugin.voteConfig.top.size.coerceIn(1, 100)
            val clock = clock
            val now = System.currentTimeMillis()
            val [places, status, held] = dbQuery {
                Triple(
                    Period.entries.associateWith { Snapshot(clock.window(it, now), VoteCountRepository.top(size, clock.window(it, now))) },
                    PartyRepository.status(),
                    VoteCountRepository.totals(names),
                )
            }
            tops.set(places)
            party = status
            held.forEach { totals[it.key] = it.value }
        } catch (e: Exception) {
            plugin.logger.warning("Could not read the votes: ${e.message}")
        }
    }

    private companion object {
        const val OFFLINE_MAX_AGE_MILLIS = 30_000L
    }

    /** A vote that was just counted changes the places, so they are read soon, once for however many come together. */
    private val pending = java.util.concurrent.atomic.AtomicBoolean()

    private fun scheduleRefresh() {
        if (!pending.compareAndSet(false, true)) return
        plugin.scope.launch {
            delay(2.seconds)
            pending.set(false)
            refresh()
        }
    }
}
