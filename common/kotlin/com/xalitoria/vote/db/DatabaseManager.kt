package com.xalitoria.vote.db

import com.xalitoria.util.database.Databases
import com.xalitoria.util.database.inTransaction
import com.xalitoria.util.config.DatabaseConfig
import com.xalitoria.vote.db.tables.PartyTable
import com.xalitoria.vote.db.tables.VoteCountTable
import com.xalitoria.vote.db.tables.VoteLogTable
import com.xalitoria.vote.db.tables.VoteTable
import com.zaxxer.hikari.HikariDataSource
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.lowerCase
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.JdbcTransaction
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update
import java.io.File

/** Manages the HikariCP pool, Exposed connection, and schema migrations for XaliVote tables. */
object DatabaseManager {
    lateinit var dataSource: HikariDataSource
        private set
    lateinit var database: Database
        private set

    var tablePrefix = "xalivote_"
        private set

    fun tableName(name: String): String = tablePrefix + name

    fun connect(dataFolder: File, config: DatabaseConfig) {
        tablePrefix = DatabaseConfig.checkPrefix(config.tablePrefix)
        dataSource = Databases.openPool("XaliVote-DB", dataFolder, config)
        database = Databases.connect(dataSource, Databases.Retry(attempts = 8, minDelayMillis = 5, maxDelayMillis = 60))
        Databases.migrate(database, VoteTable, VoteCountTable, VoteLogTable, PartyTable)
        // Idempotent migration backfill for databases created before indexed player_name_lower columns existed.
        transaction(database) {
            VoteTable.update({ VoteTable.playerNameLower eq "" }) { it[playerNameLower] = playerName.lowerCase() }
            VoteCountTable.update({ VoteCountTable.playerNameLower eq "" }) { it[playerNameLower] = playerName.lowerCase() }
            VoteLogTable.update({ VoteLogTable.playerNameLower eq "" }) { it[playerNameLower] = playerName.lowerCase() }
        }
    }

    fun close() {
        if (::dataSource.isInitialized) dataSource.close()
    }

    suspend fun <T> dbQuery(block: suspend JdbcTransaction.() -> T): T =
        database.inTransaction(block)
}
