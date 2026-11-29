package io.github.syrisekzd.ekztract

import org.junit.Assert.*
import org.junit.Test

class RuntimeSupervisionTest {
    @Test fun leaseExpiresAndCannotBeRevived() {
        val lease = WorkerLease(0, 30_000)
        assertTrue(lease.renew(2_000, 1_000))
        assertFalse(lease.renew(3_000, 1_000))
        assertFalse(lease.renew(3_000, 4_000))
        assertFalse(lease.expired(10_999))
        assertTrue(lease.expired(11_000))
        assertFalse(lease.renew(11_001, 11_001))
    }

    @Test fun queuedHeartbeatUsesSendTimeAndDeadlineNeverMoves() {
        val lease = WorkerLease(0, 12_000)
        assertTrue(lease.renew(8_000, 1_000))
        assertTrue(lease.renew(9_000, 8_000))
        assertFalse(lease.expired(11_999))
        assertTrue(lease.expired(12_000))
        assertFalse(lease.renew(12_000, 12_000))
        assertTrue(WorkerLease(0, 30_000).expired(10_000))
    }

    @Test fun supervisorStopsWithoutClientOrHandler() {
        var clock = 0L
        var stops = 0
        superviseWorker(WorkerLease(0, 30_000), { clock }, { 0L },
            { RuntimeLimits.RESERVE_BYTES }, { clock += it }, { stops++ })
        assertEquals(RuntimeLimits.LEASE_MS, clock)
        assertEquals(1, stops)
    }

    @Test fun absoluteDeadlineAndResourceChecksStopWorker() {
        for (kind in 0..3) {
            var clock = 0L
            var stops = 0
            val lease = WorkerLease(0, 2_000)
            superviseWorker(lease, { clock },
                {
                    if (kind == 3) error("monitor unavailable")
                    if (kind == 1) RuntimeLimits.MAX_BYTES + 1 else RuntimeLimits.MAX_BYTES
                },
                { if (kind == 2) RuntimeLimits.RESERVE_BYTES - 1 else RuntimeLimits.RESERVE_BYTES },
                { clock += it }, { stops++ })
            assertEquals(1, stops)
            assertEquals(if (kind == 0) 2_000L else 0L, clock)
        }
    }

    @Test fun stopAndUnbindExceptionsCannotSkipDeathCheck() {
        val calls = mutableListOf<String>()
        assertTrue(finishRuntimeConnection(true,
            { calls += "stop"; throw IllegalStateException("STOP failed") },
            { calls += "unbind"; throw IllegalArgumentException("unbind failed") },
            { calls += "death"; true }))
        assertEquals(listOf("stop", "unbind", "death"), calls)
        assertFalse(finishRuntimeConnection(true, {}, {}, { false }))
        assertFalse(finishRuntimeConnection(true, {}, {}, { error("death check failed") }))
    }

    @Test fun primaryFailurePreservedAndUnattemptedStartDoesNotWait() {
        val original = IllegalStateException("primary")
        val caught = runCatching {
            try { throw original } finally {
                finishRuntimeConnection(true, { error("STOP") }, {}, { false })
            }
        }.exceptionOrNull()
        assertSame(original, caught)
        var unbound = false
        assertTrue(finishRuntimeConnection(false, { fail("STOP") },
            { unbound = true }, { fail("death check"); false }))
        assertTrue(unbound)
    }
}
