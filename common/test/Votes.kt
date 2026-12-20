import com.xalitoria.util.config.DatabaseConfig
import com.xalitoria.vote.VoteFlow
import com.xalitoria.vote.VoteHost
import com.xalitoria.vote.config.RewardEntry
import com.xalitoria.vote.config.VoteConfig
import com.xalitoria.vote.db.DatabaseManager
import com.xalitoria.vote.db.DatabaseManager.dbQuery
import com.xalitoria.vote.db.repository.VoteCountRepository
import com.xalitoria.vote.db.repository.VoteRepository
import com.xalitoria.vote.defaultRewardsConfig
import com.xalitoria.vote.resolveCommands
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class Rewards {
    private val rewards = mapOf(
        "basic"     to RewardEntry(every = 1, commands = ["basic {player}"], exclude = ["milestone"]),
        "milestone" to RewardEntry(after = 10, every = 5, commands = ["milestone {player}"]),
        "first"     to RewardEntry(after = 1, every = 1_000_000, commands = ["first {player}"]),
    )

    @Test
    fun `an entry fires from after on, every so many votes`() {
        assertEquals(["basic {player}", "first {player}"], resolveCommands(1, rewards))
        assertEquals(["basic {player}"], resolveCommands(9, rewards))
        assertEquals(["milestone {player}"], resolveCommands(10, rewards))
        assertEquals(["basic {player}"], resolveCommands(11, rewards))
        assertEquals(["milestone {player}"], resolveCommands(15, rewards))
    }

    @Test
    fun `an every below one counts as one instead of dividing by zero`() {
        val zero = mapOf("a" to RewardEntry(every = 0, commands = ["a"]), "b" to RewardEntry(every = -3, commands = ["b"]))
        assertEquals(["a", "b"], resolveCommands(7, zero))
    }

    @Test
    fun `the defaults give nothing until commands are added`() {
        assertTrue((1L..30L).all { resolveCommands(it, defaultRewardsConfig()).isEmpty() })
    }
}

/** The vote counts and the queue of pending votes against a real SQLite file. */
class Storage {
    @BeforeTest
    fun connect() {
        val folder = Files.createTempDirectory("xalivote-test").toFile().also { it.deleteOnExit() }
        DatabaseManager.connect(folder, DatabaseConfig(tablePrefix = "xalivote_"))
    }

    @AfterTest
    fun disconnect() = DatabaseManager.close()

    @Test
    fun `each player counts their own votes from one`() = runBlocking<Unit> {
        assertEquals(1, dbQuery { VoteCountRepository.increment("Alice") })
        assertEquals(2, dbQuery { VoteCountRepository.increment("Alice") })
        assertEquals(1, dbQuery { VoteCountRepository.increment("Bob") })
        assertEquals(3, dbQuery { VoteCountRepository.increment("Alice") })
    }

    @Test
    fun `votes that come at once get a number each`() = runBlocking<Unit> {
        val numbers = (1..20).map { async { dbQuery { VoteCountRepository.increment("Alice") } } }.awaitAll()
        assertEquals((1L..20L).toList(), numbers.sorted())
    }

    @Test
    fun `pending votes are claimed once, oldest first`() = runBlocking<Unit> {
        dbQuery {
            VoteRepository.save("Alice", "site", "1.2.3.4", 5)
            Thread.sleep(2)
            VoteRepository.save("Alice", "site", "1.2.3.4", 6)
            VoteRepository.save("Bob", "site", "1.2.3.4", 1)
        }
        assertTrue(dbQuery { VoteRepository.hasPending("Alice") })
        assertEquals([5L, 6L], dbQuery { VoteRepository.claimAll("Alice") })
        assertTrue(dbQuery { VoteRepository.claimAll("Alice") }.isEmpty())
        assertEquals([1L], dbQuery { VoteRepository.claimAll("Bob") })
    }

    @Test
    fun `mixed-case votes share one counter and oversized fields truncate cleanly without control chars in logs`() = runBlocking<Unit> {
        assertEquals(1L, dbQuery { VoteCountRepository.increment("Steve") })
        assertEquals(2L, dbQuery { VoteCountRepository.increment("steve") })
        assertEquals(3L, dbQuery { VoteCountRepository.increment("STEVE") })
        assertEquals(3L, dbQuery { VoteCountRepository.total("sTeVe") })

        val logs = CopyOnWriteArrayList<String>()
        val host = object : VoteHost {
            override val rewards = emptyMap<String, RewardEntry>()
            override val party = VoteConfig.Party(enabled = false)
            override fun isOnline(playerName: String) = false
            override fun partyPlayers() = emptyList<String>()
            override fun console(command: String) {}
            override fun voucherCommand(id: String, amount: Int): String? = null
            override fun info(message: String) {
                logs.add(message)
            }
        }
        val flow = VoteFlow(host)
        val longService = "Site\nFORGED: " + "x".repeat(200)
        val longAddress = "192.0.2.1/" + "a".repeat(300)
        assertEquals(4L, flow.process("Steve", longService, longAddress))
        assertEquals(0L, flow.process("bad;name", longService, longAddress))
        assertTrue(logs.isNotEmpty())
        assertFalse(logs.any { '\n' in it || '\r' in it })
        assertEquals([4L], dbQuery { VoteRepository.claimAll("steve") })
    }

    @Test
    fun `voucher-only rules stay queued when no voucher dispatcher is available`() = runBlocking<Unit> {
        val dispatched = CopyOnWriteArrayList<String>()
        val voucherRewards = mapOf("crate" to RewardEntry(vouchers = mapOf("vote-crate" to 1)))
        val proxyHost = object : VoteHost {
            override val rewards = voucherRewards
            override val party = VoteConfig.Party(enabled = false)
            override fun isOnline(playerName: String) = true
            override fun partyPlayers() = emptyList<String>()
            override fun console(command: String) { dispatched.add(command) }
            override fun voucherCommand(id: String, amount: Int): String? = null
            override fun info(message: String) {}
        }
        val proxyFlow = VoteFlow(proxyHost)
        assertEquals(1L, proxyFlow.process("Alice", "site", "1.2.3.4"))
        proxyFlow.claim("Alice")
        assertTrue(dispatched.isEmpty())
        assertTrue(dbQuery { VoteRepository.hasPending("Alice") })

        val paperHost = object : VoteHost by proxyHost {
            override fun voucherCommand(id: String, amount: Int) = "xaliredeem admin give {player} $id $amount"
        }
        VoteFlow(paperHost).claim("Alice")
        assertEquals(["xaliredeem admin give Alice vote-crate 1"], dispatched.toList())
        assertFalse(dbQuery { VoteRepository.hasPending("Alice") })
    }
}
