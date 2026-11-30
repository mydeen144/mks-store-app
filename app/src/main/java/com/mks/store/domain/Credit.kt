package com.mks.store.domain

/** How long money has been pending, and UPI payment links. Pure logic, no Android. */
object Aging {
    /** One ledger movement: + adds to what is owed, - pays it off. */
    data class Move(val at: Long, val amount: Long)

    /**
     * When the oldest still-unpaid money was given.
     * Payments clear the oldest dues first (first in, first out).
     * Returns null when nothing is pending.
     */
    fun oldestUnpaidAt(moves: List<Move>): Long? {
        val open = ArrayDeque<LongArray>() // [at, remaining]
        var advance = 0L // paid more than owed
        for (m in moves.sortedBy { it.at }) {
            if (m.amount > 0) {
                var add = m.amount
                if (advance > 0) {
                    val use = minOf(advance, add); advance -= use; add -= use
                }
                if (add > 0) open.addLast(longArrayOf(m.at, add))
            } else if (m.amount < 0) {
                var pay = -m.amount
                while (pay > 0 && open.isNotEmpty()) {
                    val first = open.first()
                    val use = minOf(pay, first[1])
                    first[1] -= use; pay -= use
                    if (first[1] == 0L) open.removeFirst()
                }
                advance += pay
            }
        }
        return open.firstOrNull()?.get(0)
    }

    fun days(since: Long, now: Long = System.currentTimeMillis()): Int =
        ((Days.startOfDay(now) - Days.startOfDay(since)) / 86_400_000L).toInt().coerceAtLeast(0)

    /** 0 = fresh, 1 = 7+ days, 2 = 15+ days, 3 = 30+ days */
    fun bucket(days: Int): Int = when {
        days >= 30 -> 3
        days >= 15 -> 2
        days >= 7 -> 1
        else -> 0
    }
}

object Upi {
    /** upi://pay link that any UPI app (GPay, PhonePe, Paytm) opens with the amount filled in. */
    fun link(vpa: String, payee: String, amountPaise: Long, note: String): String {
        fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8").replace("+", "%20")
        val am = Fmt.plainRupees(amountPaise)
        return "upi://pay?pa=" + enc(vpa.trim()) + "&pn=" + enc(payee) + "&am=" + am + "&cu=INR&tn=" + enc(note)
    }

    fun valid(vpa: String): Boolean = Regex("^[A-Za-z0-9._-]{2,}@[A-Za-z][A-Za-z0-9.]{1,}$").matches(vpa.trim())
}
