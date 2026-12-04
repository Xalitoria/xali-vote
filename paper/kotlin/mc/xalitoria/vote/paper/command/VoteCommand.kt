package mc.xalitoria.vote.paper.command

import java.util.Locale
import com.mojang.brigadier.arguments.IntegerArgumentType
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.context.CommandContext
import com.xalitoria.util.bukkit.runOwned
import com.xalitoria.util.bukkit.runTask
import com.xalitoria.util.bukkit.suggestMatching
import com.xalitoria.util.bukkit.visiblePlayerNames
import com.xalitoria.util.message.PageMeta
import com.xalitoria.util.message.Pager
import com.xalitoria.util.message.SafeFiller
import com.xalitoria.util.message.fail
import com.xalitoria.util.message.info
import com.xalitoria.util.message.pass
import com.xalitoria.util.message.send
import com.xalitoria.util.message.toComponent
import com.xalitoria.util.time.Period
import com.xalitoria.vote.db.DatabaseManager.dbQuery
import com.xalitoria.vote.db.repository.VoteCountRepository
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import kotlinx.coroutines.launch
import mc.xalitoria.vote.paper.XaliVote
import mc.xalitoria.vote.paper.data.MessageConfig
import mc.xalitoria.vote.paper.external.ShippedMenus
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.event.HoverEvent
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

/**
 * `/xalivote`, also `/vote`: where to vote, the top voters, the party, and a player's votes. Whatever reads the database runs off the
 * region thread and answers when it has the result.
 */
class VoteCommand(private val plugin: XaliVote) {
    val label = "xalivote"
    val aliases = listOf("vote", "xvote", "votes", "xvotes")
    val description = "Vote for the server"

    private val msg get() = plugin.messages

    fun builder(): LiteralArgumentBuilder<CommandSourceStack> = Commands.literal(label)
        .requires { it.sender.hasPermission(USE) }
        .executes { run(it) { sender -> home(sender) } }
        .then(Commands.literal("links").executes { run(it) { sender -> links(sender) } })
        .then(Commands.literal("menu").executes { run(it) { sender -> menu(sender) } })
        .then(Commands.literal("top")
            .executes { run(it) { sender -> top(sender, null, null) } }
            .then(Commands.argument("page", IntegerArgumentType.integer(1))
                .executes { run(it) { sender -> top(sender, null, it.getArgument("page", Int::class.java)) } },
            )
            .then(Commands.argument("period", StringArgumentType.word())
                .suggests { _, builder ->
                    Period.entries.map { it.key }.filter { it.startsWith(builder.remaining, ignoreCase = true) }.forEach(builder::suggest)
                    builder.buildFuture()
                }
                .executes { run(it) { sender ->
                    val raw = it.getArgument("period", String::class.java)
                    val parsed = Period.parse(raw)
                    if (parsed == null) sender fail fill(msg.unknownPeriod, "period" to raw)
                    else top(sender, parsed, 1)
                } }
                .then(Commands.argument("page", IntegerArgumentType.integer(1))
                    .executes { run(it) { sender ->
                        val raw = it.getArgument("period", String::class.java)
                        val parsed = Period.parse(raw)
                        if (parsed == null) sender fail fill(msg.unknownPeriod, "period" to raw)
                        else top(sender, parsed, it.getArgument("page", Int::class.java))
                    } },
                ),
            ),
        )
        .then(Commands.literal("party").executes { run(it) { sender -> party(sender) } })
        .then(Commands.literal("stats")
            .executes { run(it) { sender -> stats(sender, null) } }
            .then(Commands.argument("player", StringArgumentType.word())
                .suggests { context, builder ->
                    plugin.server.visiblePlayerNames(context.source.sender)
                        .filter { it.startsWith(builder.remaining, ignoreCase = true) }.forEach(builder::suggest)
                    builder.buildFuture()
                }
                .executes { run(it) { sender -> stats(sender, it.getArgument("player", String::class.java)) } },
            ),
        )
        .then(Commands.literal("admin")
            .requires { it.sender.hasPermission(ADMIN) }
            .then(Commands.literal("menus").then(Commands.literal("reset")
                .executes { run(it) { sender -> resetMenus(sender, null) } }
                .then(Commands.argument("menu", StringArgumentType.word())
                    .suggests { _, builder -> builder.suggestMatching(ShippedMenus.NAMES) }
                    .executes { run(it) { sender -> resetMenus(sender, it.getArgument("menu", String::class.java)) } },
                ),
            )),
        )
        .then(Commands.literal("reload")
            .requires { it.sender.hasPermission(ADMIN) }
            .executes { run(it) { sender -> reload(sender) } },
        )

    private fun run(context: CommandContext<CommandSourceStack>, block: (CommandSender) -> Unit): Int {
        block(context.source.sender)
        return 1
    }

    /** The menu if there is one for a player, else the list. */
    private fun home(sender: CommandSender) {
        val player = sender as? Player
        if (player != null && plugin.menu?.openVote(player) == true) return
        links(sender)
    }

    private fun menu(sender: CommandSender) {
        val player = sender as? Player ?: return links(sender)
        if (plugin.menu?.openVote(player) != true) {
            sender info msg.noMenu
            links(sender)
        }
    }

    private fun sendLine(sender: CommandSender, text: String) {
        if (text.isNotBlank()) sender send text
    }

    private fun links(sender: CommandSender) {
        val links = plugin.links
        if (links.isEmpty()) return sender fail msg.noLinks
        val command = "$label links"
        sendLine(sender, msg.linksHeader(filler, links.size, label, command))
        for (link in links) {
            val base = if (msg.linkLine.isBlank()) "" else fillAdmin(msg.linkLine, "name" to link.name, "url" to link.url, "description" to link.description, "count" to links.size, "label" to label, "command" to command)
            val desc = if (link.description.isBlank() || msg.linkDescription.isBlank()) "" else fillAdmin(msg.linkDescription, "name" to link.name, "url" to link.url, "description" to link.description, "count" to links.size, "label" to label, "command" to command)
            val text = base + desc
            if (text.isBlank()) continue
            val hover = if (msg.linkHover.isBlank()) "" else fillAdmin(msg.linkHover, "name" to link.name, "url" to link.url, "description" to link.description, "count" to links.size, "label" to label, "command" to command)
            val component = text.toComponent().clickEvent(ClickEvent.openUrl(link.url))
            sender.sendMessage(if (hover.isBlank()) component else component.hoverEvent(HoverEvent.showText(hover.toComponent())))
        }
        sendLine(sender, msg.linksFooter(filler, links.size, label, command))
    }

    /** The menu for a player when no [period] or [page] is asked for and there is one (it is of all time), else the list in chat. */
    private fun top(sender: CommandSender, period: Period?, page: Int?) {
        val player = sender as? Player
        if (period == null && page == null && player != null && plugin.menu?.openTop(player) == true) return
        val activePeriod = period ?: Period.ALL
        val places = plugin.board.top(activePeriod)
        val perPage = plugin.voteConfig.top.perPage.coerceAtLeast(1)
        val pager = Pager(perPage = perPage, currentPage = page ?: 1, elements = places.toTypedArray())
        pager.currentPage = (page ?: 1).coerceIn(1, pager.totalPages)
        val context = MessageConfig.TopContext(
            page = PageMeta.of(pager),
            period = msg.period(activePeriod),
            periodKey = activePeriod.key,
            label = label,
            command = "$label top ${activePeriod.key}",
        )
        sendLine(sender, msg.topHeader(filler, context, explicitPeriod = period != null))
        if (places.isEmpty()) {
            sendLine(sender, msg.topEmpty(filler, context))
            sendLine(sender, msg.topFooter(filler, context))
            return
        }
        for (place in pager.getPage()) {
            sendLine(sender, msg.topLine(filler, place.position, place.name, place.votes, context))
        }
        if (player != null) {
            places.firstOrNull { it.name.equals(player.name, ignoreCase = true) }?.let { mine ->
                sendLine(sender, msg.topYours(filler, mine.position, mine.name, mine.votes, context))
            }
        }
        sendLine(sender, msg.topFooter(filler, context))
    }

    private fun party(sender: CommandSender) {
        val party = plugin.party
        if (!party.enabled) return sender info msg.partyOff
        val status = plugin.board.party
        val context = MessageConfig.PartyContext(
            progress = status.progress,
            votes = party.votes,
            remaining = (party.votes - status.progress).coerceAtLeast(0),
            parties = status.parties,
            label = label,
            command = "$label party",
        )
        sendLine(sender, msg.partyHeader(filler, context))
        sendLine(sender, msg.partyProgress(filler, context))
        sendLine(sender, msg.partyFooter(filler, context))
    }

    private fun stats(sender: CommandSender, name: String?) {
        val target = name ?: (sender as? Player)?.name ?: return sender fail msg.notPlayer
        plugin.scope.launch {
            try {
                val clock = plugin.voteConfig.top.clock()
                val byPeriod = dbQuery { VoteCountRepository.votesIn(target, clock) }
                val total = byPeriod[Period.ALL] ?: 0L
                if (total == 0L && name != null) sender fail fill(msg.unknownPlayer, "name" to name, "player" to name, "label" to label)
                else {
                    val values = MessageConfig.StatsValues(
                        name = target,
                        votes = total,
                        position = plugin.board.position(target),
                        day = byPeriod[Period.DAY] ?: 0L,
                        week = byPeriod[Period.WEEK] ?: 0L,
                        month = byPeriod[Period.MONTH] ?: 0L,
                        year = byPeriod[Period.YEAR] ?: 0L,
                        rollingDay = byPeriod[Period.ROLLING_DAY] ?: 0L,
                        rollingWeek = byPeriod[Period.ROLLING_WEEK] ?: 0L,
                        rollingMonth = byPeriod[Period.ROLLING_MONTH] ?: 0L,
                        rollingYear = byPeriod[Period.ROLLING_YEAR] ?: 0L,
                        label = label,
                        command = "$label stats $target",
                    )
                    sendLine(sender, msg.stats(filler, values))
                }
            } catch (e: Exception) {
                plugin.logger.warning("Could not read the votes of $target: ${e.message}")
                sender fail msg.databaseFailed
            }
        }
    }

    /** Puts the shipped menu [name], or every one, back over what is in the plugin's folder, and has XaliMenu read the menus again. */
    private fun resetMenus(sender: CommandSender, name: String?) {
        val hook = plugin.menu ?: return run { sender fail msg.menusUnavailable }
        val menu = name?.let { ShippedMenus.current(it.lowercase()) }
        if (menu != null && menu !in ShippedMenus.NAMES) {
            sender fail fill(msg.menusUnknown, "name" to name, "menus" to ShippedMenus.NAMES.joinToString())
            return
        }
        val written = hook.resetMenus(menu)
        // Registering the folder again is what has XaliMenu read it, which it does on the global thread. With nothing written
        // too: what XaliMenu has loaded may be older than the files.
        plugin.runTask {
            hook.registerMenus()
            sender.runOwned(plugin) {
                if (written.isEmpty()) sender info msg.menusCurrent
                else sender pass fill(msg.menusReset, "menus" to written.joinToString())
            }
        }
    }

    private fun reload(sender: CommandSender) {
        try {
            plugin.reload()
            sender pass fill(
                msg.reloaded,
                "links" to plugin.links.size,
                "party" to if (plugin.party.enabled) "every ${plugin.party.votes} votes" else "off",
                "proxy" to if (plugin.proxyActive) "linked" else "not linked",
            )
        } catch (e: Exception) {
            sender fail fill(msg.reloadFailed, "error" to e.message.orEmpty())
        }
    }

    /**
     * [template] with the values filled in, text made harmless: numbers are written grouped, and a template can pick a plural
     * (`{votes|plural:vote,votes}`).
     */
    private fun fill(template: String, vararg values: Pair<String, Any?>) = filler.fill(template, *values)

    /** [fill] for values the administrator wrote (a link, a period's name), which keep their formatting. */
    private fun fillAdmin(template: String, vararg values: Pair<String, Any?>) =
        filler.fillExcept(template, values.mapTo(HashSet()) { it.first }, *values)

    private val filler = SafeFiller(Locale.ROOT)

    companion object {
        const val USE = "xalivote.use"
        const val ADMIN = "xalivote.admin"
    }
}
