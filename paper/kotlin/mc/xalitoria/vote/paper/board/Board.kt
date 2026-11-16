package mc.xalitoria.vote.paper.board

import com.xalitoria.util.kotlin.parseDuration
import com.xalitoria.vote.db.DatabaseManager.dbQuery
import com.xalitoria.vote.db.repository.PartyRepository
import com.xalitoria.vote.db.repository.VoteCountRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import com.xalitoria.vote.OfflineCache
import mc.xalitoria.vote.paper.XaliVote
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.seconds

/**
 * What is answered from memory: the top voters, how far the party is, and the votes of the players (those who are online, and the
 * others as they were last read in the background). A menu, a placeholder on a scoreboard and the commands read these, so none of
 * them waits for the database. It reads them again every
 * `top.refresh`, which is how votes that another server counted show up, and straight away for a vote counted here.
 */
class Board(private val plugin: XaliVote) {
    @Volatile
    var top: List<VoteCountRepository.Place> = []
        private set

    @Volatile
    var party = PartyRepository.Status(0, 0)
        private set

    private val totals = ConcurrentHashMap<String, Long>()

    /** The votes of players who are not online here, as the database held them when it was last read in the background. */
    private val offline = OfflineCache<String, Long>(plugin.scope, { OFFLINE_MAX_AGE_MILLIS }, { name, e -> plugin.logger.warning("Could not read the votes of $name: ${e.message}") }) {
        dbQuery { VoteCountRepository.total(it) }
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
        scheduleRefresh()
    }

    fun forget(name: String) {
        totals.remove(name.lowercase())
        // What was read of them while they were away is older than what they have now.
        offline.invalidate(name)
    }

    fun start() {
        plugin.scope.launch {
            while (isActive) {
                refresh()
                offline.sweep()
                val every = runCatching { parseDuration("top.refresh", plugin.voteConfig.top.refresh) }.getOrNull()
                delay((every ?: 60.seconds).coerceAtLeast(5.seconds))
            }
        }
    }

    /** Reads the places, the party and the players who are online again. */
    suspend fun refresh() {
        try {
            val names = plugin.server.onlinePlayers.map { it.name }
            val size = plugin.voteConfig.top.size.coerceIn(1, 100)
            val [places, status, held] = dbQuery {
                Triple(VoteCountRepository.top(size), PartyRepository.status(), names.associateWith { VoteCountRepository.total(it) })
            }
            top = places
            party = status
            held.forEach { totals[it.key.lowercase()] = it.value }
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
