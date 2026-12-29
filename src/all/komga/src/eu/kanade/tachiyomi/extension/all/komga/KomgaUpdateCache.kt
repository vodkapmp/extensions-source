package eu.kanade.tachiyomi.extension.all.komga

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * How long a `/series/latest` snapshot is reused before fetching it again.
 *
 * Komikku checks each manga in a library sequentially with no "update run started" hook,
 * so the TTL must outlive one run: the snapshot is fetched once, then every series is
 * compared against it. 60s is short enough that edits made during a session are picked up
 * on the next run, without a snapshot request per series.
 */
internal const val SERIES_SNAPSHOT_TTL_MS = 60_000L

private const val SERIES_PATH = "/api/v1/series/"

@Serializable
internal class SeriesUpdateState(
    val refreshedAt: Long = 0L,
    val snapshot: Map<String, String> = emptyMap(),
    val seen: Map<String, String> = emptyMap(),
)

/**
 * Returns true only when the last chapter fetch saw the same `lastModified` as the current
 * snapshot. Unknown series (either side missing) must be fetched.
 */
internal fun shouldSkipChapterFetch(seenLastModified: String?, snapshotLastModified: String?): Boolean = seenLastModified != null && snapshotLastModified != null && seenLastModified == snapshotLastModified

internal fun String.seriesIdOrNull(): String? {
    val path = toHttpUrlOrNull()?.encodedPath ?: return null
    val index = path.indexOf(SERIES_PATH)
    if (index < 0) return null
    return path.substring(index + SERIES_PATH.length).takeIf { it.isNotEmpty() && '/' !in it }
}

/**
 * Per-baseUrl series timestamp cache.
 *
 * [snapshot] holds the newest `lastModified` per series from `/series/latest`, [seen] holds the
 * timestamp observed when chapters were last successfully fetched. A series is skipped only when
 * both match. The two maps are persisted so a restart within the TTL still avoids requests.
 */
internal class SeriesUpdateCache(
    private val load: () -> Map<String, SeriesUpdateState>,
    private val save: (Map<String, SeriesUpdateState>) -> Unit,
    private val ttlMs: Long = SERIES_SNAPSHOT_TTL_MS,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val mutex = Mutex()
    private var states: MutableMap<String, SeriesUpdateState>? = null

    private fun loadStates(): MutableMap<String, SeriesUpdateState> = states ?: load().toMutableMap().also { states = it }

    private fun isFresh(state: SeriesUpdateState): Boolean = state.refreshedAt > 0 && now() - state.refreshedAt in 0 until ttlMs

    /**
     * Returns the snapshot for [baseUrl], refreshing it when stale. Any failure returns null and
     * leaves the previous snapshot marked stale, so the caller falls back to the per-series fetch
     * and the next call retries.
     */
    suspend fun snapshot(baseUrl: String, fetch: suspend () -> Map<String, String>): Map<String, String>? = mutex.withLock {
        val current = loadStates()[baseUrl]
        if (current != null && isFresh(current)) return@withLock current.snapshot

        val snapshot = try {
            fetch()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return@withLock null
        }

        val state = SeriesUpdateState(
            refreshedAt = now(),
            snapshot = snapshot,
            // Replace rather than merge so deleted series don't stay cached forever.
            seen = current?.seen.orEmpty().filterKeys { it in snapshot },
        )
        val all = loadStates()
        all[baseUrl] = state
        save(all.toMap())
        snapshot
    }

    suspend fun shouldFetchChapters(
        fetchChapters: Boolean,
        baseUrl: String,
        seriesId: String,
        snapshotLastModified: String?,
    ): Boolean = mutex.withLock {
        fetchChapters && !shouldSkipChapterFetch(loadStates()[baseUrl]?.seen?.get(seriesId), snapshotLastModified)
    }

    /** Records the timestamp only after a chapter fetch succeeded, so failures retry next time. */
    suspend fun markFetched(baseUrl: String, seriesId: String, lastModified: String) {
        mutex.withLock {
            val all = loadStates()
            val current = all[baseUrl] ?: return
            if (current.seen[seriesId] == lastModified) return
            all[baseUrl] = SeriesUpdateState(
                refreshedAt = current.refreshedAt,
                snapshot = current.snapshot,
                seen = current.seen + (seriesId to lastModified),
            )
            save(all.toMap())
        }
    }
}
