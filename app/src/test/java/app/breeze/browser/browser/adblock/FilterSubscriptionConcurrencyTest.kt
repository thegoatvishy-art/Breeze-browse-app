package app.breeze.browser.browser.adblock

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class FilterSubscriptionConcurrencyTest {

    @Test
    fun `mergeSubscriptionOutcome preserves concurrent enabled toggles on other and same filters`() {
        val subA = AdBlockSubscriptionSource(
            id = "sub_a",
            name = "Filter A",
            enabled = true,
            url = "https://example.com/a.txt",
            isBuiltIn = true
        )
        val subB = AdBlockSubscriptionSource(
            id = "sub_b",
            name = "Filter B",
            enabled = false,
            url = "https://example.com/b.txt",
            isBuiltIn = true
        )
        val subC = AdBlockSubscriptionSource(
            id = "sub_c",
            name = "Filter C",
            enabled = false,
            url = "https://example.com/c.txt",
            isBuiltIn = true
        )

        // While A was downloading, the user turned A OFF and turned B & C ON.
        val latestList = listOf(
            subA.copy(enabled = false),
            subB.copy(enabled = true),
            subC.copy(enabled = true)
        )

        val outcomeForA = FilterSubscriptionManager.SubscriptionUpdateOutcome(
            subscription = subA.copy(
                enabled = true, // stale snapshot had enabled = true
                previousUpdatedMs = 1_000L,
                lastUpdatedMs = 2_000L,
                validRuleCount = 42,
                unsupportedRuleCount = 3,
                duplicateRemovedCount = 5,
                lastError = null,
                hasRollbackSnapshot = true
            ),
            updated = true,
            cachedRules = listOf("||ads-a.example^")
        )

        val merged = FilterSubscriptionManager.mergeSubscriptionOutcome(latestList, outcomeForA)

        val mergedA = merged.first { it.id == "sub_a" }
        val mergedB = merged.first { it.id == "sub_b" }
        val mergedC = merged.first { it.id == "sub_c" }

        assertFalse("Must preserve user turning A OFF while A was downloading", mergedA.enabled)
        assertEquals(1_000L, mergedA.previousUpdatedMs)
        assertEquals(2_000L, mergedA.lastUpdatedMs)
        assertEquals(42, mergedA.validRuleCount)
        assertEquals(3, mergedA.unsupportedRuleCount)
        assertEquals(5, mergedA.duplicateRemovedCount)
        assertNull(mergedA.lastError)
        assertTrue(mergedA.hasRollbackSnapshot)

        assertTrue("Must preserve user turning B ON concurrently", mergedB.enabled)
        assertTrue("Must preserve user turning C ON concurrently", mergedC.enabled)
    }

    @Test
    fun `mergeSubscriptionOutcome does not resurrect deleted custom subscription`() {
        val builtIn = AdBlockSubscriptionSource(
            id = "builtin_easylist",
            name = "EasyList",
            enabled = true,
            url = "https://easylist.to/easylist/easylist.txt",
            isBuiltIn = true
        )
        val deletedCustom = AdBlockSubscriptionSource(
            id = "custom_removed",
            name = "Removed Custom",
            enabled = true,
            url = "https://example.com/custom.txt",
            isBuiltIn = false
        )

        val currentList = listOf(builtIn)
        val outcome = FilterSubscriptionManager.SubscriptionUpdateOutcome(
            subscription = deletedCustom.copy(
                lastUpdatedMs = 5_000L,
                validRuleCount = 10
            ),
            updated = true,
            cachedRules = listOf("||custom-ad.example^")
        )

        val merged = FilterSubscriptionManager.mergeSubscriptionOutcome(currentList, outcome)
        assertEquals(1, merged.size)
        assertEquals("builtin_easylist", merged.single().id)
    }

    @Test
    fun `multiple subscriptions download concurrently and merge cleanly without losing toggles`() = runBlocking {
        val tempDir = Files.createTempDirectory("breeze_sub_concurrent_test").toFile()
        try {
            val cache = FilterSubscriptionManager.SnapshotFileCache(tempDir)
            val subs = (1..4).map { idx ->
                AdBlockSubscriptionSource(
                    id = "sub_$idx",
                    name = "Filter $idx",
                    enabled = true,
                    url = "https://example.com/list-$idx.txt",
                    isBuiltIn = true
                )
            }

            // Force all 4 downloads to be in-flight at the same time before any finishes.
            // If execution were sequential, latch.await(...) would time out.
            val allStartedLatch = CountDownLatch(subs.size)
            val activeCount = AtomicInteger(0)
            val maxConcurrent = AtomicInteger(0)

            val outcomes = subs.mapIndexed { index, sub ->
                async(Dispatchers.IO) {
                    FilterSubscriptionManager.updateSubscription(
                        subscription = sub,
                        cache = cache,
                        index = index,
                        total = subs.size,
                        fetcher = { url, onProgress ->
                            val nowActive = activeCount.incrementAndGet()
                            maxConcurrent.accumulateAndGet(nowActive, ::maxOf)
                            try {
                                allStartedLatch.countDown()
                                assertTrue(
                                    "Expected all ${subs.size} downloads to overlap concurrently",
                                    allStartedLatch.await(3, TimeUnit.SECONDS)
                                )
                                val payload = "||ad-$index.example^\n||tracker-$index.example^"
                                onProgress(payload.length.toLong(), payload.length.toLong())
                                payload
                            } finally {
                                activeCount.decrementAndGet()
                            }
                        },
                        nowMs = 10_000L + index
                    )
                }
            }.awaitAll()

            assertEquals(subs.size, maxConcurrent.get())

            val stateRef = AtomicReference(subs)
            outcomes.forEach { outcome ->
                assertTrue("Expected update success for ${outcome.subscription.id}", outcome.updated)
                assertNull(outcome.error)
                stateRef.updateAndGet { latest ->
                    FilterSubscriptionManager.mergeSubscriptionOutcome(latest, outcome)
                }
            }

            val finalSubs = stateRef.get()
            finalSubs.forEachIndexed { index, sub ->
                assertTrue("${sub.id} must remain enabled", sub.enabled)
                assertEquals(2, sub.validRuleCount)
                assertEquals(10_000L + index, sub.lastUpdatedMs)
                assertEquals(
                    listOf("||ad-$index.example^", "||tracker-$index.example^"),
                    cache.loadCachedRules(sub.id)
                )
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `failed concurrent update preserves cached rules and enabled state`() {
        val tempDir = Files.createTempDirectory("breeze_sub_fail_test").toFile()
        try {
            val cache = FilterSubscriptionManager.SnapshotFileCache(tempDir)
            val sub = AdBlockSubscriptionSource(
                id = "sub_cached",
                name = "Cached Filter",
                enabled = true,
                url = "https://example.com/cached.txt",
                isBuiltIn = true
            )

            val initial = FilterSubscriptionManager.updateSubscription(
                subscription = sub,
                cache = cache,
                fetcher = { _, _ -> "||cached-ad.example^" },
                nowMs = 1_000L
            )
            assertTrue(initial.updated)

            val failed = FilterSubscriptionManager.updateSubscription(
                subscription = initial.subscription,
                cache = cache,
                fetcher = { _, _ -> throw IllegalStateException("Network timeout") },
                nowMs = 2_000L
            )
            assertFalse(failed.updated)
            assertEquals("Network timeout", failed.error)
            assertEquals(listOf("||cached-ad.example^"), failed.cachedRules)

            val merged = FilterSubscriptionManager.mergeSubscriptionOutcome(
                listOf(initial.subscription.copy(enabled = true)),
                failed
            )
            val result = merged.single()
            assertTrue("Failed update must keep filter enabled", result.enabled)
            assertEquals("Network timeout", result.lastError)
            assertEquals(listOf("||cached-ad.example^"), cache.loadCachedRules(sub.id))
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
