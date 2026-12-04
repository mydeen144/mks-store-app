package com.mks.store.domain

/** Landed cost: a shared amount (transport − discount) spread over the lines by their value. */
object Landed {
    /** Each line's amount plus its share of [shared]; the shares add up exactly (last line takes the rest). */
    fun share(amounts: List<Long>, shared: Long): List<Long> {
        val sum = amounts.sum()
        if (amounts.isEmpty()) return emptyList()
        if (shared == 0L || sum <= 0L) return amounts
        var given = 0L
        return amounts.mapIndexed { i, a ->
            val part = if (i == amounts.lastIndex) shared - given else Pricing.roundDiv(shared * a, sum)
            given += part
            a + part
        }
    }
}
