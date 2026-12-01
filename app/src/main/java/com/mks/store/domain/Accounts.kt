package com.mks.store.domain

/** The shop's money sums in one place, so every screen shows the same numbers. */
object Accounts {
    /**
     * Real profit = what items earned over cost (returns already negative) + round-off
     * - discounts - taken home - spoiled - shop expenses.
     */
    fun profit(margin: Long, roundOff: Long, discount: Long, homeUse: Long, waste: Long, expenses: Long): Long =
        margin + roundOff - discount - homeUse - waste - expenses

    /**
     * Cash that should be in the drawer at closing.
     * [billMoney] = money received on bills (cash + UPI, refunds negative); the UPI part goes to the bank, not the drawer.
     */
    /** [varavuNet]: change kept / advances taken in cash minus வரவு given back (customers − suppliers) */
    fun expectedCash(opening: Long, billMoney: Long, upi: Long, collected: Long, purchasePaid: Long, supplierPaid: Long, expenses: Long, varavuNet: Long = 0): Long =
        opening + (billMoney - upi) + collected - purchasePaid - supplierPaid - expenses + varavuNet
}

/** Low-stock rule, the same everywhere (dashboard, Stock, buy lists, alerts). */
object StockLevel {
    /** default: alert at 20% of the stock after the last purchase */
    const val DEFAULT_PCT = 20

    fun isLow(current: Long, minStock: Long, fullStock: Long, pct: Int): Boolean =
        (minStock > 0 && current <= minStock) || (fullStock > 0 && current * 100 <= fullStock * pct)

    /** 0..1 of the full level, or null when there is nothing to compare with */
    fun fraction(current: Long, fullStock: Long): Float? =
        if (fullStock > 0) (current.toFloat() / fullStock).coerceIn(0f, 1f) else null
}
