package xyz.smart_kits.dropit.entry

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import xyz.smart_kits.dropit.R
import xyz.smart_kits.dropit.app
import xyz.smart_kits.dropit.work.Notes

/**
 * The line to write a note in, opened from the notification, where dropit may not draw over other apps. A small window over the app the
 * person is in: that app stays where it is and in sight.
 */
class NoteActivity : ComponentActivity(), StripHost {
    private var job = ""
    private var strip: StripView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        job = intent.getStringExtra(JOB) ?: return finish()
        app.store.askedFromNote = true
        val writable = Hold.write(job)
        Notes(this).cancel(job)
        if (!writable) {
            Toast.makeText(applicationContext, R.string.note_late, Toast.LENGTH_SHORT).show()
            return finish()
        }
        val strip = StripView(this, job, intent.getStringExtra(WHAT).orEmpty(), app.holdMs(), this).also { strip = it }
        stripWindow(strip.root)
        strip.beginWriting()
        // Put away, whichever way: it goes, with what was written by then
        onBackPressedDispatcher.addCallback(this) { finish() }
    }

    override fun typing(on: Boolean) { if (!on) finish() }
    override fun closed() = finish()

    override fun onStop() {
        super.onStop()
        // Left for something else: it does not wait for that
        Hold.go(job, strip?.written())
        finish()
    }

    companion object {
        private const val JOB = "job"
        private const val WHAT = "what"

        fun open(context: Context, jobId: String, what: String): PendingIntent = PendingIntent.getActivity(
            context, "note:$jobId".hashCode(),
            Intent(context, NoteActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK).putExtra(JOB, jobId).putExtra(WHAT, what),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
