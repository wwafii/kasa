package dev.wafiul.kasa.service

import dev.wafiul.kasa.BuildConfig
import dev.wafiul.kasa.domain.policy.TriageAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationActionReceiverTest {

    @Test
    fun action_strings_use_application_id_prefix_and_roundtrip() {
        TriageAction.entries.forEach { action ->
            val expected = "${BuildConfig.APPLICATION_ID}.action.TRIAGE_${action.actionId.uppercase()}"
            assertEquals(expected, NotificationActionReceiver.intentAction(action))
            assertEquals(action, NotificationActionReceiver.actionFromIntentAction(expected))
        }
        assertNull(NotificationActionReceiver.actionFromIntentAction("dev.other.action.TRIAGE_EXPENSE"))
    }
}
