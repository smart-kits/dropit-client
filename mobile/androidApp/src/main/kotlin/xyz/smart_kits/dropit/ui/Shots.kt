package xyz.smart_kits.dropit.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Photos taken from the envelope's camera button. The phone's own camera app takes the picture and writes it into dropit's cache, never
 * into the gallery; it goes once it is sent or taken off, and whatever was left behind (dropit was closed with the camera open) goes a
 * day later.
 */
object Shots {
    private const val KEEP_MS = 86_400_000L

    private fun dir(ctx: Context) = File(ctx.cacheDir, "shots")
    private fun authority(ctx: Context) = "${ctx.packageName}.shots"

    fun possible(ctx: Context) = ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)

    /** Where the next picture is written. Its name is what the other devices see */
    fun next(ctx: Context): Uri {
        val name = "photo-${SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())}.jpg"
        return FileProvider.getUriForFile(ctx, authority(ctx), File(dir(ctx).apply { mkdirs() }, name))
    }

    fun isShot(ctx: Context, uri: Uri) = uri.scheme == "content" && uri.authority == authority(ctx)

    /** Some camera apps say "taken" and write nothing */
    fun taken(ctx: Context, uri: Uri): Boolean = isShot(ctx, uri) && fileOf(ctx, uri).length() > 0

    /** Does nothing to a file that is not one of these: those belong to other apps */
    fun drop(ctx: Context, uri: Uri) { if (isShot(ctx, uri)) fileOf(ctx, uri).delete() }

    fun sweep(ctx: Context, now: Long = System.currentTimeMillis()) {
        dir(ctx).listFiles()?.filter { now - it.lastModified() > KEEP_MS }?.forEach { it.delete() }
    }

    private fun fileOf(ctx: Context, uri: Uri) = File(dir(ctx), File(uri.lastPathSegment.orEmpty()).name)

    /** The right to write that one file is given by name: newer systems stop giving it by themselves for a camera request */
    class Take : ActivityResultContracts.TakePicture() {
        override fun createIntent(context: Context, input: Uri): Intent = super.createIntent(context, input).apply {
            clipData = ClipData.newRawUri("", input)
            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}

/** A name of its own: the build from the website has another FileProvider (for updates), and two of the same class are taken for one */
class ShotProvider : FileProvider()
