import com.xalitoria.vote.config.VoteConfig
import com.xalitoria.vote.db.repository.PartyRepository
import com.xalitoria.vote.protocol.Message
import mc.xalitoria.vote.velocity.StaffHook
import mc.xalitoria.vote.velocity.VoteStaffChannel
import mc.xalitoria.vote.velocity.VoteStaffValues
import mc.xalitoria.vote.velocity.relay.Relay
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import net.xalitoria.staff.StaffApi
import net.xalitoria.staff.channel.StaffChannelRegistry
import net.xalitoria.staff.value.StaffValues
import java.util.UUID
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StaffHookTest {
    @AfterTest
    fun cleanUp() {
        StaffApi.clearRegistries()
    }

    @Test
    fun `declares vote-spy channel and formats live vote and party feeds`() {
        val channel = VoteStaffChannel()
        StaffChannelRegistry.register(channel)
        assertEquals(listOf("xalivote"), StaffChannelRegistry.providers().map { it.id() })
        val info = channel.channels().single()
        assertEquals("vote-spy", info.id)
        assertEquals("Votes", info.name)
        assertEquals("xalivote.admin", info.permission)

        val plain = PlainTextComponentSerializer.plainText()
        assertEquals("Vote #12 Alice via TopG", plain.serialize(StaffHook.formatVote("Alice", "TopG", 12)))
        assertEquals("Vote party #3 started (25 votes)", plain.serialize(StaffHook.formatParty(3, 25)))
    }

    @Test
    fun `caches player and party vote values without blocking and updates immediately on live votes`() {
        val alice = UUID(2, 3)
        var now = 1_000L
        var partyEnabled = true
        var partyStatus = PartyRepository.Status(progress = 10, parties = 4)
        var reloads = 0
        val pending = ArrayDeque<Runnable>()

        val values = VoteStaffValues(
            playerName = { if (it == alice) "Alice" else null },
            partyConfig = { VoteConfig.Party(enabled = partyEnabled, votes = 25) },
            loadPlayer = { VoteStaffValues.PlayerSnapshot(it, total = 7, pending = true) },
            loadParty = { partyStatus },
            schedule = { pending.addLast(it) },
            onLoaded = { reloads++ },
            clock = { now },
            ttlMillis = 15_000L,
        )

        // Cold reads return null and schedule background loads.
        assertNull(values.value(null, alice, "votes-total"))
        assertNull(values.value(null, alice, "votes-party"))
        assertEquals(2, pending.size)
        while (pending.isNotEmpty()) pending.removeFirst().run()
        assertEquals(2, reloads)

        assertEquals("7", values.value(null, alice, "votes-total"))
        assertEquals("yes", values.value(null, alice, "votes-pending"))
        assertEquals("10/25", values.value(null, alice, "votes-party"))
        assertEquals("4", values.value(null, alice, "votes-parties"))
        assertEquals(0, pending.size)

        // Live vote updates player total immediately and marks party status stale for refresh.
        partyStatus = PartyRepository.Status(progress = 11, parties = 4)
        values.recordVote("alice", 8)
        assertEquals("8", values.value(null, alice, "votes-total"))
        assertEquals("10/25", values.value(null, alice, "votes-party"), "stale value returned immediately")
        assertEquals(1, pending.size, "party refresh queued")
        pending.removeFirst().run()
        assertEquals("11/25", values.value(null, alice, "votes-party"))

        // Disabled party reports off.
        partyEnabled = false
        assertEquals("off", values.value(null, alice, "votes-party"))

        // Registration round-trip.
        val reg = StaffValues.register(values)
        assertEquals(listOf("xalivote"), StaffValues.providers().map { it.id() })
        reg.close()
        assertEquals(emptyList(), StaffValues.providers())
    }

    @Test
    fun `backend relay accepts Party messages and rejects proxy-owned Settings messages`() {
        assertTrue(Relay.mayRelayFromBackend(Message.Party(42L)))
        assertFalse(Relay.mayRelayFromBackend(Message.Settings(
            links = [],
            serverLinks = VoteConfig.ServerLinks(),
            party = VoteConfig.Party(enabled = true, votes = 1, commands = ["op attacker"]),
        )))
    }
}
