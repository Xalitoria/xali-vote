package com.xalitoria.vote.db.tables

import com.xalitoria.vote.db.DatabaseManager
import org.jetbrains.exposed.v1.core.Table

/**
 * Every vote that was counted, with when: [at] is milliseconds since the epoch, UTC. The leaderboards of a day, week, month, year or a
 * rolling stretch of time are the votes whose [at] is inside it, counted per player, so nothing is reset. [VoteCountTable] keeps the total of
 * all time.
 */
object VoteLogTable : Table(DatabaseManager.tableName("vote_log")) {
    val id = long("id").autoIncrement()
    val playerName = varchar("player_name", 64)
    val playerNameLower = varchar("player_name_lower", 64).default("")
    val serviceName = varchar("service_name", 64).default("")
    val at = long("at")

    override val primaryKey = PrimaryKey(id)

    init {
        index(false, at, playerName)
        index(false, playerNameLower, at)
    }
}
