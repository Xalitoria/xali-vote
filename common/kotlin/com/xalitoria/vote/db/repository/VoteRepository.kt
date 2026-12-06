package com.xalitoria.vote.db.repository

import com.xalitoria.vote.db.tables.VoteTable
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.select
import java.util.Locale

/** Database queue storing pending offline votes until the player joins to claim rewards. */
object VoteRepository {
    /** Queues one pending vote for an offline player. Call inside a transaction. */
    fun save(playerName: String, serviceName: String, address: String, voteNumber: Long) {
        VoteTable.insert {
            it[VoteTable.playerName] = playerName
            it[VoteTable.playerNameLower] = playerName.lowercase(Locale.ROOT)
            it[VoteTable.serviceName] = serviceName
            it[VoteTable.address] = address
            it[VoteTable.timestamp] = System.currentTimeMillis()
            it[VoteTable.voteNumber] = voteNumber
        }
    }

    /**
     * Atomically claims all pending votes for [playerName], ordered oldest-first.
     * Deletes each row by its own id so votes inserted concurrently are never dropped and two servers never double-claim.
     * Call inside a transaction.
     */
    fun claimAll(playerName: String): List<Long> {
        val target = playerName.lowercase(Locale.ROOT)
        val rows = VoteTable.select(VoteTable.id, VoteTable.voteNumber)
            .where { VoteTable.playerNameLower eq target }
            .orderBy(VoteTable.timestamp, SortOrder.ASC)
            .map { it[VoteTable.id] to it[VoteTable.voteNumber] }
        if (rows.isEmpty()) return emptyList()
        val claimed = ArrayList<Long>(rows.size)
        for ([id, voteNumber] in rows) {
            if (VoteTable.deleteWhere { VoteTable.id eq id } == 1) {
                claimed.add(voteNumber)
            }
        }
        return claimed
    }

    fun hasPending(playerName: String): Boolean {
        val target = playerName.lowercase(Locale.ROOT)
        return VoteTable.select(VoteTable.id).where { VoteTable.playerNameLower eq target }.limit(1).any()
    }
}
