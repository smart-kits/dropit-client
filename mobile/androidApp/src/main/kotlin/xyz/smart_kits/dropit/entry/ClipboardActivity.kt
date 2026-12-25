package xyz.smart_kits.dropit.entry

import android.os.Bundle
import androidx.activity.ComponentActivity
import xyz.smart_kits.dropit.R
import xyz.smart_kits.dropit.app

/**
 * Send what is on the clipboard: a picture as the picture, anything else as text.
 * Only the focused app may read the clipboard (Android 10+), so this has a 1 px window and reads it once
 * the window has focus — reading in onResume comes back empty.
 */
class ClipboardActivity : ComponentActivity() {
    private var done = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (alreadyTaken(savedInstanceState)) { done = true; return }      // made again: the clipboard is not sent a second time
        app.warm()      // the connection opens while the window gets its focus and the clipboard is read
        setContentView(R.layout.one_pixel)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || done) return
        done = true
        val inbound = clipToSend()
        if (inbound == null) finish() else takeIn(inbound, R.string.clipboard_empty)
    }
}
