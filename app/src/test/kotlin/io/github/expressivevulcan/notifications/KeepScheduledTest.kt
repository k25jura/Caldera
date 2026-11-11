package io.github.expressivevulcan.notifications

import io.github.expressivevulcan.data.NotificationSettings
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class KeepScheduledTest {

    private val calls = mutableListOf<String>()

    private suspend fun follow(vararg states: Pair<NotificationSettings, Boolean>) = keepScheduled(
        state = flowOf(*states),
        forget = { calls += "forget" },
        apply = { settings, hasAccounts -> calls += "apply ${settings.enabled} $hasAccounts" },
    )

    @Test
    fun `master off forgets before the work is cancelled`() = runTest {
        follow(NotificationSettings(enabled = true) to true, NotificationSettings() to true)

        assertEquals(listOf("apply true true", "forget", "apply false true"), calls)
    }

    @Test
    fun `starting with the master off forgets too, in case a process died after the switch`() = runTest {
        follow(NotificationSettings() to true)

        assertEquals(listOf("forget", "apply false true"), calls)
    }

    @Test
    fun `trouble forgetting still applies`() = runTest {
        keepScheduled(
            state = flowOf(NotificationSettings() to true),
            forget = { error("disk") },
            apply = { settings, hasAccounts -> calls += "apply ${settings.enabled} $hasAccounts" },
        )

        assertEquals(listOf("apply false true"), calls)
    }

    @Test
    fun `an unchanged state applies once`() = runTest {
        val on = NotificationSettings(enabled = true)
        follow(on to true, on to true)

        assertEquals(listOf("apply true true"), calls)
    }

    @Test
    fun `losing the last account is applied without forgetting`() = runTest {
        val on = NotificationSettings(enabled = true)
        follow(on to true, on to false)

        assertEquals(listOf("apply true true", "apply true false"), calls)
    }
}
