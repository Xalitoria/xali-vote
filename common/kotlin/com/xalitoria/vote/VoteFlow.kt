package com.xalitoria.vote

import com.xalitoria.vote.config.RewardEntry
import com.xalitoria.vote.config.VoteConfig
import com.xalitoria.vote.db.DatabaseManager.dbQuery
import com.xalitoria.vote.db.repository.PartyRepository
import com.xalitoria.vote.db.repository.VoteCountRepository
import com.xalitoria.vote.db.repository.VoteRepository

/** What [VoteFlow] needs of the platform it runs on. Everything here may be asked from any thread. */
interface VoteHost {
    /** The rewards, as they are now. */
    val rewards: Map<String, RewardEntry>

    /** The party, as it is now: the proxy's where the proxy shares it, else this configuration's. */
    val party: VoteConfig.Party

    fun isOnline(playerName: String): Boolean

    /** The players the party's `commands` run for here. A proxy that leaves them to the servers answers none. */
    fun partyPlayers(): List<String>

    /** Runs [command] as the console, which has `{player}` filled in already. */
    fun console(command: String)

    /** The command that gives [amount] of voucher [id], or null where nothing can. */
    fun voucherCommand(id: String, amount: Int): String?

    /** A player now has [total] votes, which a platform keeps for what it answers from memory. */
    fun counted(playerName: String, total: Long) {}

    /** A vote for [playerName] on [serviceName] was counted as vote #[total]. */
    fun voted(playerName: String, serviceName: String, total: Long) {}

    /** Party number [number] started here, which a platform tells the others. */
    fun partyStarted(number: Long) {}

    fun info(message: String)
}

/** What happens to a vote, the same on the proxy and on a server. */
class VoteFlow(private val host: VoteHost) {
    /** Party numbers already executed on this node, preventing duplicate/replayed party frames from double-rewarding. */
    private val seenParties = object : LinkedHashMap<Long, Boolean>(MAX_SEEN_PARTIES + 1, 0.75f, false) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, Boolean>): Boolean = size > MAX_SEEN_PARTIES
    }

    private fun markParty(number: Long): Boolean = synchronized(seenParties) {
        if (seenParties.containsKey(number)) return false
        seenParties[number] = true
        true
    }

    private fun hasRewards(): Boolean = host.rewards.values.any { it.commands.isNotEmpty() || it.vouchers.isNotEmpty() }

    /**
     * Counts a vote for [playerName], gives the rewards now if they are online and else queues them for when they join, and counts it
     * toward the party. Returns the player's number of votes.
     */
    suspend fun process(playerName: String, serviceName: String, address: String): Long {
        // The name is what someone typed on a vote site, and it goes into console commands, messages and placeholders.
        if (!PLAYER_NAME.matches(playerName)) {
            host.info("Ignored a vote from $serviceName for a name no player can have")
            return 0
        }
        return kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
            val party = host.party
            // Rewardless nodes (e.g., Velocity proxy or lobby) must always queue the vote so a gameplay server can dispense it.
            val onlineBefore = hasRewards() && host.isOnline(playerName)
            val [number, counted, queued] = dbQuery {
                val number = VoteCountRepository.increment(playerName, serviceName = serviceName)
                val partyResult = if (party.enabled) PartyRepository.record(party.votes) else null
                if (!onlineBefore) {
                    VoteRepository.save(playerName, serviceName, address, number)
                }
                Triple(number, partyResult, !onlineBefore)
            }
            host.counted(playerName, number)
            host.voted(playerName, serviceName, number)
            if (!queued) {
                if (host.isOnline(playerName)) {
                    resolve(number).forEach { dispatch(playerName, it) }
                } else {
                    dbQuery { VoteRepository.save(playerName, serviceName, address, number) }
                }
            }
            host.info("Vote #$number: $playerName from $serviceName")
            if (counted != null && counted.started > 0) {
                // The numbers of the parties this vote set off, which end with the last.
                for (index in 0 until counted.started) startParty(counted.lastNumber - counted.started + 1 + index, party)
            }
            number
        }
    }

    /**
     * Gives the rewards of the votes that were queued for [playerName] while they were offline.
     * Nodes with no rewards configured (such as a Velocity proxy or non-rewarding lobby) leave pending rows untouched.
     */
    suspend fun claim(playerName: String) {
        if (!PLAYER_NAME.matches(playerName)) return
        if (!hasRewards() || !host.isOnline(playerName)) return
        kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
            if (!host.isOnline(playerName)) return@withContext
            val numbers = dbQuery { VoteRepository.claimAll(playerName) }
            if (numbers.isEmpty()) return@withContext
            host.info("Dispensing rewards for ${numbers.size} pending vote(s) to $playerName")
            numbers.flatMap(::resolve).forEach { dispatch(playerName, it) }
        }
    }

    /** Runs the commands of party number [number] for the players here: what a server does when another one started it. */
    fun joinParty(number: Long) {
        val party = host.party
        if (!party.enabled || !markParty(number)) return
        runCommands(number, party)
    }

    private fun startParty(number: Long, party: VoteConfig.Party) {
        if (!markParty(number)) return
        host.info("Vote party #$number: ${party.votes} votes counted")
        party.once.forEach { host.console(fill(it, number, party)) }
        runCommands(number, party)
        host.partyStarted(number)
    }

    private fun runCommands(number: Long, party: VoteConfig.Party) {
        for (player in host.partyPlayers()) {
            if (!PLAYER_NAME.matches(player)) continue
            party.commands.forEach { host.console(fill(it, number, party).withPlayer(player)) }
        }
    }

    private fun fill(command: String, number: Long, party: VoteConfig.Party) =
        command.replace("{party}", number.toString()).replace("{votes}", party.votes.toString())

    private fun resolve(number: Long): List<String> = resolveCommands(number, host.rewards, host::voucherCommand)

    private fun dispatch(playerName: String, command: String) = host.console(command.withPlayer(playerName))

    private companion object {
        const val MAX_SEEN_PARTIES = 128

        /** A name of Java or Bedrock: optional single Bedrock prefix followed by 3 to 24 letters, digits or `_`. */
        val PLAYER_NAME = Regex("^[.*+~!-]?[A-Za-z0-9_]{3,24}$")
    }
}
