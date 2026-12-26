package io.github.tbgardner.fitness.backend.testprovider

import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** ARCH-004 §11.2: the stand-in refuses the sign-in that would take a month's count of billed users past this (50 are free). */
const val MONTHLY_USER_CAP = 45

/** ARCH-004 AP-7: the partition of a month's count is `TESTPROVIDER#<yyyy-MM>`. */
const val USAGE_PARTITION_PREFIX = "TESTPROVIDER#"

/** The sort key of the first sign-in of a user in the month (AP-7). */
fun seenSortKey(userName: String): String = "SEEN#$userName"

/** The sort key of one deletion of a user in the month (AP-7): a user deleted and created again is billed again. */
fun deletedSortKey(userName: String, sub: String): String = "DELETED#$userName#$sub"

/** The calendar month of an instant in UTC, as AWS bills it: `yyyy-MM`. */
val USAGE_MONTH: DateTimeFormatter = DateTimeFormatter.ofPattern("uuuu-MM", Locale.ROOT).withZone(ZoneOffset.UTC)

/** The items of AP-7, in the dev data table. The stand-in's role has only PutItem and Query, on `TESTPROVIDER#*`. */
interface UsageStore {
    /** The sort keys of the month's partition (Query, all pages): about 45. */
    fun sortKeys(month: String): List<String>

    /** A conditional put: the item must not exist yet. */
    fun putIfAbsent(month: String, sortKey: String)

    /** A plain put. */
    fun put(month: String, sortKey: String)
}

/** The answer to a sign-in: let it through, or refuse it because the month's count is at the cap. */
sealed interface Admission {
    /** [counted] is true when this sign-in added a unit (the first of this user in the month). */
    data class Allowed(val counted: Boolean) : Admission

    /** The month's count was [count] units, at the cap. */
    data class Refused(val count: Int) : Admission
}

/**
 * ARCH-004 D-8, AP-7: the monthly count of billed Cognito users of `TestApple_` and `TestGoogle_`. One unit for the first
 * sign-in of a user name in a calendar month, one more for each deletion of such a user. A sign-in that would take the count
 * past [cap] is refused, so a run fails loudly instead of billing. Not safe against two sign-ins of new users at the very same
 * moment; the tests sign in one after the other, and the cap sits 5 below what is free.
 */
class MonthlyUsage(private val store: UsageStore, private val cap: Int = MONTHLY_USER_CAP) {
    /** Counts the sign-in of [userName] (`TestApple_<id>` or `TestGoogle_<id>`) at [now], or refuses it. */
    fun admit(userName: String, now: Instant): Admission {
        val month = USAGE_MONTH.format(now)
        val keys = store.sortKeys(month)
        if (seenSortKey(userName) in keys) return Admission.Allowed(counted = false)
        if (keys.size >= cap) return Admission.Refused(keys.size)
        store.putIfAbsent(month, seenSortKey(userName))
        return Admission.Allowed(counted = true)
    }

    /** One more unit for the deletion of [userName] (Cognito sub [sub]) at [now]; the deletion function does this in dev. */
    fun recordDeletion(userName: String, sub: String, now: Instant) {
        store.put(USAGE_MONTH.format(now), deletedSortKey(userName, sub))
    }

    /** The month's count of billed users so far. */
    fun count(now: Instant): Int = store.sortKeys(USAGE_MONTH.format(now)).size
}
