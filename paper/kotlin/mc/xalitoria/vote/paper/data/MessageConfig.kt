package mc.xalitoria.vote.paper.data

import com.xalitoria.util.strings.PageMeta
import com.xalitoria.util.strings.SafeFiller
import com.xalitoria.util.time.Period
import kotlinx.serialization.Serializable
import com.xalitoria.util.strings.CommandMessages
import com.xalitoria.util.strings.Heading
import com.xalitoria.util.strings.PeriodLabels

/** What every heading starts with: the same colors in every Xali plugin. */
private const val HEAD = "${Heading.PREFIX}VOTE${Heading.SUFFIX}"

/** Strips characters that could break out of a quoted MiniMessage click argument such as `<click:run_command:'/{command}'>`. */
private fun sanitizeCommand(command: String): String = command.filterNot { it in "'\"\\<>\r\n" }

/** `messages.yml`: what the commands say. Colors, hex and MiniMessage work; `{name}`, `{url}`, `{command}` and the like are filled in. */
@Serializable
data class MessageConfig(
    val linksHeader: String = "$HEAD &dVote for the server, every site counts:",
    val linkLine: String = "&7» &d{name}",
    val linkDescription: String = " &7- {description}",
    val linkHover: String = "&7Click to open &f{url}",
    val linksFooter: String = "",
    val noLinks: String = "There is nowhere to vote yet.",
    val linkOpened: String = "&aOpen it here: &f{url}",
    val topHeader: String = "$HEAD &dTop voters",
    val topHeaderPeriod: String = "$HEAD &dTop voters, {period}",
    val periodDay: String = PeriodLabels.DAY,
    val periodWeek: String = PeriodLabels.WEEK,
    val periodMonth: String = PeriodLabels.MONTH,
    val periodYear: String = PeriodLabels.YEAR,
    val periodRollingDay: String = PeriodLabels.ROLLING_DAY,
    val periodRollingWeek: String = PeriodLabels.ROLLING_WEEK,
    val periodRollingMonth: String = PeriodLabels.ROLLING_MONTH,
    val periodRollingYear: String = PeriodLabels.ROLLING_YEAR,
    val periodAll: String = PeriodLabels.ALL,
    val topLine: String = "&d#{position} &f{name} &7- {votes|number} {votes|plural:vote,votes}",
    val topEmpty: String = "Nobody has voted yet.",
    val topYours: String = "",
    val topFooter: String = "",
    val votes: String = "&f{name} &7has voted &f{votes|number} &7{votes|plural:time,times}.",
    val partyHeader: String = "$HEAD &dVote party",
    val partyProgress: String = "&7{progress|number} of {votes|number} votes counted, &f{remaining|number} &7to go. Parties so far: &f{parties|number}.",
    val partyFooter: String = "",
    val partyOff: String = "There is no vote party on this server.",
    val noMenu: String = "There is no menu, so here is the list instead.",
    val menusReset: String = CommandMessages.MENUS_RESET,
    val menusCurrent: String = CommandMessages.MENUS_CURRENT,
    val menusUnknown: String = CommandMessages.MENUS_UNKNOWN_BY_NAME,
    val menusUnavailable: String = "The menus are not turned on, or XaliMenu is not installed.",
    val notPlayer: String = CommandMessages.PLAYER_ONLY,
    val unknownPlayer: String = "{name} has never voted.",
    val unknownPeriod: String = CommandMessages.UNKNOWN_PERIOD,
    val databaseFailed: String = "Could not read the votes; see the console.",
    val reloaded: String = "Configuration reloaded: {links|number} {links|plural:link,links}, party {party}, proxy {proxy}.",
    val reloadFailed: String = "The configuration was not reloaded: {error}",
) {
    /** Shared placeholder context for `/vote top` (`top-header`, `top-header-period`, `top-line`, `top-empty`, `top-yours`, `top-footer`). */
    data class TopContext(
        val page: PageMeta,
        val period: String,
        val periodKey: String = "",
        val label: String = "",
        val command: String = "",
    ) {
        internal fun fill(filler: SafeFiller, template: String, vararg extra: Pair<String, Any?>): String {
            if (template.isBlank()) return ""
            return filler.fillPageExcept(
                template,
                RAW_KEYS,
                page,
                command,
                "period"     to period,
                "period_key" to periodKey,
                "label"      to label,
                *extra,
            )
        }

        companion object {
            private val RAW_KEYS = setOf("period")
        }
    }

    /** Shared placeholder context for `/vote party` (`party-header`, `party-progress`, `party-footer`). */
    data class PartyContext(
        val progress: Long,
        val votes: Int,
        val remaining: Long,
        val parties: Long,
        val label: String = "",
        val command: String = "",
    ) {
        internal fun fill(filler: SafeFiller, template: String): String {
            if (template.isBlank()) return ""
            return filler.fillExcept(
                template,
                RAW_KEYS,
                "progress"  to progress,
                "votes"     to votes,
                "remaining" to remaining,
                "parties"   to parties,
                "label"   to label,
                "command" to sanitizeCommand(command),
            )
        }

        companion object {
            private val RAW_KEYS = setOf("command")
        }
    }

    /** Shared placeholder values for `/vote stats` (`votes`). */
    data class StatsValues(
        val name: String,
        val votes: Long,
        val position: Int = 0,
        val day: Long = 0,
        val week: Long = 0,
        val month: Long = 0,
        val year: Long = 0,
        val rollingDay: Long = 0,
        val rollingWeek: Long = 0,
        val rollingMonth: Long = 0,
        val rollingYear: Long = 0,
        val label: String = "",
        val command: String = "",
    ) {
        internal fun fill(filler: SafeFiller, template: String): String {
            if (template.isBlank()) return ""
            return filler.fillExcept(
                template,
                RAW_KEYS,
                "name"     to name,
                "player"   to name,
                "votes"    to votes,
                "position" to (if (position > 0) position else ""),
                "day"   to day,
                "week"  to week,
                "month" to month,
                "year"  to year,
                "rolling_day"   to rollingDay,
                "rolling_week"  to rollingWeek,
                "rolling_month" to rollingMonth,
                "rolling_year"  to rollingYear,
                "label"   to label,
                "command" to sanitizeCommand(command),
            )
        }

        companion object {
            private val RAW_KEYS = setOf("command")
        }
    }

    fun linksHeader(filler: SafeFiller, count: Int, label: String = "", command: String = ""): String =
        if (linksHeader.isBlank()) "" else filler.fillExcept(
            linksHeader,
            setOf("command"),
            "count"   to count,
            "label"   to label,
            "command" to sanitizeCommand(command),
        )

    fun linksFooter(filler: SafeFiller, count: Int, label: String = "", command: String = ""): String =
        if (linksFooter.isBlank()) "" else filler.fillExcept(
            linksFooter,
            setOf("command"),
            "count"   to count,
            "label"   to label,
            "command" to sanitizeCommand(command),
        )

    fun topHeader(filler: SafeFiller, context: TopContext, explicitPeriod: Boolean): String =
        context.fill(filler, if (explicitPeriod) topHeaderPeriod else topHeader)

    fun topLine(filler: SafeFiller, position: Int, name: String, votes: Long, context: TopContext): String = context.fill(
        filler,
        topLine,
        "position" to position,
        "name"     to name,
        "player"   to name,
        "votes"    to votes,
    )

    fun topEmpty(filler: SafeFiller, context: TopContext): String = context.fill(filler, topEmpty)

    fun topYours(filler: SafeFiller, position: Int, name: String, votes: Long, context: TopContext): String = context.fill(
        filler,
        topYours,
        "position" to position,
        "name"     to name,
        "player"   to name,
        "votes"    to votes,
    )

    fun topFooter(filler: SafeFiller, context: TopContext): String = context.fill(filler, topFooter)

    fun partyHeader(filler: SafeFiller, context: PartyContext): String = context.fill(filler, partyHeader)
    fun partyProgress(filler: SafeFiller, context: PartyContext): String = context.fill(filler, partyProgress)
    fun partyFooter(filler: SafeFiller, context: PartyContext): String = context.fill(filler, partyFooter)

    fun stats(filler: SafeFiller, values: StatsValues): String = values.fill(filler, votes)

    /** How the top of [period] is named in its heading. */
    fun period(period: Period): String = when (period) {
        Period.DAY -> periodDay
        Period.WEEK -> periodWeek
        Period.MONTH -> periodMonth
        Period.YEAR -> periodYear
        Period.ROLLING_DAY -> periodRollingDay
        Period.ROLLING_WEEK -> periodRollingWeek
        Period.ROLLING_MONTH -> periodRollingMonth
        Period.ROLLING_YEAR -> periodRollingYear
        Period.ALL -> periodAll
    }
}
