package mc.xalitoria.vote.paper.external

import com.xalitoria.util.time.Period
import mc.xalitoria.vote.paper.XaliVote
import me.clip.placeholderapi.expansion.PlaceholderExpansion
import org.bukkit.OfflinePlayer

/**
 * `%xvote_...%`, answered from memory (what is known of the players who are online, and what was last read of the others), never from the database, so they are safe on a
 * scoreboard that is drawn every tick. They are also what XaliRedeem's `placeholder` condition reads, so a voucher can ask for votes.
 *
 * - `votes`: the player's votes in all. For someone who is not online the first request reads them in the background, empty until then.
 * - `votes_<period>`: their votes in that period, read in the background the same way (up to 30 seconds behind a vote counted here).
 * - `position`, `position_<period>`: their place among the top voters of that period; empty when they are not among the places kept.
 * - `top_name_<n>`, `top_votes_<n>`: place `<n>` (from 1) of the top voters. Empty past the last. `top_<period>_name_<n>` and
 *   `top_<period>_votes_<n>` are the top of a period.
 *
 * A `<period>` is on the server's clock (`top.time-zone`): `day`, `week`, `month` and `year` are the current calendar day, week (by
 * `top.week-starts-on`), month and year; `rolling_day`, `rolling_week`, `rolling_month` and `rolling_year` are the last 24 hours and the last
 * 7, 30 and 365 days; `all` is all time. The calendar tops start over at midnight.
 * - `party_progress`, `party_needed`, `party_remaining`, `parties`: the party's count, the votes that make one, those still missing and
 *   how many have been held. `party_enabled` is `true` or `false`.
 * - `links`: how many vote links there are.
 */
class VoteExpansion(private val plugin: XaliVote) : PlaceholderExpansion() {
    override fun getIdentifier() = "xvote"
    override fun getAuthor() = "Xalitoria"
    override fun getVersion() = plugin.pluginMeta.version
    override fun persist() = true

    override fun onRequest(player: OfflinePlayer?, params: String): String? {
        val key = params.lowercase()
        val sep = key.indexOf('_')
        val head = if (sep < 0) key else key.substring(0, sep)
        val tail = if (sep < 0) null else key.substring(sep + 1)
        val party = plugin.party
        val board = plugin.board
        return when (head) {
            // Empty while a player who is not online is being read; 0 when there is no player, or none that has a name.
            "votes" -> {
                val period = if (tail == null) Period.ALL else Period.parse(tail) ?: return null
                player?.name?.let { board.votes(it, period)?.toString().orEmpty() } ?: "0"
            }
            "position" -> {
                val period = if (tail == null) Period.ALL else Period.parse(tail) ?: return null
                player?.name?.let { board.position(it, period).takeIf { place -> place > 0 }?.toString() }.orEmpty()
            }
            "links" -> plugin.links.size.toString()
            "parties" -> board.party.parties.toString()
            "party" -> when (tail) {
                "progress" -> board.party.progress.toString()
                "needed" -> party.votes.toString()
                "remaining" -> (party.votes - board.party.progress).coerceAtLeast(0).toString()
                "enabled" -> party.enabled.toString()
                else -> null
            }
            "top" -> {
                if (tail == null) return null
                // `top_<kind>_<n>` is of all time; `top_<period>_<kind>_<n>` names the period, whose key may have an underscore.
                val split = Period.split(tail)
                val rest = split?.rest ?: tail
                val kindSep = rest.indexOf('_')
                if (kindSep <= 0) return ""
                val kind = rest.substring(0, kindSep)
                val index = rest.substring(kindSep + 1).toIntOrNull() ?: return ""
                val place = board.top(split?.period ?: Period.ALL).getOrNull(index - 1) ?: return ""
                when (kind) {
                    "name" -> place.name
                    "votes" -> place.votes.toString()
                    else -> null
                }
            }
            else -> null
        }
    }
}
