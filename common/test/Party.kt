import com.xalitoria.util.config.DatabaseConfig
import com.xalitoria.util.time.Period
import com.xalitoria.util.time.PeriodClock
import java.time.LocalDateTime
import java.time.ZoneOffset
import com.xalitoria.vote.db.tables.VoteLogTable
import org.jetbrains.exposed.v1.jdbc.selectAll
import com.xalitoria.vote.VoteFlow
import com.xalitoria.vote.VoteHost
import com.xalitoria.vote.config.RewardEntry
import com.xalitoria.vote.config.VoteConfig
import com.xalitoria.vote.db.DatabaseManager
import com.xalitoria.vote.db.DatabaseManager.dbQuery
import com.xalitoria.vote.db.repository.PartyRepository
import com.xalitoria.vote.db.repository.VoteCountRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The party counter and the leaderboard against a real SQLite file. */
class PartyCount {
    @BeforeTest
    fun connect() {
        val folder = Files.createTempDirectory("xalivote-party").toFile().also { it.deleteOnExit() }
        DatabaseManager.connect(folder, DatabaseConfig(tablePrefix = "xalivote_"))
    }

    @AfterTest
    fun disconnect() = DatabaseManager.close()

    @Test
    fun `a party starts every so many votes and the count starts over`() = runBlocking<Unit> {
        val results = (1..7).map { dbQuery { PartyRepository.record(3) } }
        assertEquals([1L, 2L, 0L, 1L, 2L, 0L, 1L], results.map { it.progress })
        assertEquals([0, 0, 1, 0, 0, 1, 0], results.map { it.started })
        assertEquals(2L, dbQuery { PartyRepository.status() }.parties)
    }

    @Test
    fun `votes that arrive at once start each party once`() = runBlocking<Unit> {
        val results = (1..40).map { async { dbQuery { PartyRepository.record(5) } } }.awaitAll()
        assertEquals(8, results.sumOf { it.started })
        val status = dbQuery { PartyRepository.status() }
        assertEquals(0L, status.progress)
        assertEquals(8L, status.parties)
    }

    @Test
    fun `lowering the votes of a party catches up without starting endlessly`() = runBlocking<Unit> {
        repeat(9) { dbQuery { PartyRepository.record(100) } }
        val result = dbQuery { PartyRepository.record(2) }
        assertEquals(5, result.started)
        assertEquals(5L, dbQuery { PartyRepository.status() }.parties)
        assertEquals(0L, result.progress)
    }

    @Test
    fun `the top is the players with the most votes, ties by name`() = runBlocking<Unit> {
        listOf("Bob", "Alice", "Bob", "Carol", "Alice", "Bob").forEach { dbQuery { VoteCountRepository.increment(it) } }
        val top = dbQuery { VoteCountRepository.top(2) }
        assertEquals(["Bob", "Alice"], top.map { it.name })
        assertEquals([1, 2], top.map { it.position })
        assertEquals([3L, 2L], top.map { it.votes })
        assertEquals(1L, dbQuery { VoteCountRepository.total("Carol") })
        assertEquals(0L, dbQuery { VoteCountRepository.total("Nobody") })
        assertEquals(["Alice", "Bob", "Carol"], dbQuery { VoteCountRepository.top(10) }.map { it.name }.sorted())
    }

    private val utc = PeriodClock(ZoneOffset.UTC)
    private fun at(text: String) = LocalDateTime.parse(text).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun vote(name: String, time: String, service: String = "site") {
        runBlocking { dbQuery { VoteCountRepository.increment(name, at(time), service) } }
    }

    @Test
    fun `every vote is logged with when it was counted and where it came from`() = runBlocking<Unit> {
        vote("Alice", "2026-06-17T10:00:00", "TopServers")
        vote("Alice", "2026-06-17T11:30:00")
        val rows = dbQuery { VoteLogTable.selectAll().map { Triple(it[VoteLogTable.playerName], it[VoteLogTable.serviceName], it[VoteLogTable.at]) } }
        assertEquals([Triple("Alice", "TopServers", at("2026-06-17T10:00:00")), Triple("Alice", "site", at("2026-06-17T11:30:00"))], rows)
        assertEquals(2L, dbQuery { VoteCountRepository.total("Alice") })
    }

    @Test
    fun `the top of a calendar period counts the votes inside it, and ties go by name`() = runBlocking<Unit> {
        val now = at("2026-06-17T12:00:00")                                   // Wednesday, week 25 of 2026
        vote("Bob", "2026-06-17T01:00:00"); vote("Bob", "2026-06-17T02:00:00")  // today
        vote("Alice", "2026-06-17T03:00:00"); vote("Alice", "2026-06-15T03:00:00")  // today, and Monday of this week
        vote("Carol", "2026-06-14T23:59:59")                                    // Sunday: last week, this month
        vote("Dave", "2026-05-31T23:59:59"); vote("Dave", "2026-01-01T00:00:00")  // last month, this year
        vote("Erin", "2025-12-31T23:59:59")                                     // last year
        suspend fun top(period: Period) = dbQuery { VoteCountRepository.top(10, utc.window(period, now)) }.map { it.name to it.votes }
        assertEquals([("Bob" to 2L), ("Alice" to 1L)], top(Period.DAY))
        assertEquals([("Alice" to 2L), ("Bob" to 2L)], top(Period.WEEK), "Monday's vote is in the week; ties by name")
        assertEquals([("Alice" to 2L), ("Bob" to 2L), ("Carol" to 1L)], top(Period.MONTH))
        assertEquals([("Alice" to 2L), ("Bob" to 2L), ("Dave" to 2L), ("Carol" to 1L)], top(Period.YEAR))
        assertEquals(["Alice", "Bob", "Carol", "Dave", "Erin"], dbQuery { VoteCountRepository.top(10) }.map { it.name }.sorted(), "all of time is the totals")
        assertEquals([1, 2], dbQuery { VoteCountRepository.top(2, utc.window(Period.DAY, now)) }.map { it.position })
        assertEquals(1, dbQuery { VoteCountRepository.top(1, utc.window(Period.YEAR, now)) }.size)
    }

    @Test
    fun `a rolling period looks back from now to the minute`() = runBlocking<Unit> {
        val now = at("2026-06-17T12:00:00")
        vote("Alice", "2026-06-16T12:00:00")  // exactly 24 hours ago: in
        vote("Bob", "2026-06-16T11:59:59")    // a second more: out of the day, in the week
        vote("Carol", "2026-05-18T12:00:00")  // 30 days ago: in the month
        vote("Dave", "2026-05-18T11:59:59")   // out of the month
        suspend fun names(period: Period) = dbQuery { VoteCountRepository.top(10, utc.window(period, now)) }.map { it.name }
        assertEquals(["Alice"], names(Period.ROLLING_DAY))
        assertEquals(["Alice", "Bob"], names(Period.ROLLING_WEEK))
        assertEquals(["Alice", "Bob", "Carol"], names(Period.ROLLING_MONTH))
        assertEquals(["Alice", "Bob", "Carol", "Dave"], names(Period.ROLLING_YEAR))
    }

    @Test
    fun `the votes of a player in every period come from one read`() = runBlocking<Unit> {
        val now = at("2026-06-17T12:00:00")
        vote("Alice", "2026-06-17T03:00:00"); vote("Alice", "2026-06-15T03:00:00"); vote("Alice", "2026-06-01T00:00:00"); vote("Alice", "2025-12-31T23:00:00")
        vote("Bob", "2026-06-17T03:00:00")
        val votes = dbQuery { VoteCountRepository.votesIn("Alice", utc, now) }
        assertEquals(1L, votes[Period.DAY])
        assertEquals(2L, votes[Period.WEEK])
        assertEquals(3L, votes[Period.MONTH])
        assertEquals(3L, votes[Period.YEAR])
        assertEquals(1L, votes[Period.ROLLING_DAY])
        assertEquals(4L, votes[Period.ALL])
        assertEquals(Period.entries.toSet(), votes.keys)
        assertEquals(0L, dbQuery { VoteCountRepository.votesIn("Nobody", utc, now) }.getValue(Period.YEAR))
    }
}

/** What a vote does, on a host that only records. */
class Flow {
    private class Host(override var party: VoteConfig.Party, override val rewards: Map<String, RewardEntry> = mapOf()) : VoteHost {
        val online = mutableSetOf<String>()
        val ran = mutableListOf<String>()
        val started = mutableListOf<Long>()
        val totals = mutableMapOf<String, Long>()
        var players = listOf<String>()

        override fun isOnline(playerName: String) = playerName in online
        override fun partyPlayers() = players
        override fun console(command: String) { ran += command }
        override fun voucherCommand(id: String, amount: Int) = "give $id $amount {player}"
        override fun counted(playerName: String, total: Long) { totals[playerName] = total }
        override fun partyStarted(number: Long) { started += number }
        override fun info(message: String) {}
    }

    @BeforeTest
    fun connect() {
        val folder = Files.createTempDirectory("xalivote-flow").toFile().also { it.deleteOnExit() }
        DatabaseManager.connect(folder, DatabaseConfig(tablePrefix = "xalivote_"))
    }

    @AfterTest
    fun disconnect() = DatabaseManager.close()

    @Test
    fun `a vote for someone online is rewarded now, one for someone offline when they join`() = runBlocking<Unit> {
        val rewards = mapOf("a" to RewardEntry(commands = ["say hi {player}"], vouchers = mapOf("crate" to 2)))
        val host = Host(VoteConfig.Party(), rewards).also { it.online += "Alice" }
        val flow = VoteFlow(host)
        flow.process("Alice", "site", "")
        assertEquals(["say hi Alice", "give crate 2 Alice"], host.ran)

        host.ran.clear()
        flow.process("Bob", "site", "")
        assertTrue(host.ran.isEmpty())
        // Claiming while still offline leaves pending votes intact; claiming once online dispenses them.
        flow.claim("Bob")
        assertTrue(host.ran.isEmpty())
        host.online += "Bob"
        flow.claim("Bob")
        assertEquals(["say hi Bob", "give crate 2 Bob"], host.ran)
        assertEquals(1L, host.totals["Bob"])
    }

    @Test
    fun `a party runs the once commands once and the commands for every player`() = runBlocking<Unit> {
        val party = VoteConfig.Party(enabled = true, votes = 2, commands = ["gift {player} {party}"], once = ["say party {party} of {votes}"])
        val host = Host(party).also { it.players = ["Alice", "Bob"] }
        val flow = VoteFlow(host)
        flow.process("Alice", "site", "")
        assertTrue(host.ran.isEmpty())
        flow.process("Bob", "site", "")
        assertEquals(["say party 1 of 2", "gift Alice 1", "gift Bob 1"], host.ran)
        assertEquals([1L], host.started)
    }

    @Test
    fun `a party that another server started runs the commands only and deduplicates replays`() = runBlocking<Unit> {
        val party = VoteConfig.Party(enabled = true, votes = 2, commands = ["gift {player}"], once = ["say once"])
        val host = Host(party).also { it.players = ["Alice"] }
        val flow = VoteFlow(host)
        flow.joinParty(4)
        flow.joinParty(4)
        assertEquals(["gift Alice"], host.ran)
        host.party = party.copy(enabled = false)
        host.ran.clear()
        flow.joinParty(5)
        assertTrue(host.ran.isEmpty())
    }

    @Test
    fun `a node with no rewards configured queues online votes and does not steal pending votes`() = runBlocking<Unit> {
        val proxyHost = Host(VoteConfig.Party(), rewards = emptyMap()).also { it.online += "Bob" }
        val gameHost = Host(VoteConfig.Party(), rewards = mapOf("a" to RewardEntry(commands = ["give {player} diamond"])))
        // Even while Bob is online on the rewardless proxy/lobby, the vote is queued for a rewarding gameplay server.
        VoteFlow(proxyHost).process("Bob", "site", "")
        VoteFlow(proxyHost).claim("Bob")
        assertTrue(proxyHost.ran.isEmpty())
        gameHost.online += "Bob"
        VoteFlow(gameHost).claim("Bob")
        assertEquals(["give Bob diamond"], gameHost.ran)
    }

    @Test
    fun `a name no player can have is not counted and runs nothing`() = runBlocking<Unit> {
        val rewards = mapOf("a" to RewardEntry(commands = ["give {player} stone"]))
        val host = Host(VoteConfig.Party(), rewards)
        val flow = VoteFlow(host)
        for (name in listOf("@a", "*", "**", "-s", "--all", "Steve diamond 64", "<click:run_command:/op me>x", "a".repeat(33), "")) {
            host.online += name
            assertEquals(0L, flow.process(name, "site", ""), name)
        }
        assertTrue(host.ran.isEmpty() && host.totals.isEmpty())
        assertEquals(1L, flow.process(".Bedrock_Steve", "site", ""))
    }

    @Test
    fun `no party is counted while it is off`() = runBlocking<Unit> {
        val host = Host(VoteConfig.Party(enabled = false, votes = 1, commands = ["x"]))
        repeat(3) { VoteFlow(host).process("Alice", "site", "") }
        assertEquals(0L, dbQuery { PartyRepository.status() }.progress)
    }
}
