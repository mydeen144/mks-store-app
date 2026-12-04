package com.mks.store.domain

/**
 * Fair price maths. All % are basis points (100 bp = 1%). Money in paise. Integers only.
 *
 *  real cost  = bought price ÷ (1 − loss%)          loss = spoiled, broken, lost while splitting
 *  price      = real cost ÷ (1 − margin%)           margin = profit as a share of the selling price
 *
 * The loss goes openly into the price, never into a short weight. The price never goes above MRP,
 * never below the real cost without the owner seeing the loss, and is never raised by itself.
 */
object PriceEngine {
    data class Rule(val category: String, val lossBp: Int, val minBp: Int, val recBp: Int, val maxBp: Int)

    /** Starting values: small loss, modest profit. The owner can change every one. */
    val defaults: List<Rule> = listOf(
        Rule(Catalog.VEG, 800, 1000, 1500, 2000),
        Rule(Catalog.FRUIT, 1000, 1000, 1500, 2200),
        Rule(Catalog.MILK, 0, 100, 400, 800),
        Rule(Catalog.GRAIN, 100, 300, 600, 1000),
        Rule(Catalog.FLOUR, 100, 400, 700, 1000),
        Rule(Catalog.OIL, 0, 200, 400, 600),
        Rule(Catalog.SPICE, 100, 800, 1200, 1800),
        Rule(Catalog.SUGAR, 100, 300, 500, 800),
        Rule(Catalog.TEA, 0, 600, 1000, 1500),
        Rule(Catalog.SOAP, 0, 800, 1200, 1800),
        Rule(Catalog.SNACK, 100, 800, 1200, 1800),
        Rule(Catalog.HOME, 0, 1000, 1500, 2200),
        Rule("", 100, 600, 1000, 1500)
    )

    /** The most a loss can count for, whatever the data says. */
    const val MAX_LOSS_BP = 2500

    fun defaultFor(category: String): Rule = defaults.firstOrNull { it.category == category } ?: defaults.last().copy(category = category)

    private fun ceilDiv(a: Long, b: Long): Long = if (a <= 0) 0 else (a + b - 1) / b

    fun realCost(cost: Long, lossBp: Int): Long {
        val l = lossBp.coerceIn(0, MAX_LOSS_BP)
        return ceilDiv(cost * 10_000, (10_000 - l).toLong())
    }

    /** Exact price for this margin on the real cost (before rounding). */
    fun priceFor(realCost: Long, marginBp: Int): Long {
        val m = marginBp.coerceIn(0, 9000)
        return ceilDiv(realCost * 10_000, (10_000 - m).toLong())
    }

    /** Round to ₹1 (to 50 paise under ₹20), but never below the real cost; never above MRP. */
    fun roundPrice(price: Long, realCost: Long, mrp: Long = 0): Long {
        val step = if (price < 2_000) 50L else 100L
        var r = ((price + step / 2) / step) * step
        if (r < realCost) r = ((realCost + step - 1) / step) * step
        if (mrp > 0 && r > mrp) r = mrp
        return r
    }

    /** Profit as a share of the selling price, in bp. */
    fun marginBp(sell: Long, realCost: Long): Int = if (sell <= 0) 0 else ((sell - realCost) * 10_000 / sell).toInt()

    /** Profit as a share of the cost (markup), in bp. */
    fun markupBp(sell: Long, realCost: Long): Int = if (realCost <= 0) 0 else ((sell - realCost) * 10_000 / realCost).toInt()

    data class Suggestion(val label: Int, val price: Long, val profit: Long, val marginBp: Int)

    /** 0 = customer-friendly (min), 1 = balanced (recommended), 2 = higher (max). */
    fun suggest(cost: Long, lossBp: Int, rule: Rule, mrp: Long = 0): List<Suggestion> {
        if (cost <= 0) return emptyList()
        val rc = realCost(cost, lossBp)
        return listOf(rule.minBp, rule.recBp, rule.maxBp).mapIndexed { i, m ->
            val p = roundPrice(priceFor(rc, m), rc, mrp)
            Suggestion(i, p, p - rc, marginBp(p, rc))
        }.distinctBy { it.price }
    }

    /**
     * Loss seen in this shop: what was spoiled or went missing at stock count,
     * out of everything that left the shelf. Null when there is too little to go on.
     */
    fun learnedLossBp(sold: Long, wasted: Long, shrink: Long, minOut: Long): Int? {
        val lost = wasted.coerceAtLeast(0) + shrink.coerceAtLeast(0)
        val out = sold.coerceAtLeast(0) + lost
        if (out < minOut || sold <= 0) return null
        return (lost * 10_000 / out).toInt().coerceIn(0, MAX_LOSS_BP)
    }

    enum class Flag { LOSS, LOW, HIGH, OVER_MRP, NO_COST }

    /** What is wrong with a selling price, worst first; empty = fine. */
    fun check(sell: Long, cost: Long, lossBp: Int, rule: Rule, mrp: Long): List<Flag> {
        if (cost <= 0) return listOf(Flag.NO_COST)
        val rc = realCost(cost, lossBp)
        val out = ArrayList<Flag>()
        if (mrp > 0 && sell > mrp) out += Flag.OVER_MRP
        if (sell < rc) out += Flag.LOSS
        else {
            val m = marginBp(sell, rc)
            if (m < rule.minBp && !(mrp > 0 && sell == mrp)) out += Flag.LOW
            if (m > rule.maxBp) out += Flag.HIGH
        }
        return out
    }
}
