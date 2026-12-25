package xyz.smart_kits.dropit.work

import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.Base64

private const val PIECE = 4 shl 20

/** The sum of a file's bytes: SHA-256 of every 4 MiB, then of those together, the first 16 bytes. The same in every client; null when it can't be read */
internal fun contentSum(file: File): String? = runCatching { file.inputStream().use(::contentSum) }.getOrNull()

internal fun contentSum(input: InputStream): String {
    val whole = MessageDigest.getInstance("SHA-256")
    val piece = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(64 shl 10)
    var held = 0
    while (true) {
        val n = input.read(buffer, 0, minOf(buffer.size, PIECE - held))
        if (n < 0) break
        piece.update(buffer, 0, n)
        held += n
        if (held == PIECE) { whole.update(piece.digest()); held = 0 }
    }
    if (held > 0) whole.update(piece.digest())
    return Base64.getUrlEncoder().withoutPadding().encodeToString(whole.digest().copyOf(16))
}
