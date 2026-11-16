package com.xalitoria.vote

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * What the database holds of players who are not online here, by whatever [K] names them, kept for the placeholders, which are asked
 * for on a region thread and must not wait for it. The first request for a key starts a read in the background and has no answer yet
 * ([get] is null); after that the answer is what was read, and it is read again in the background once it is older than [maxAge]
 * milliseconds while it keeps being asked for. What nobody asks for in [IDLE_MINUTES] minutes is dropped by [sweep].
 *
 * [load] gives null for a key that has no row, which is an answer too: [Read.value] is null then.
 */
class OfflineCache<K : Any, T : Any>(
    private val scope: CoroutineScope,
    private val maxAge: () -> Long,
    private val failed: (K, Exception) -> Unit,
    private val load: suspend (K) -> T?,
) {
    class Read<T : Any>(@Volatile var value: T?, @Volatile var at: Long) {
        @Volatile
        var asked = System.currentTimeMillis()
    }

    private val entries = ConcurrentHashMap<K, Read<T>>()
    private val loading = ConcurrentHashMap.newKeySet<K>()

    /** What was read of [key], or null while the first read is under way. */
    fun get(key: K): Read<T>? {
        val entry = entries[key]
        if (entry == null) {
            start(key)
            return null
        }
        val now = System.currentTimeMillis()
        entry.asked = now
        if (now - entry.at > maxAge()) start(key)
        return entry
    }

    /** What is held of [key] is out of date: it is read again on the next request, and answers with what it has until then. */
    fun invalidate(key: K) {
        entries[key]?.at = 0
    }

    /** Forgets what is held of [key]. */
    fun forget(key: K) {
        entries.remove(key)
    }

    fun clear() = entries.clear()

    /** Drops what has not been asked for lately. Run on a timer. */
    fun sweep() {
        val limit = System.currentTimeMillis() - IDLE_MINUTES * 60_000
        entries.entries.removeIf { it.value.asked < limit }
    }

    private fun start(key: K) {
        if (!loading.add(key)) return
        scope.launch {
            try {
                val value = load(key)
                val now = System.currentTimeMillis()
                val entry = entries[key]
                if (entry == null) entries[key] = Read(value, now) else {
                    entry.value = value
                    entry.at = now
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed(key, e)
            } finally {
                loading.remove(key)
            }
        }
    }

    companion object {
        const val IDLE_MINUTES = 10L
    }
}
