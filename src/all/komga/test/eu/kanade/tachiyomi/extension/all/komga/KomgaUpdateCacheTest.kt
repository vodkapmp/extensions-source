package eu.kanade.tachiyomi.extension.all.komga

import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val BASE = "https://komga.example"
private const val OTHER_BASE = "https://other.example"

class KomgaUpdateCacheTest {
    private class FakeClock(var time: Long = 1_000_000L) {
        fun advance(ms: Long) {
            time += ms
        }
    }

    private class Fixture(private val ttlMs: Long = SERIES_SNAPSHOT_TTL_MS) {
        val clock = FakeClock()
        val stored = mutableMapOf<String, SeriesUpdateState>()
        val cache = newCache()

        fun newCache() = SeriesUpdateCache(
            load = { stored.toMap() },
            save = {
                stored.clear()
                stored.putAll(it)
            },
            ttlMs = ttlMs,
            now = { clock.time },
        )
    }

    @Test
    fun shouldSkipChapterFetchOnlyComparesKnownEqualTimestamps() {
        assertTrue(shouldSkipChapterFetch("t1", "t1"))
        assertFalse(shouldSkipChapterFetch("t1", "t2"))
        assertFalse(shouldSkipChapterFetch(null, "t1"))
        assertFalse(shouldSkipChapterFetch("t1", null))
        assertFalse(shouldSkipChapterFetch(null, null))
    }

    @Test
    fun unchangedTimestampSkipsChapterFetch() = runBlocking {
        val fixture = Fixture()
        fixture.cache.snapshot(BASE) { mapOf("s1" to "t1") }
        fixture.cache.markFetched(BASE, "s1", "t1")

        assertFalse(fixture.cache.shouldFetchChapters(true, BASE, "s1", "t1"))
        // Fresh snapshot is reused without another request.
        val cached = fixture.cache.snapshot(BASE) { error("snapshot should not be refetched within TTL") }
        assertEquals(mapOf("s1" to "t1"), cached)
    }

    @Test
    fun changedTimestampFetchesChapters() = runBlocking {
        val fixture = Fixture()
        fixture.cache.snapshot(BASE) { mapOf("s1" to "t1") }
        fixture.cache.markFetched(BASE, "s1", "t1")

        assertTrue(fixture.cache.shouldFetchChapters(true, BASE, "s1", "t2"))
    }

    @Test
    fun unknownSeriesFetchesChapters() = runBlocking {
        val fixture = Fixture()
        fixture.cache.snapshot(BASE) { mapOf("s1" to "t1") }
        fixture.cache.markFetched(BASE, "s1", "t1")

        assertTrue(fixture.cache.shouldFetchChapters(true, BASE, "new-series", "t1"))
        assertTrue(fixture.cache.shouldFetchChapters(true, BASE, "new-series", null))
    }

    @Test
    fun failedChapterFetchLeavesPreviousTimestampIntact() = runBlocking {
        val fixture = Fixture()
        fixture.cache.snapshot(BASE) { mapOf("s1" to "t1") }
        fixture.cache.markFetched(BASE, "s1", "t1")

        fixture.clock.advance(SERIES_SNAPSHOT_TTL_MS)
        val refreshed = fixture.cache.snapshot(BASE) { mapOf("s1" to "t2") }
        assertEquals(mapOf("s1" to "t2"), refreshed)

        // The chapter fetch failed, so markFetched was never called.
        assertTrue(fixture.cache.shouldFetchChapters(true, BASE, "s1", "t2"))

        fixture.cache.markFetched(BASE, "s1", "t2")
        assertFalse(fixture.cache.shouldFetchChapters(true, BASE, "s1", "t2"))
    }

    @Test
    fun fetchChaptersFalseNeverFetchesChapters() = runBlocking {
        val fixture = Fixture()
        fixture.cache.snapshot(BASE) { mapOf("s1" to "t2") }
        fixture.cache.markFetched(BASE, "s1", "t1")

        assertFalse(fixture.cache.shouldFetchChapters(false, BASE, "s1", "t2"))
        assertFalse(fixture.cache.shouldFetchChapters(false, BASE, "unknown", null))
    }

    @Test
    fun snapshotRefreshReplacesStaleEntries() = runBlocking {
        val fixture = Fixture()
        fixture.cache.snapshot(BASE) { mapOf("s1" to "t1", "s2" to "t2") }
        fixture.cache.markFetched(BASE, "s1", "t1")
        fixture.cache.markFetched(BASE, "s2", "t2")

        fixture.clock.advance(SERIES_SNAPSHOT_TTL_MS)
        val refreshed = fixture.cache.snapshot(BASE) { mapOf("s1" to "t1") }
        assertEquals(mapOf("s1" to "t1"), refreshed)

        assertFalse(fixture.cache.shouldFetchChapters(true, BASE, "s1", "t1"))
        // s2 disappeared from the snapshot, so its old seen timestamp was pruned too.
        assertTrue(fixture.cache.shouldFetchChapters(true, BASE, "s2", "t2"))
    }

    @Test
    fun snapshotFailureFallsBackAndDoesNotMarkFresh() = runBlocking {
        val fixture = Fixture()
        assertNull(fixture.cache.snapshot(BASE) { throw IOException("endpoint unavailable") })

        var calls = 0
        val result = fixture.cache.snapshot(BASE) { calls++; mapOf("s1" to "t1") }
        assertEquals(mapOf("s1" to "t1"), result)
        assertEquals(1, calls)

        fixture.cache.markFetched(BASE, "s1", "t1")
        fixture.clock.advance(SERIES_SNAPSHOT_TTL_MS)
        assertNull(fixture.cache.snapshot(BASE) { throw IOException("endpoint unavailable") })

        // A failed refresh keeps the snapshot stale, so the next call retries.
        var retries = 0
        val retried = fixture.cache.snapshot(BASE) { retries++; mapOf("s1" to "t2") }
        assertEquals(mapOf("s1" to "t2"), retried)
        assertEquals(1, retries)
    }

    @Test
    fun baseUrlChangeRekeysCache() = runBlocking {
        val fixture = Fixture()
        fixture.cache.snapshot(BASE) { mapOf("s1" to "t1") }
        fixture.cache.markFetched(BASE, "s1", "t1")

        // A different server must not reuse the first server's timestamps.
        assertTrue(fixture.cache.shouldFetchChapters(true, OTHER_BASE, "s1", "t1"))
        var calls = 0
        val other = fixture.cache.snapshot(OTHER_BASE) { calls++; mapOf("s1" to "t1") }
        assertEquals(mapOf("s1" to "t1"), other)
        assertEquals(1, calls)
        assertFalse(fixture.cache.shouldFetchChapters(true, BASE, "s1", "t1"))
        assertTrue(fixture.stored.containsKey(BASE))
        assertTrue(fixture.stored.containsKey(OTHER_BASE))
    }

    @Test
    fun persistedCacheSurvivesReload() = runBlocking {
        val fixture = Fixture()
        fixture.cache.snapshot(BASE) { mapOf("s1" to "t1") }
        fixture.cache.markFetched(BASE, "s1", "t1")

        fixture.clock.advance(SERIES_SNAPSHOT_TTL_MS - 1)
        val reloaded = fixture.newCache()
        val cached = reloaded.snapshot(BASE) { error("persisted snapshot should still be fresh") }
        assertEquals(mapOf("s1" to "t1"), cached)
        assertFalse(reloaded.shouldFetchChapters(true, BASE, "s1", "t1"))

        fixture.clock.advance(1)
        var calls = 0
        reloaded.snapshot(BASE) { calls++; mapOf("s1" to "t1") }
        assertEquals(1, calls)
    }

    @Test
    fun seriesIdParsingOnlyAcceptsSeriesPaths() {
        assertEquals("abc-123", "https://komga.example/api/v1/series/abc-123".seriesIdOrNull())
        assertEquals("abc-123", "https://komga.example/komga/api/v1/series/abc-123?unpaged=true".seriesIdOrNull())
        assertNull("https://komga.example/api/v1/books/book-1".seriesIdOrNull())
        assertNull("https://komga.example/api/v1/readlists/list-1".seriesIdOrNull())
        assertNull("/api/v1/series/abc-123".seriesIdOrNull())
        assertNull("https://komga.example/api/v1/series/".seriesIdOrNull())
    }
}
