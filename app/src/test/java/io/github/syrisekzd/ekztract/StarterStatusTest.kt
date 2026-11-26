package io.github.syrisekzd.ekztract

import org.junit.Assert.assertTrue
import org.junit.Test

class StarterStatusTest {
    @Test
    fun starterScreenDoesNotClaimDownloadsWork() {
        assertTrue(StarterStatus.message.contains("not available yet"))
    }
}
