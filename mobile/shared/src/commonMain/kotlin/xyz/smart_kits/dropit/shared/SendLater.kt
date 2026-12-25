package xyz.smart_kits.dropit.shared

// A drop made while the service cannot be reached is not a failure to be dealt with: it stays on the phone and goes out by itself
// once there is a connection. What decides that is here, so it can be tried without a phone.

/** How long a drop waits for a connection. After that it is an ordinary "not sent": something sent days later is no longer expected */
const val SEND_WAIT_MS = 3L * 86_400_000

/** Whether a drop that found no connection goes on waiting */
fun keepsWaiting(createdAt: Long, nowMs: Long): Boolean = nowMs - createdAt < SEND_WAIT_MS

/**
 * Whether a join put the phone back on the account it was on: true, false, or null when that can't be known (an older version did not
 * write the account down). [continued]: the old key was sent along, without which nothing ties the two together.
 */
fun sameAccount(continued: Boolean, before: String?, now: String?): Boolean? = when {
    !continued -> false
    before == null || now == null -> null
    else -> before == now
}

enum class LaterStep {
    /** Send it */
    GO,
    /** Its card was just cleared and that can still be undone: look again in a while */
    HOLD,
    /** Its card is gone (cancelled, or the phone left the account it was written in): what was held goes, and nothing is sent */
    DROP,
    /** It has waited too long ([SEND_WAIT_MS]): it becomes an ordinary "not sent", which the person can still send by hand */
    EXPIRED,
    /** It is no longer waiting: it went, or stopped for a reason a connection does not change */
    NOTHING,
}

/**
 * What a run that starts by itself does. The card in the list is the person's say over it: without the card nothing is sent, so a drop
 * written in one account can never go out in another.
 */
fun laterStep(waiting: Boolean, inList: Boolean, undoOpen: Boolean, inTime: Boolean = true): LaterStep = when {
    !waiting -> LaterStep.NOTHING
    inList && !inTime -> LaterStep.EXPIRED
    inList -> LaterStep.GO
    undoOpen -> LaterStep.HOLD
    else -> LaterStep.DROP
}
