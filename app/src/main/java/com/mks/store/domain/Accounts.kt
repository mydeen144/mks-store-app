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
    fun expectedCash(opening: Long, billMoney: Long, upi: Long, collected: Long, purchasePaid: Long, supplierPaid: Long, expenses: Long): Long =
        opening + (billMoney - upi) + collected - purchasePaid - supplierPaid - expenses
}
