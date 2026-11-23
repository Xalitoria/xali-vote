package mc.xalitoria.vote.velocity

import com.velocitypowered.api.proxy.ProxyServer
import com.xalitoria.vote.config.VoteConfig
import com.xalitoria.vote.db.DatabaseManager.dbQuery
import com.xalitoria.vote.db.repository.PartyRepository
import com.xalitoria.vote.db.repository.VoteCountRepository
import com.xalitoria.vote.db.repository.VoteRepository
import kotlinx.coroutines.runBlocking
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.xalitoria.staff.StaffApi
import net.xalitoria.staff.channel.StaffChannelInfo
import net.xalitoria.staff.channel.StaffChannelProvider
import net.xalitoria.staff.channel.StaffChannelRegistry
import net.xalitoria.staff.value.StaffValueInfo
import net.xalitoria.staff.value.StaffValueProvider
import net.xalitoria.staff.value.StaffValues
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Declares XaliVote's `vote-spy` live channel to XaliStaff on the proxy.
 */
class VoteStaffChannel : StaffChannelProvider {
    override fun id(): String = ID

    override fun channels(): List<StaffChannelInfo> = listOf(
        StaffChannelInfo.of(CHANNEL, "Votes", PERMISSION),
    )

    companion object {
        const val ID = "xalivote"
        const val CHANNEL = "vote-spy"
        const val PERMISSION = "xalivote.admin"
    }
}

/**
 * Exposes vote statistics (`{votes-total}`, `{votes-pending}`, `{votes-party}`, `{votes-parties}`) to XaliStaff's `modules.yml`.
 *
 * Reads are non-blocking: values are served from a short-TTL in-memory cache refreshed asynchronously via [schedule], and live votes
 * update the cache immediately through [recordVote] and [recordParty].
 */
class VoteStaffValues(
    private val playerName: (UUID) -> String?,
    private val partyConfig: () -> VoteConfig.Party,
    private val loadPlayer: (String) -> PlayerSnapshot = ::queryPlayer,
    private val loadParty: () -> PartyRepository.Status = ::queryParty,
    private val schedule: (Runnable) -> Unit,
    private val onLoaded: () -> Unit = { StaffValues.reload() },
    private val clock: () -> Long = System::currentTimeMillis,
    private val ttlMillis: Long = DEFAULT_TTL_MILLIS,
) : StaffValueProvider {
    data class PlayerSnapshot(val name: String, val total: Long, val pending: Boolean)

    private class CachedPlayer(val snapshot: PlayerSnapshot, val loadedAt: Long)

    private class CachedParty(val status: PartyRepository.Status, val loadedAt: Long, val stale: Boolean = false)

    private val players = ConcurrentHashMap<UUID, CachedPlayer>()
    private val playerInFlight = ConcurrentHashMap.newKeySet<UUID>()
    private val party = AtomicReference<CachedParty?>(null)
    private val partyInFlight = AtomicBoolean(false)

    override fun id(): String = VoteStaffChannel.ID

    override fun values(): List<StaffValueInfo> = VALUES

    override fun value(player: UUID, name: String): String? = when (name) {
        "votes-total" -> playerSnapshot(player)?.total?.toString()
        "votes-pending" -> playerSnapshot(player)?.let { if (it.pending) "yes" else "no" }
        "votes-party" -> {
            val cfg = partyConfig()
            if (!cfg.enabled) "off" else partySnapshot()?.let { "${it.progress}/${cfg.votes}" }
        }
        "votes-parties" -> partySnapshot()?.parties?.toString()
        else -> null
    }

    /** Updates cached vote total for any cached UUID matching [name] and invalidates party progress so the next read refreshes. */
    fun recordVote(name: String, total: Long) {
        val now = clock()
        for ([uuid, cached] in players) {
            if (cached.snapshot.name.equals(name, ignoreCase = true)) {
                players[uuid] = CachedPlayer(cached.snapshot.copy(total = total), now)
            }
        }
        // Party progress just changed; mark stale so the next refresh picks up the new count.
        party.get()?.let { party.compareAndSet(it, CachedParty(it.status, it.loadedAt, stale = true)) }
    }

    /** Marks party status stale when a party fires. */
    fun recordParty() {
        party.get()?.let { party.compareAndSet(it, CachedParty(it.status, it.loadedAt, stale = true)) }
    }

    private fun playerSnapshot(player: UUID): PlayerSnapshot? {
        val now = clock()
        val cached = players[player]
        if (cached == null || now - cached.loadedAt >= ttlMillis) {
            val name = playerName(player) ?: cached?.snapshot?.name
            if (name != null) triggerPlayerLoad(player, name, cold = cached == null)
        }
        return cached?.snapshot
    }

    private fun partySnapshot(): PartyRepository.Status? {
        val now = clock()
        val cached = party.get()
        if (cached == null || cached.stale || now - cached.loadedAt >= ttlMillis) {
            triggerPartyLoad(cold = cached == null)
        }
        return cached?.status
    }

    private fun triggerPlayerLoad(player: UUID, name: String, cold: Boolean) {
        if (!playerInFlight.add(player)) return
        try {
            schedule(Runnable {
                try {
                    val snapshot = loadPlayer(name)
                    val now = clock()
                    if (players.size > MAX_CACHED) {
                        players.entries.removeIf { now - it.value.loadedAt > EVICT_MILLIS }
                    }
                    players[player] = CachedPlayer(snapshot, now)
                    if (cold) onLoaded()
                } catch (_: Exception) {
                    // Leave cache untouched on transient DB failure.
                } finally {
                    playerInFlight.remove(player)
                }
            })
        } catch (_: Exception) {
            playerInFlight.remove(player)
        }
    }

    private fun triggerPartyLoad(cold: Boolean) {
        if (!partyInFlight.compareAndSet(false, true)) return
        try {
            schedule(Runnable {
                try {
                    party.set(CachedParty(loadParty(), clock()))
                    if (cold) onLoaded()
                } catch (_: Exception) {
                    // Leave cache untouched on transient DB failure.
                } finally {
                    partyInFlight.set(false)
                }
            })
        } catch (_: Exception) {
            partyInFlight.set(false)
        }
    }

    companion object {
        private const val DEFAULT_TTL_MILLIS = 15_000L
        private const val EVICT_MILLIS = 600_000L
        private const val MAX_CACHED = 512

        val VALUES: List<StaffValueInfo> = listOf(
            StaffValueInfo.of("votes-total", "All-time vote count of the player"),
            StaffValueInfo.of("votes-pending", "Whether the player has unclaimed offline votes"),
            StaffValueInfo.of("votes-party", "Current vote party progress (or off)"),
            StaffValueInfo.of("votes-parties", "Total vote parties triggered"),
        )

        fun queryPlayer(name: String): PlayerSnapshot = runBlocking {
            dbQuery {
                PlayerSnapshot(name, VoteCountRepository.total(name), VoteRepository.hasPending(name))
            }
        }

        fun queryParty(): PartyRepository.Status = runBlocking {
            dbQuery { PartyRepository.status() }
        }
    }
}

/**
 * Isolates all `net.xalitoria.staff.*` references for [XaliVote] so the proxy plugin runs cleanly when XaliStaff is not installed.
 */
object StaffHook {
    private var channelProvider: VoteStaffChannel? = null
    private var valueProvider: VoteStaffValues? = null

    fun register(proxy: ProxyServer, plugin: XaliVote) {
        unregister()
        val channel = VoteStaffChannel()
        val values = VoteStaffValues(
            playerName = { uuid -> proxy.getPlayer(uuid).map { it.username }.orElse(null) },
            partyConfig = { plugin.party },
            schedule = { task -> proxy.scheduler.buildTask(plugin.loader, task).schedule() },
        )
        channelProvider = channel
        valueProvider = values
        StaffChannelRegistry.register(channel)
        StaffValues.register(values)
    }

    fun unregister() {
        channelProvider?.let { StaffChannelRegistry.unregister(it) }
        channelProvider = null
        valueProvider?.let { StaffValues.unregister(it) }
        valueProvider = null
    }

    fun onVote(playerName: String, serviceName: String, total: Long) {
        valueProvider?.recordVote(playerName, total)
        try {
            if (StaffApi.hasCapability(StaffApi.CAP_CHANNELS_POST)) {
                StaffChannelRegistry.send(
                    VoteStaffChannel.CHANNEL,
                    formatVote(playerName, serviceName, total),
                    VoteStaffChannel.PERMISSION,
                    false,
                )
            }
        } catch (_: LinkageError) {
            // Older XaliStaff without proxy-side channel sends.
        }
    }

    fun onPartyStarted(number: Long, votes: Int) {
        valueProvider?.recordParty()
        try {
            if (StaffApi.hasCapability(StaffApi.CAP_CHANNELS_POST)) {
                StaffChannelRegistry.send(
                    VoteStaffChannel.CHANNEL,
                    formatParty(number, votes),
                    VoteStaffChannel.PERMISSION,
                    false,
                )
            }
        } catch (_: LinkageError) {
            // Older XaliStaff without proxy-side channel sends.
        }
    }

    fun formatVote(playerName: String, serviceName: String, total: Long): Component = Component.text()
        .append(Component.text("Vote #$total ", NamedTextColor.GREEN))
        .append(Component.text(playerName, NamedTextColor.WHITE))
        .append(Component.text(" via ", NamedTextColor.GRAY))
        .append(Component.text(serviceName, NamedTextColor.AQUA))
        .build()

    fun formatParty(number: Long, votes: Int): Component = Component.text()
        .append(Component.text("Vote party #$number ", NamedTextColor.GOLD))
        .append(Component.text("started ($votes votes)", NamedTextColor.YELLOW))
        .build()
}
