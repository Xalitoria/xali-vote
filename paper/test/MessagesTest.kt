import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.YamlConfiguration
import com.charleskorn.kaml.YamlNamingStrategy
import com.xalitoria.util.strings.PageMeta
import com.xalitoria.util.strings.SafeFiller
import com.xalitoria.util.message.toComponent
import com.xalitoria.vote.config.VoteConfig
import kotlinx.serialization.ExperimentalSerializationApi
import mc.xalitoria.vote.paper.data.MessageConfig
import mc.xalitoria.vote.paper.data.MessageConfig.PartyContext
import mc.xalitoria.vote.paper.data.MessageConfig.StatsValues
import mc.xalitoria.vote.paper.data.MessageConfig.TopContext
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MessagesTest {
    @OptIn(ExperimentalSerializationApi::class)
    private val yaml = Yaml(configuration = YamlConfiguration(
        strictMode = false,
        encodeDefaults = true,
        yamlNamingStrategy = YamlNamingStrategy.KebabCase,
    ))

    private val filler = SafeFiller(Locale.US)

    private fun collectClicks(component: Component): List<ClickEvent<*>> = buildList {
        component.clickEvent()?.let(::add)
        for (child in component.children()) addAll(collectClicks(child))
    }

    @Test
    fun `top, party, links, and stats templates share placeholders, command buttons, and blank omission`() {
        val custom = yaml.decodeFromString(
            MessageConfig.serializer(),
            """
            links-header: "&dVote ({count|number}) /{command}"
            links-footer: "&7Footer ({count|number})"
            top-header: "&dTop ({current_page}/{last_page}) <click:run_command:'/{command} {next_page}'>>></click>"
            top-header-period: "&dTop {period} <click:run_command:'/{command} {previous_page}'><<</click> {current_page}/{last_page}"
            top-line: "&d#{position} <click:run_command:'/{label} stats {player}'>&f{name}</click> &7- {votes|number}"
            top-yours: "&7You are #{position} with {votes|number} ({period})"
            top-empty: "&7No votes {period} (/{command})."
            top-footer: "<click:run_command:'/{command} {previous_page}'>Prev</click> {current_page}/{last_page} <click:run_command:'/{command} {next_page}'>Next</click>"
            party-header: "&b&lPARTY&7: &f{progress|number}/{votes|number}"
            party-progress: ""
            party-footer: "&7{remaining|number} left ({parties|number} so far)"
            votes: "&f{player} &7has &f{votes|number} &7(#{position}, today: {day|number}, week: {week|number})"
            """.trimIndent(),
        )

        assertEquals("&dVote (3) /xalivote links", custom.linksHeader(filler, 3, "xalivote", "xalivote links"))
        assertEquals("&7Footer (3)", custom.linksFooter(filler, 3, "xalivote", "xalivote links"))

        val topCtx = TopContext(
            page = PageMeta.of(25, 2, 10),
            period = "this week",
            periodKey = "week",
            label = "xalivote",
            command = "xalivote top week",
        )
        val headerClicks = collectClicks(custom.topHeader(filler, topCtx, explicitPeriod = true).toComponent())
        assertTrue(ClickEvent.runCommand("/xalivote top week 1") in headerClicks, headerClicks.toString())
        val footerClicks = collectClicks(custom.topFooter(filler, topCtx).toComponent())
        assertTrue(ClickEvent.runCommand("/xalivote top week 1") in footerClicks, footerClicks.toString())
        assertTrue(ClickEvent.runCommand("/xalivote top week 3") in footerClicks, footerClicks.toString())
        val lineClicks = collectClicks(custom.topLine(filler, 1, "Alice", 12, topCtx).toComponent())
        assertTrue(ClickEvent.runCommand("/xalivote stats Alice") in lineClicks, lineClicks.toString())
        assertEquals("&7You are #1 with 12 (this week)", custom.topYours(filler, 1, "Alice", 12, topCtx))
        assertEquals("&7No votes this week (/xalivote top week).", custom.topEmpty(filler, topCtx))

        val partyCtx = PartyContext(progress = 15, votes = 25, remaining = 10, parties = 4, label = "xalivote", command = "xalivote party")
        assertEquals("&b&lPARTY&7: &f15/25", custom.partyHeader(filler, partyCtx))
        assertEquals("", custom.partyProgress(filler, partyCtx))
        assertEquals("&710 left (4 so far)", custom.partyFooter(filler, partyCtx))

        val stats = StatsValues(
            name = "Alice",
            votes = 42,
            position = 2,
            day = 3,
            week = 12,
            month = 30,
            year = 42,
            label = "xalivote",
            command = "xalivote stats Alice",
        )
        assertEquals("&fAlice &7has &f42 &7(#2, today: 3, week: 12)", custom.stats(filler, stats))
        assertEquals(10, VoteConfig.Top().perPage)
    }
}
