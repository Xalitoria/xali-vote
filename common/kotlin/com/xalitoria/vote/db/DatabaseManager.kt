package com.xalitoria.vote.db

import com.xalitoria.util.database.Databases
import com.xalitoria.util.database.inTransaction
import com.xalitoria.util.config.DatabaseConfig
import com.xalitoria.vote.db.tables.PartyTable
import com.xalitoria.vote.db.tables.VoteCountTable
import com.xalitoria.vote.db.tables.VoteLogTable
import com.xalitoria.vote.db.tables.VoteTable
import com.zaxxer.hikari.HikariDataSource
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.JdbcTransaction
import java.io.File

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
    }

    fun close() {
        if (::dataSource.isInitialized) dataSource.close()
    }

    suspend fun <T> dbQuery(block: suspend JdbcTransaction.() -> T): T =
        database.inTransaction(block)
}
