package xyz.smart_kits.dropit

import android.content.Intent
import xyz.smart_kits.dropit.shared.intakeUriOk
import xyz.smart_kits.dropit.work.Inbound
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The camera button opens one door into dropit's own files; another app must not be able to use it */
class ShotTest {
    private val shot = "content://xyz.smart_kits.dropit.shots/shots/photo-1.jpg"

    @Test fun `an address of a photo that comes from another app is not taken for one of ours`() {
        for (action in listOf(Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE, Intent.ACTION_VIEW)) {
            assertTrue(Inbound.of(action, null, null, null, listOf(shot), shot).shots.isEmpty(), action)
        }
        assertFalse(intakeUriOk("content", "xyz.smart_kits.dropit.shots", "xyz.smart_kits.dropit"))
    }
}
