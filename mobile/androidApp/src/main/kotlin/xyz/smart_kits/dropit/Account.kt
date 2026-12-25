package xyz.smart_kits.dropit

import android.annotation.SuppressLint
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import android.content.Context
import android.os.Build
import android.provider.Settings
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import xyz.smart_kits.dropit.shared.Answer
import xyz.smart_kits.dropit.shared.ApiError
import xyz.smart_kits.dropit.shared.DropitClient
import xyz.smart_kits.dropit.shared.Failure
import xyz.smart_kits.dropit.shared.OfflineError
import xyz.smart_kits.dropit.shared.Requests
import xyz.smart_kits.dropit.shared.createAccount
import xyz.smart_kits.dropit.shared.deviceKey
import xyz.smart_kits.dropit.shared.sameAccount

/** What `/v1/me` says, as far as this app uses it */
data class Me(
    val plan: String,
    val devicesUsed: Int,
    val devicesLimit: Int,
    val itemBytesLimit: Long?,
    val bytesUsed: Long,
    val bytesLimit: Long,
    /** Lifetime or a year — or null on the free plan */
    val paidKind: String?,
    val paidUntil: Long?,
    /** Where a free account upgrades; the service gives it to free accounts only */
    val upgradeUrl: String?,
    /** Whether subscribing starts with the first month at its own price: once per account; unless the service says no, yes */
    val trialAvailable: Boolean,
    /** Whether this account may keep a live connection (a paid plan, or the free trial's days); null when the service did not say */
    val wsAvailable: Boolean? = null,
    /** When the free trial of the live connection ends (epoch ms); null on a paid plan, or when not said */
    val realtimeUntil: Long? = null,
    /** When the account was made (epoch ms); null when not said */
    val createdAt: Long? = null,
    /** How many days the free trial of the live connection lasts, as the service says it now; null when not said */
    val trialDays: Int? = null,
    /** How many items this account has sent since it was made (counted by the service; may be a little high, so it is said "has sent N", never "exactly") */
    val itemsTotal: Int? = null,
    /** How many items were sent today (a UTC day) and how many a day the plan allows; null when not said */
    val itemsToday: Int? = null,
    val itemsPerDay: Int? = null,
    /** How many days the service keeps what is sent on this account; null when not said */
    val keptDays: Int? = null,
    /** A paid plan that just ended keeps its terms for what was already sent until this time (epoch ms); null when there is no such time */
    val paidGraceUntil: Long? = null,
    /** Whether the paid plan renews by itself (a subscription); null when not said */
    val renews: Boolean? = null,
    /** Whether there is a page to manage the subscription in */
    val canManage: Boolean = false,
    /** The short account code as the service gives it; null when not said */
    val accountTagGiven: String? = null,
) {
    /** The code to show: the service's, else worked out from [createdAt]; null when neither is usable */
    val accountTag: String? get() = accountTag(accountTagGiven, createdAt)
    val paid: Boolean get() = plan == "paid"
    /** A plan that does not end: the service says lifetime (or gives no end date). Never guessed from a date */
    val lifetime: Boolean get() = isLifetime(paid, paidKind, paidUntil)

    companion object {
        fun from(o: JsonObject) = Me(
            plan = o["plan"]?.jsonPrimitive?.contentOrNull ?: "free",
            devicesUsed = o["devices_used"]?.jsonPrimitive?.intOrNull ?: 0,
            devicesLimit = o["devices_limit"]?.jsonPrimitive?.intOrNull ?: 0,
            itemBytesLimit = o["item_bytes_limit"]?.jsonPrimitive?.longOrNull,
            bytesUsed = o["bytes_used"]?.jsonPrimitive?.longOrNull ?: 0,
            bytesLimit = o["bytes_limit"]?.jsonPrimitive?.longOrNull ?: 0,
            paidKind = o["paid_kind"]?.jsonPrimitive?.contentOrNull,
            paidUntil = o["paid_until"]?.jsonPrimitive?.longOrNull,
            upgradeUrl = o["upgrade_url"]?.jsonPrimitive?.contentOrNull,
            trialAvailable = o["trial_available"]?.jsonPrimitive?.booleanOrNull ?: true,
            wsAvailable = o["ws_available"]?.jsonPrimitive?.booleanOrNull,
            realtimeUntil = o["realtime_until"]?.jsonPrimitive?.longOrNull,
            createdAt = o["created_at"]?.jsonPrimitive?.longOrNull,
            trialDays = o["trial_days"]?.jsonPrimitive?.intOrNull,
            itemsTotal = o["items_total"]?.jsonPrimitive?.intOrNull,
            itemsToday = o["items_today"]?.jsonPrimitive?.intOrNull,
            itemsPerDay = o["items_per_day"]?.jsonPrimitive?.intOrNull,
            keptDays = o["kept_days"]?.jsonPrimitive?.intOrNull,
            paidGraceUntil = o["paid_grace_until"]?.jsonPrimitive?.longOrNull,
            renews = o["renews"]?.jsonPrimitive?.booleanOrNull,
            canManage = o["can_manage"]?.jsonPrimitive?.booleanOrNull == true,
            accountTagGiven = o["account_tag"]?.jsonPrimitive?.contentOrNull,
        )
    }
}

/** How long leaving waits for the service to take this device off before leaving anyway */
private const val SIGN_OUT_WAIT_MS = 5_000L

class Account(
    private val context: Context, private val store: Store, private val client: DropitClient,
    /** The account on this phone is not (known to be) the one before it: what was kept of the old one (letters, devices) goes */
    private val onOtherAccount: () -> Unit = {},
    /** It may be the same account, but this phone can't tell: what was kept stays to be seen, and nothing of it goes out by itself */
    private val onUnsureAccount: () -> Unit = {},
) {
    val signedIn: Boolean get() = store.tokenNow() != null

    /** The phone's own name ("Redmi K70"), or maker and model */
    fun deviceName(): String =
        Settings.Global.getString(context.contentResolver, "device_name")?.takeIf { it.isNotBlank() }
            ?: "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}"

    /** This app on this phone. ANDROID_ID is per app signing key, so a reinstall gives the same value. */
    @SuppressLint("HardwareIds")
    fun fingerprint(): String? = runCatching {
        val id = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID).orEmpty()
        deviceKey("android", listOf(id, Build.MANUFACTURER, Build.MODEL))
    }.getOrNull()

    suspend fun join(code: String): Unit {
        // This phone's old key is sent along: when the service takes it as this device's place, it is the same account again and what
        // was kept stays. With no old key (never joined, or left by hand and cleaned), nothing ties the new account to the old one
        val continued = store.previousToken != null
        signIn(client.send(Requests.claim(code.trim().uppercase(), deviceName(), fingerprint(), store.previousToken)), continued)
    }

    /** `onPreparing`: told when the service has asked for a little computing first, and when that is done */
    suspend fun createAccount(onPreparing: (Boolean) -> Unit = {}) =
        signIn(client.createAccount(deviceName(), fingerprint(), onPreparing), continued = false)   // a new account is never the old one

    /**
     * An account just created is a free one: written down at once as what `/v1/me` would say, so the home screen can show its plan
     * without waiting for the first answer (on a slow connection that is several seconds). The numbers are the ones the app already
     * has from the service's plan list; the next real answer replaces all of it.
     */
    fun assumeFree(devices: Int, spaceBytes: Long, fileBytes: Long) {
        store.meJson = JsonObject(mapOf(
            "plan" to kotlinx.serialization.json.JsonPrimitive("free"),
            "devices_used" to kotlinx.serialization.json.JsonPrimitive(1),
            "devices_limit" to kotlinx.serialization.json.JsonPrimitive(devices),
            "bytes_used" to kotlinx.serialization.json.JsonPrimitive(0),
            "bytes_limit" to kotlinx.serialization.json.JsonPrimitive(spaceBytes),
            "item_bytes_limit" to kotlinx.serialization.json.JsonPrimitive(fileBytes),
        )).toString()
    }

    private fun signIn(a: Answer, continued: Boolean) {
        // Signed out from outside (the key was refused) the screen goes to the join page at once and nothing is cleaned there, so the
        // cleaning happens here, at the join: before the new key is written, so nothing of the old account is shown under the new one
        // An old key was sent along, but the code was another account's: that shows only in the answer
        val user = a.str("user_id")
        when (sameAccount(continued, store.userId, user)) {
            false -> onOtherAccount()
            null -> onUnsureAccount()
            true -> {}
        }
        store.userId = user
        store.signedIn(a.str("token") ?: error("no token in answer"), a.str("device_id") ?: "")
    }

    /**
     * Leave the account on this phone: remove this device first, so its slot is free at once.
     * Offline, it can't be removed now; the key is kept as previous_token either way, so joining again
     * on this phone takes this device's place.
     */
    suspend fun signOut() = leaving {
        // Bounded: on a slow or half-dead connection the request could otherwise hold the screen for a minute. Not removed in time
        // is the same as offline: the key is kept as previous_token below, and joining again takes this device's place
        store.deviceId?.let { id -> withTimeoutOrNull(SIGN_OUT_WAIT_MS) { runCatching { client.send(Requests.revoke(id)) } } }
        store.forget()
    }

    /** Delete the account and everything on it from the service, then leave it here. Fails when the service did not do it: nothing changes then */
    suspend fun delete() = leaving {
        client.send(Requests.deleteAccount())
        store.forget()
    }

    /** Seen through to the end: the first screen may take over (and end the one that asked) as soon as the key is refused */
    private suspend fun leaving(work: suspend () -> Unit) = withContext(NonCancellable) {
        store.leaving = true
        // What was kept of the account goes with it: the letters and the devices
        try { work(); onOtherAccount() } finally { store.leaving = false }
    }

    /** The largest single item the plan takes, as last kept on this phone; null when not known. Reads only what is kept: never asks the service */
    fun cachedItemBytesLimit(): Long? =
        store.meJson?.let { runCatching { Json.parseToJsonElement(it).jsonObject["item_bytes_limit"]?.jsonPrimitive?.longOrNull }.getOrNull() }

    /**
     * The account line: cached for an hour, refreshed when asked. Null when it can't be had. [stale]: whatever was kept, however old, is
     * fine — for drawing a screen at once while the real answer is on its way (the caller asks again with [fresh]).
     */
    suspend fun me(fresh: Boolean = false, stale: Boolean = false): Me? {
        val cached = store.meJson?.let { runCatching { Json.parseToJsonElement(it).jsonObject }.getOrNull() }
        if (!fresh && cached != null && (stale || System.currentTimeMillis() - store.meAt < 3_600_000)) return Me.from(cached)
        return try {
            val data = client.send(Requests.me()).data
            store.meJson = data.toString()
            Me.from(data)
        } catch (e: ApiError) {
            if (e.failure == Failure.AUTH_LOST) store.forget(e.sentence().key)
            cached?.let(Me::from)
        } catch (e: OfflineError) {
            cached?.let(Me::from)
        }
    }
}

fun isLifetime(paid: Boolean, kind: String?, until: Long?): Boolean = paid && (kind == "life" || until == null)
