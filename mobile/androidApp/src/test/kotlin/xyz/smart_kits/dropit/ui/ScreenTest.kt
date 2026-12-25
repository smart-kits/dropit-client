package xyz.smart_kits.dropit.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScreenTest {
    @Test fun `a screen is the same after it was saved`() {
        for (s in listOf(Screen.Settings, Screen.Repull, Screen.Devices, Screen.AddDevice, Screen.ConnectAi, Screen.Scan, Screen.Plans(), Screen.Plans("file_size", "wall"), Screen.Onboarding(4)))
            assertEquals(s, Screen.of(s.saved()))
        assertNull(Screen.of("something else"))
    }
}
