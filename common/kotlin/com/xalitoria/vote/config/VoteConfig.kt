package com.xalitoria.vote.config

import com.xalitoria.util.config.DatabaseConfig
import com.xalitoria.util.kotlin.parseDuration
import com.xalitoria.util.time.PeriodClock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Root `config.yml` model shared by XaliVote on Paper and Velocity. */
@Serializable
data class VoteConfig(
    val database: DatabaseConfig = DatabaseConfig(
        tablePrefix = "xalivote_",
        sqlite = DatabaseConfig.Sqlite("vote.db"),
        remote = DatabaseConfig.Remote(database = "vote", poolSize = 4),
    ),
    val webhook: Webhook = Webhook(),
    val links: List<Link> = [],
    @SerialName("server-links")
    val serverLinks: ServerLinks = ServerLinks(),
    val party: Party = Party(),
    val top: Top = Top(),
    val menu: Menu = Menu(),
    val proxy: Proxy = Proxy(),
) {
    /** Fails with the key named when a setting is wrong. */
    fun validate() {
        require(top.size in 1..100) { "top.size must be between 1 and 100" }
        require(top.perPage >= 1) { "top.per-page must be at least 1" }
        parseDuration("top.refresh", top.refresh)
        top.clock()
        require(party.votes >= 1) { "party.votes must be at least 1" }
        require(webhook.port in 1..65535) { "webhook.port must be between 1 and 65535" }
        require(webhook.host.isNotBlank()) { "webhook.host must not be blank" }
    }

    /** Built-in HTTP vote webhook listener settings. */
    @Serializable
    data class Webhook(
        val enabled: Boolean = false,
        val port: Int = 8192,
        val secret: String = "",
        val host: String = "0.0.0.0",
    ) {
        override fun toString(): String =
            "Webhook(enabled=$enabled, port=$port, host=$host, secret=${if (secret.isBlank()) "<empty>" else "<redacted>"})"
    }

    /** A place where a player can vote. [url] must be an http or https address. */
    @Serializable
    data class Link(
        val name: String,
        val url: String,
        val description: String = "",
    )

    /** Whether the links are also added to the game's own Server Links screen (the pause menu). */
    @Serializable
    data class ServerLinks(
        val enabled: Boolean = false,
        /** Put in front of each link's name there, so the vote links are easy to tell from the server's other links. */
        val prefix: String = "Vote: ",
    )

    /**
     * Every [votes] votes, [commands] run for each player who is online and [once] run once. `{player}` is the player, `{party}`
     * the number of the party and `{votes}` how many votes make one.
     */
    @Serializable
    data class Party(
        val enabled: Boolean = false,
        val votes: Int = 25,
        val commands: List<String> = [],
        val once: List<String> = [],
    )

    /** Vote leaderboard cache, paging, and calendar clock settings. */
    @Serializable
    data class Top(
        /** How many places are kept, for the command, the menu and the placeholders. */
        val size: Int = 10,
        /** Lines per page of `/vote top` in chat. */
        @SerialName("per-page")
        val perPage: Int = 10,
        /** How often the places are read from the database again, for votes that other servers counted. */
        val refresh: String = "1m",
        /** The clock the calendar day, week, month and year of the top follow: a time zone such as Europe/Paris; empty is the server's. */
        @SerialName("time-zone")
        val timeZone: String = "",
        /** The first day of a calendar week of the top: monday (ISO 8601), sunday... */
        @SerialName("week-starts-on")
        val weekStartsOn: String = "monday",
    ) {
        /** The clock of the top; fails with the key named when a setting is wrong. */
        fun clock(): PeriodClock = PeriodClock.of(timeZone, weekStartsOn, "top")
    }

    /** XaliMenu voting and leaderboard menu settings. */
    @Serializable
    data class Menu(
        val enabled: Boolean = true,
        /**
         * The menu `/vote` opens, and the menu of the top voters, [top]: an id, such as `xalivote:vote`, or the name of a menu of the server's own in
         * XaliMenu's folder. The shipped ones are written into `plugins/XaliVote/menus` when missing and never changed after.
         */
        val name: String = "xalivote:vote",
        val top: String = "xalivote:top",
        @SerialName("write-menus")
        val writeMenus: Boolean = true,
    )

    /**
     * Behind Velocity the plugin on the proxy keeps the settings the servers share (the links and the party) and tells them, and
     * a party that one counts is run by all of them. A server uses what the proxy tells it when [enabled] is on. On the proxy,
     * [enabled] is whether it tells the servers at all.
     */
    @Serializable
    data class Proxy(
        val enabled: Boolean = true,
    )
}
