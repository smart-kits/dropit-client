package xyz.smart_kits.dropit.shared

import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlin.time.Clock
import kotlin.time.Instant

/** A sentence to show, by key, with its arguments already worked out. Rendered by [Strings]. */
data class Message(val key: String, val args: List<String> = emptyList()) {
    override fun toString() = if (args.isEmpty()) key else "$key(${args.joinToString(",")})"
}

private fun JsonObject.str(k: String) = this[k]?.jsonPrimitive?.contentOrNull
private fun JsonObject.long(k: String) = this[k]?.jsonPrimitive?.longOrNull

/** A local "HH:MM" `seconds` from `nowMs` */
fun clock(seconds: Long, nowMs: Long, zone: TimeZone = TimeZone.currentSystemDefault()): String {
    val t = Instant.fromEpochMilliseconds(nowMs + seconds * 1000).toLocalDateTime(zone)
    return "${t.hour.toString().padStart(2, '0')}:${t.minute.toString().padStart(2, '0')}"
}

/**
 * The sentence for an error answer from the service. Numbers come from the answer, never from here.
 * Same choices as the extension's `errorText`; unknown codes fall back to the HTTP status.
 */
fun errorMessage(code: String?, data: JsonObject, status: Int, nowMs: Long = Clock.System.now().toEpochMilliseconds()): Message {
    val field = data.str("field")
    val limit = data.long("limit")
    val window = data.str("window")
    return when {
        code == "PAYLOAD_TOO_LARGE" && field == "size" && limit != null && limit > 0 -> Message("tooLarge", listOf(mb(limit)))
        // Today's uploads and downloads have their own daily limits and say so (today's sends have no field)
        code == "RATE_LIMITED" && window == "day" && field == "renames" -> Message("rateDayRenames")
        code == "RATE_LIMITED" && window == "day" -> {
            val back = clock(data.long("retry_after") ?: 0, nowMs)
            Message(when (field) { "uploads" -> "rateDayUploads"; "downloads" -> "rateDayDownloads"; "pairings" -> "rateDayPairings"; else -> "rateDay" }, listOf(back))
        }
        code == "RATE_LIMITED" && window == "hour" -> Message("rateHour")
        // Accounts per network per day: say when it opens again (the service counts by UTC day, shown in the phone's own clock)
        code == "SIGNUP_LIMITED" && data.long("retry_after") != null -> Message("signupLimitedAt", listOf(clock(data.long("retry_after") ?: 0, nowMs), (data.long("limit") ?: 0).toString()))
        // When the service says when the oldest item expires, so does this: waiting has an end
        code == "QUOTA_EXCEEDED" && field == "items" -> data.long("frees_in")?.let { Message("quotaItemsIn", listOf(it.toString())) } ?: Message("quotaItems")
        code == "QUOTA_EXCEEDED" && field == "bytes" -> data.long("frees_in")?.let { Message("quotaBytesIn", listOf(it.toString())) } ?: Message("quotaBytes")
        // Only what the free plan shares is used up: Paid goes on, and the answer brings the way to it
        code == "GLOBAL_CIRCUIT_OPEN" && data.str("scope") == "free" -> Message("freeFull")
        code == "DEVICE_REVOKED" && data.str("reason") == "replaced" -> Message("revokedReplaced")
        code != null && code in Strings.EN.errors -> Message("errors.$code")
        else -> Message("httpFailed", listOf(status.toString()))
    }
}

/** How long until the oldest item expires and frees room, in words: "under an hour", "about 3 hours", "about 2 days" */
private fun spanEn(sec: Long): String {
    val h = (sec + 3599) / 3600
    return if (sec < 3600) "under an hour" else if (h < 48) "about $h hour${if (h == 1L) "" else "s"}" else "about ${(sec + 86399) / 86400} days"
}

private fun spanZh(sec: Long): String {
    val h = (sec + 3599) / 3600
    return if (sec < 3600) "不到 1 小时" else if (h < 48) "约 $h 小时" else "约 ${(sec + 86399) / 86400} 天"
}

/** Interface text, English and Simplified Chinese. Keys and wording follow the browser extension. */
class Strings private constructor(
    val errors: Map<String, String>,
    private val plain: Map<String, String>,
    private val formats: Map<String, (List<String>) -> String>,
) {
    fun render(m: Message): String = when {
        m.key.startsWith("errors.") -> errors[m.key.removePrefix("errors.")] ?: m.key
        m.key in formats -> formats.getValue(m.key)(m.args)
        else -> plain[m.key] ?: m.key
    }

    /** Every key this language has — the two languages must have the same set */
    val keys: Set<String> get() = errors.keys.map { "errors.$it" }.toSet() + plain.keys + formats.keys

    companion object {
        val EN = Strings(
            errors = mapOf(
                "INVALID_TOKEN" to "This device is no longer signed in — join again",
                "DEVICE_REVOKED" to "This device was removed — join again",
                "SCOPE_INSUFFICIENT" to "This token can only send",
                "DEVICE_LIMIT_REACHED" to "Device limit reached — remove a device first",
                "PAIRING_CODE_INVALID" to "This pairing code is invalid or already used. Check the device list on the device that showed it, then make a new code.",
                "PAIRING_CODE_EXPIRED" to "Pairing code expired — generate a new one",
                "PURCHASE_UNRECOVERABLE" to "We can’t find a receipt that would bring your purchase back later, so the account was not deleted. Write to support@dropit.smart-kits.xyz and we’ll delete it with you",
                "SUBSCRIPTION_ACTIVE" to "Your subscription still renews. Cancel it in the web inbox first (Devices → Manage subscription), then delete the account",
                "RATE_LIMITED" to "Sending too fast",
                "SIGNUP_LIMITED" to "Too many accounts were created on this network today. Join an existing account with a pairing code, or try again tomorrow",
                "PAIRING_LIMITED" to "Too many wrong pairing codes from this network today. Check the code on the other device and try again tomorrow",
                "TURNSTILE_REQUIRED" to "Quite a few accounts were created on this network today. Create this one in the browser at dropit.smart-kits.xyz, then join it here with a pairing code",
                "QUOTA_EXCEEDED" to "Your space is full — wait for old items to expire",
                "PAYLOAD_TOO_LARGE" to "Too large for your plan",
                "GLOBAL_CIRCUIT_OPEN" to "dropit is not taking new items right now — try again later",
                "INVALID_REQUEST" to "The service did not accept this. Update the app and try again",
                "NOT_FOUND" to "This is no longer there",
                "INTERNAL" to "dropit had a problem — try again in a moment",
                "SCHEMA_OUTDATED" to "dropit is being updated — try again in a few minutes",
                "BLOB_UNAVAILABLE" to "Files can't be sent right now — try again later",
                "TARGET_UNAVAILABLE" to "Those devices are no longer on the account",
                "ITEM_EXPIRED" to "This one has expired",
            ),
            plain = mapOf(
                "offline" to "Network unavailable",
                "offlineSlow" to "The connection is too slow — no answer came in time. Try again",
                "offlineConnect" to "Could not connect to the service. Check the network and try again",
                "offlineDns" to "Could not find the service. Check the network and try again",
                "freeFull" to "Free is at capacity right now — try again later. Paid isn’t affected.",
                "rateHour" to "Sending too fast this hour — try again in a little while",
                "quotaItems" to "Too many items are waiting — wait for old ones to expire",
                "quotaBytes" to "Your space is full — wait for old items to expire",
                "revokedReplaced" to "dropit was joined again on this phone, so this copy was signed out — join again to use it",
                "noticeLocked" to "dropit · something new",
                "realtimeOver" to "Real-time delivery trial ended",
                "realtimeFull" to "Real-time delivery is paused for today because it is a busy day — it comes back by itself after midnight UTC; opening the app still shows new items",
                "ticketsDay" to "Today's real-time delivery connections are used up — it comes back tomorrow by itself",
            ),
            formats = mapOf(
                "httpFailed" to { a -> "Request failed: HTTP ${a[0]}" },
                "tooLarge" to { a -> "Over the ${a[0]} limit for one item" },
                "rateDay" to { a -> "All of today's sends are used — sending picks up again at ${a[0]}" },
                "signupLimitedAt" to { a -> "This network has made its ${a[1]} accounts for today. Join an existing account with a pairing code, or try again after ${a[0]}" },
                "rateDayRenames" to { _ -> "Device names were changed too many times today — try again tomorrow" },
                "rateDayPairings" to { a -> "This account has added as many devices as it can today — try again after ${a[0]}" },
                "rateDayUploads" to { a -> "Today's file uploads are used up — back at ${a[0]}" },
                "rateDayDownloads" to { a -> "Today's downloads are used up — they pick up again at ${a[0]}" },
                "quotaItemsIn" to { a -> "Too many items are waiting — the oldest expires in ${spanEn(a[0].toLong())} and frees up room" },
                "quotaBytesIn" to { a -> "Your space is full — the oldest item expires in ${spanEn(a[0].toLong())} and frees up room" },
                "batchTooLarge" to { a -> "At most ${a[0]} files at once" },
                "noticeFrom" to { a -> "From ${a[0]}" },
                "noticeFiles" to { a -> "${a[0]} files" },
                "noticeTextAndFiles" to { a -> if (a[0] == "1") "1 file and a text" else "${a[0]} files and a text" },
                "noticeBacklog" to { a -> "${a[0]} new items" },
            ),
        )

        val ZH = Strings(
            errors = mapOf(
                "INVALID_TOKEN" to "这台设备已不在账号中，请重新加入",
                "DEVICE_REVOKED" to "这台设备已被移除，请重新加入",
                "SCOPE_INSUFFICIENT" to "这个 token 只能投递",
                "DEVICE_LIMIT_REACHED" to "设备数已达上限，先移除一台",
                "PAIRING_CODE_INVALID" to "配对码无效或已被使用。请在显示配对码的设备上查看设备列表，再重新生成。",
                "PAIRING_CODE_EXPIRED" to "配对码已过期，请重新生成",
                "PURCHASE_UNRECOVERABLE" to "没有找到以后能找回这笔购买的收据，账号没有删除。请写信到 support@dropit.smart-kits.xyz，我们协助你删除",
                "SUBSCRIPTION_ACTIVE" to "订阅还在自动续费。请先在网页收件箱的「设备 → 管理订阅」里取消，再删除账号",
                "RATE_LIMITED" to "投递过于频繁",
                "SIGNUP_LIMITED" to "这个网络今天建的账号太多了。可以用配对码加入已有账号，或者明天再试",
                "PAIRING_LIMITED" to "这个网络今天输错配对码的次数太多了。核对一下另一台设备上的码，明天再试",
                "TURNSTILE_REQUIRED" to "这个网络今天建的账号较多。请在浏览器里打开 dropit.smart-kits.xyz 建号，再在这里用配对码加入",
                "QUOTA_EXCEEDED" to "空间已满，等旧内容过期",
                "PAYLOAD_TOO_LARGE" to "超过了当前套餐的单条上限",
                "GLOBAL_CIRCUIT_OPEN" to "dropit 暂时不收新内容，稍后再试",
                "INVALID_REQUEST" to "服务没有接受这次请求，请更新 App 后再试",
                "NOT_FOUND" to "内容已经不在了",
                "INTERNAL" to "dropit 出了问题，请稍后再试",
                "SCHEMA_OUTDATED" to "dropit 正在更新，请过几分钟再试",
                "BLOB_UNAVAILABLE" to "文件暂时投不了，稍后再试",
                "TARGET_UNAVAILABLE" to "选的设备已不在这个账号里",
                "ITEM_EXPIRED" to "这一条已经过期",
            ),
            plain = mapOf(
                "offline" to "网络不可用",
                "offlineSlow" to "网络太慢，没等到回应。再试一次",
                "offlineConnect" to "连不上服务，请检查网络后再试",
                "offlineDns" to "找不到服务，请检查网络后再试",
                "freeFull" to "免费版的公共容量暂时用完了，请稍后再试。付费版不受影响。",
                "rateHour" to "这一小时投得太快了，稍后再试",
                "quotaItems" to "排队等收的内容太多了，等旧内容过期",
                "quotaBytes" to "空间已满，等旧内容过期",
                "revokedReplaced" to "这台手机上重新加入过 dropit，这一份已退出 —— 要用请重新加入",
                "noticeLocked" to "dropit · 新内容",
                "realtimeOver" to "实时送达的体验已结束",
                "realtimeFull" to "今天使用高峰，实时送达先暂停了，UTC 零点后自动恢复；打开 App 仍能看到新内容",
                "ticketsDay" to "今天实时送达的连接次数用完了，明天自动恢复",
            ),
            formats = mapOf(
                "httpFailed" to { a -> "请求失败 HTTP ${a[0]}" },
                "tooLarge" to { a -> "超过了单条上限 ${a[0]}" },
                "rateDay" to { a -> "今天的投递次数用完了，${a[0]} 起可以接着投" },
                "signupLimitedAt" to { a -> "这个网络今天已经建了 ${a[1]} 个账号，到上限了。可以用配对码加入已有账号，或者 ${a[0]} 以后再试" },
                "rateDayRenames" to { _ -> "今天改名的次数到上限了，明天再试" },
                "rateDayPairings" to { a -> "这个账号今天加入的设备已经够多了，${a[0]} 以后再试" },
                "rateDayUploads" to { a -> "今天的文件上传次数用完了，${a[0]} 恢复" },
                "rateDayDownloads" to { a -> "今天的下载次数用完了，${a[0]} 恢复" },
                "quotaItemsIn" to { a -> "排队等收的内容太多了，最早的一条${spanZh(a[0].toLong())}后到期，到时自动腾出位置" },
                "quotaBytesIn" to { a -> "空间已满，最早的一条${spanZh(a[0].toLong())}后到期，到时自动腾出位置" },
                "batchTooLarge" to { a -> "一次最多 ${a[0]} 个文件" },
                "noticeFrom" to { a -> "来自 ${a[0]}" },
                "noticeFiles" to { a -> "${a[0]} 个文件" },
                "noticeTextAndFiles" to { a -> "${a[0]} 个文件和一段文字" },
                "noticeBacklog" to { a -> "收到 ${a[0]} 条" },
            ),
        )

        /** Simplified Chinese when the system language is Chinese, English otherwise */
        fun forLanguage(tag: String?): Strings = if (tag?.lowercase()?.startsWith("zh") == true) ZH else EN
    }
}
