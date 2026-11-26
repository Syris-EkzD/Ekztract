// SPDX-FileCopyrightText: 2026 Syris-EkzD
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.syrisekzd.ekztract

import org.junit.Assert.assertTrue
import org.junit.Test

class StarterStatusTest {
    @Test
    fun starterScreenDoesNotClaimDownloadsWork() {
        assertTrue(StarterStatus.message.contains("not available yet"))
    }
}
