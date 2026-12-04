package yos.music.player.data.objects

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscoveryRefreshPolicyTest {

    @Test
    fun `other section success does not lock out failed everyday section`() {
        val policy = DiscoveryRefreshPolicy(emptyRetryIntervalMs = 15_000L)
        val dayKey = 20261203

        policy.markAttempt(DiscoverySection.Rank, authVersion = 1L, nowMs = 1_000L)
        policy.markAttempt(DiscoverySection.Everyday, authVersion = 1L, nowMs = 1_000L)

        // Rank succeeds quickly at t=1200ms, Everyday fails at t=1500ms
        policy.markOutcome(DiscoverySection.Rank, hasData = true, succeeded = true, authVersion = 1L, nowMs = 1_200L, dayKey = dayKey)
        policy.markOutcome(DiscoverySection.Everyday, hasData = false, succeeded = false, authVersion = 1L, nowMs = 1_500L, dayKey = dayKey)

        // At t=2000ms (well within 60s), Rank stays cached while Everyday must retry
        assertFalse(
            policy.shouldRefresh(DiscoverySection.Rank, status = "ok", hasData = true, authVersion = 1L, nowMs = 2_000L, dayKey = dayKey)
        )
        assertTrue(
            policy.shouldRefresh(DiscoverySection.Everyday, status = "error:HTTP 502", hasData = false, authVersion = 1L, nowMs = 2_000L, dayKey = dayKey)
        )
    }

    @Test
    fun `empty everyday retries after short interval or immediately on auth change`() {
        val policy = DiscoveryRefreshPolicy(emptyRetryIntervalMs = 15_000L)
        val dayKey = 20261203

        policy.markAttempt(DiscoverySection.Everyday, authVersion = 1L, nowMs = 1_000L)
        policy.markOutcome(DiscoverySection.Everyday, hasData = false, succeeded = true, authVersion = 1L, nowMs = 1_500L, dayKey = dayKey)

        // Within 15s for same authVersion: skip
        assertFalse(
            policy.shouldRefresh(DiscoverySection.Everyday, status = "empty", hasData = false, authVersion = 1L, nowMs = 5_000L, dayKey = dayKey)
        )
        // Same 5s mark, but user logged in (authVersion bumped): retry immediately
        assertTrue(
            policy.shouldRefresh(DiscoverySection.Everyday, status = "empty", hasData = false, authVersion = 2L, nowMs = 5_000L, dayKey = dayKey)
        )
        // After 15s (before 60s): empty everyday retries
        assertTrue(
            policy.shouldRefresh(DiscoverySection.Everyday, status = "empty", hasData = false, authVersion = 1L, nowMs = 17_000L, dayKey = dayKey)
        )
    }

    @Test
    fun `loaded everyday skips within 60s unless auth or day changes`() {
        val policy = DiscoveryRefreshPolicy(emptyRetryIntervalMs = 15_000L)
        val today = 20261203
        val tomorrow = 20261204

        policy.markOutcome(DiscoverySection.Everyday, hasData = true, succeeded = true, authVersion = 1L, nowMs = 10_000L, dayKey = today)

        assertFalse(
            policy.shouldRefresh(DiscoverySection.Everyday, status = "ok", hasData = true, authVersion = 1L, nowMs = 30_000L, dayKey = today)
        )
        assertTrue(
            policy.shouldRefresh(DiscoverySection.Everyday, status = "ok", hasData = true, authVersion = 2L, nowMs = 30_000L, dayKey = today)
        )
        assertTrue(
            policy.shouldRefresh(DiscoverySection.Everyday, status = "ok", hasData = true, authVersion = 1L, nowMs = 30_000L, dayKey = tomorrow)
        )
        assertTrue(
            policy.shouldRefresh(DiscoverySection.Everyday, status = "ok", hasData = true, authVersion = 1L, nowMs = 75_000L, dayKey = today)
        )
    }

    @Test
    fun `onAuthChanged ignores initial cold restore before any fetch and resets after fetch`() {
        val policy = DiscoveryRefreshPolicy()
        val dayKey = 20261203

        // Initial cold-start restore happens before any fetch -> should not trigger refresh
        assertFalse(policy.onAuthChanged(1L))

        policy.markOutcome(DiscoverySection.Everyday, hasData = true, succeeded = true, authVersion = 1L, nowMs = 10_000L, dayKey = dayKey)

        // Same auth version -> no-op
        assertFalse(policy.onAuthChanged(1L))
        // Account switch -> invalidates everyday cache
        assertTrue(policy.onAuthChanged(2L))
        assertTrue(
            policy.shouldRefresh(DiscoverySection.Everyday, status = "idle", hasData = false, authVersion = 2L, nowMs = 10_500L, dayKey = dayKey)
        )
    }
}
