package com.mks.store.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/*
 * Money is always stored as paise (Long). ₹132.50 -> 13250
 * Quantity is always stored in base units (Long): grams, ml or pieces.
 * Rates are per 1 kg / 1 L / 1 piece.
 */

object UnitType {
    const val WEIGHT = "WEIGHT"
    const val VOLUME = "VOLUME"
    const val PIECE = "PIECE"
}

object MarginType {
    /** marginValue = basis points (250 = 2.5%) */
    const val PERCENT = "PERCENT"
    /** marginValue = paise per kg / L / piece */
    const val FIXED = "FIXED"
}

object PartyType {
    const val CUSTOMER = "CUSTOMER"
    const val SUPPLIER = "SUPPLIER"
}

object BillStatus {
    const val PAID = "PAID"
    const val CREDIT = "CREDIT"
    const val PARTIAL = "PARTIAL"
    const val CANCELLED = "CANCELLED"
    /** goods brought back by a customer: amounts are negative */
    const val RETURN = "RETURN"
    /** loose stock packed into packets: out of one item, into another */
    const val REPACK = "REPACK"
}

object EntryMode {
    const val QTY = "QTY"
    const val AMOUNT = "AMOUNT"
}

object MoveType {
    const val PURCHASE = "PURCHASE"
    const val SALE = "SALE"
    const val HOME_USE = "HOME_USE"
    const val ADJUST = "ADJUST"
    const val CANCEL = "CANCEL"
    /** spoiled / damaged / expired: off stock and off profit */
    const val WASTE = "WASTE"
    const val RETURN = "RETURN"
}

/**
 * Ledger amounts are signed.
 * Customer: + means customer owes the shop more. Supplier: + means the shop owes the supplier more.
 * Balance of a party = SUM(amountPaise).
 */
object LedgerType {
    const val CREDIT = "CREDIT"
    const val PAYMENT = "PAYMENT"
    const val OPENING = "OPENING"
    const val CANCEL = "CANCEL"
    /** "வரவு": money the shop holds for the person (change not given, advance). Negative amount. Cash. */
    const val ADVANCE = "ADVANCE"
    /** same as ADVANCE but it came by UPI, so it is not in the drawer */
    const val ADVANCE_UPI = "ADVANCE_UPI"
    /** வரவு given back in cash. Positive amount. */
    const val REFUND = "REFUND"
    /** வரவு used to pay a bill. Positive amount. No cash moves. */
    const val USE = "USE"
    /** goods sent back to a supplier: we owe them less. Negative amount. */
    const val PRETURN = "PRETURN"
}

@Entity(tableName = "products", indices = [Index("isActive")])
data class Product(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nameTa: String,
    val nameEn: String,
    val aliases: String = "",
    val unitType: String,
    val costPaise: Long,
    val marginType: String,
    val marginValue: Long,
    val minStock: Long = 0,
    val currentStock: Long = 0,
    val isDaily: Boolean = false,
    val isActive: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis(),
    /** shelf group, e.g. "காய்கறி"; "" for items the owner added without one */
    @ColumnInfo(defaultValue = "")
    val category: String = "",
    /** stock right after the last purchase / count: the low-stock % is measured against this */
    @ColumnInfo(defaultValue = "0")
    val fullStock: Long = 0,
    /** short billing code, e.g. "V01" */
    @ColumnInfo(defaultValue = "")
    val code: String = "",
    /** picture on the billing tile; "" = guess from the name */
    @ColumnInfo(defaultValue = "")
    val emoji: String = "",
    /** packet barcode, digits */
    @ColumnInfo(defaultValue = "")
    val barcode: String = "",
    /** printed MRP per unit; 0 = none. The price may never go above it. */
    @ColumnInfo(defaultValue = "0")
    val mrpPaise: Long = 0,
    /** this item's own loss % in bp; -1 = use the group's (or what the shop's data shows) */
    @ColumnInfo(defaultValue = "-1")
    val lossBp: Int = -1,
    /** price at a nearby shop, for comparison; 0 = not known */
    @ColumnInfo(defaultValue = "0")
    val compPaise: Long = 0,
    /** earliest expiry date (day start) of the stock on the shelf; 0 = none / not tracked */
    @ColumnInfo(defaultValue = "0")
    val expiryDay: Long = 0,
    /** price per unit for bulk buyers (hotels, shops); 0 = same as normal */
    @ColumnInfo(defaultValue = "0")
    val wholesalePaise: Long = 0
)

/**
 * Another way to sell or buy an item, made by the owner:
 * "1 தேங்காய்" ≈ 350 g (priced by weight), "சில்லு" 45 g for ₹5 (fixed price), "டஜன்" = 12, "மூட்டை" = 25 kg (for buying).
 */
@Entity(tableName = "product_units")
data class ProductUnit(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productId: Long,
    val name: String,
    /** how much of the base unit (g / ml / pieces) one of these is */
    val qty: Long,
    /** fixed price for one; 0 = worked out from the per-kg / per-piece rate */
    val pricePaise: Long,
    /** true = a buying pack (bag, box); false = a selling unit */
    val forBuy: Boolean
)

/** Money taken out of / put into the drawer that is not a sale or an expense (owner's own money). */
@Entity(tableName = "cash_moves")
data class CashMove(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** + put in, − taken out */
    val amountPaise: Long,
    val note: String,
    val createdAt: Long
)

/** A bill put on hold, or a phone / delivery order, to finish later. [data] = the lines as text. */
@Entity(tableName = "held_bills")
data class HeldBill(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val partyId: Long?,
    val note: String,
    val delivery: Boolean,
    val data: String,
    val createdAt: Long
)

/** Sales and profit of one shelf group. */
data class CatProfit(val category: String, val sales: Long, val margin: Long)

/** What was bought from one supplier in a period. */
data class SupplierSum(val partyId: Long, val total: Long, val lastAt: Long)

/** Total stock movement of one kind for one item. */
data class MoveSum(val productId: Long, val type: String, val qty: Long)

/** Fair-price rule for a group: loss and the profit range, in bp. Owner can edit. */
@Entity(tableName = "price_rules")
data class PriceRule(
    @PrimaryKey val category: String,
    val lossBp: Int,
    val minBp: Int,
    val recBp: Int,
    val maxBp: Int
)

@Entity(tableName = "price_history", indices = [Index("productId")])
data class PriceHistory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productId: Long,
    val costPaise: Long,
    val createdAt: Long,
    /** selling price per unit at that time; 0 = not recorded (old rows) */
    @ColumnInfo(defaultValue = "0")
    val sellPaise: Long = 0
)

@Entity(tableName = "parties", indices = [Index("type")])
data class Party(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String = "",
    val type: String,
    val createdAt: Long = System.currentTimeMillis(),
    /** most credit we agree to give; 0 = no limit. Never any interest. */
    @ColumnInfo(defaultValue = "0")
    val limitPaise: Long = 0,
    /** agreed days to pay back; 0 = not set */
    @ColumnInfo(defaultValue = "0")
    val dueDays: Int = 0,
    /** buys in bulk: gets the wholesale price */
    @ColumnInfo(defaultValue = "0")
    val wholesale: Boolean = false
)

data class PartyBalance(
    @Embedded val party: Party,
    val balance: Long
)

@Entity(tableName = "bills", indices = [Index("createdAt"), Index("partyId")])
data class Bill(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val partyId: Long?,
    val subtotalPaise: Long,
    val roundOffPaise: Long,
    val totalPaise: Long,
    val receivedPaise: Long,
    val changePaise: Long,
    val creditPaise: Long,
    val status: String,
    val createdAt: Long,
    /** part of the money received by UPI (GPay / PhonePe), the rest was cash */
    @ColumnInfo(defaultValue = "0")
    val upiPaise: Long = 0,
    /** discount given on this bill (taken off before round-off) */
    @ColumnInfo(defaultValue = "0")
    val discountPaise: Long = 0,
    /** for a RETURN: the bill the goods came from */
    val returnOf: Long? = null,
    /** change not given back, kept as the customer's வரவு */
    @ColumnInfo(defaultValue = "0")
    val keptPaise: Long = 0,
    /** part of the total paid from the customer's வரவு */
    @ColumnInfo(defaultValue = "0")
    val fromVaravuPaise: Long = 0
)

@Entity(tableName = "bill_items", indices = [Index("billId"), Index("productId")])
data class BillItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val billId: Long,
    val productId: Long,
    val productName: String,
    val unitType: String,
    val qty: Long,
    val entryMode: String,
    val sellRatePaise: Long,
    val costRatePaise: Long,
    val amountPaise: Long,
    val costPaise: Long
)

@Entity(tableName = "purchases", indices = [Index("createdAt")])
data class Purchase(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val partyId: Long?,
    /** what the supplier is owed for it (after their discount); negative for goods sent back */
    val totalPaise: Long,
    val paidPaise: Long,
    val creditPaise: Long,
    val createdAt: Long,
    /** discount the supplier gave on this bill */
    @ColumnInfo(defaultValue = "0")
    val discountPaise: Long = 0,
    /** transport / loading paid in cash for this lot: goes into the item cost, not into expenses */
    @ColumnInfo(defaultValue = "0")
    val extraPaise: Long = 0,
    /** goods sent back to the supplier: the purchase they came from */
    val returnOf: Long? = null,
    /** the payment went by UPI, not from the drawer */
    @ColumnInfo(defaultValue = "0")
    val paidUpi: Boolean = false
)

@Entity(tableName = "purchase_items", indices = [Index("purchaseId"), Index("productId")])
data class PurchaseItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val purchaseId: Long,
    val productId: Long,
    val qty: Long,
    val costRatePaise: Long,
    val amountPaise: Long
)

@Entity(tableName = "stock_moves", indices = [Index("productId"), Index("createdAt"), Index("type")])
data class StockMove(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productId: Long,
    val qtyChange: Long,
    val type: String,
    val valuePaise: Long,
    val refId: Long?,
    val createdAt: Long,
    /** why stock was changed by hand */
    @ColumnInfo(defaultValue = "")
    val note: String = ""
)

@Entity(tableName = "ledger", indices = [Index("partyId"), Index("createdAt")])
data class LedgerEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val partyId: Long,
    val type: String,
    val amountPaise: Long,
    val billId: Long? = null,
    val purchaseId: Long? = null,
    val note: String = "",
    val createdAt: Long,
    /** money moved by UPI, not through the drawer */
    @ColumnInfo(defaultValue = "0")
    val upi: Boolean = false
)

@Entity(tableName = "settings")
data class Setting(
    @PrimaryKey val k: String,
    val v: String
)

data class BillTotal(
    val createdAt: Long,
    val totalPaise: Long
)

/** Sales of one item over a period (from bill lines). */
data class ItemStat(
    val productId: Long,
    val name: String,
    val unitType: String,
    val qty: Long,
    val sales: Long,
    val margin: Long,
    /** how many bills (customers) bought it */
    val bills: Int = 0
)

/** Shop running costs: rent, current, transport, wages… They come off the profit. */
@Entity(tableName = "expenses", indices = [Index("createdAt")])
data class Expense(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String,
    val amountPaise: Long,
    val note: String = "",
    val createdAt: Long,
    /** paid by UPI, so not from the drawer */
    @ColumnInfo(defaultValue = "0")
    val upi: Boolean = false
)

/**
 * One shop day. Day In saves the counted opening cash ([createdAt] = opening time).
 * Day Out fills [expectedPaise], [countedPaise] and [closedAt]. [day] = start of that day (ms).
 */
@Entity(tableName = "day_close")
data class DayClose(
    @PrimaryKey val day: Long,
    val openingPaise: Long,
    val expectedPaise: Long,
    val countedPaise: Long,
    val createdAt: Long,
    val closedAt: Long? = null,
    /** shop closed that day (leave): no reminders, no Day Out */
    @ColumnInfo(defaultValue = "0")
    val leave: Boolean = false,
    /** open-close times of the day, "openMs-closeMs;openMs-" (the shop can open again after Day Out) */
    @ColumnInfo(defaultValue = "")
    val sessions: String = ""
) {
    /** (open, close or null while open) */
    fun sessionList(): List<Pair<Long, Long?>> {
        if (sessions.isBlank()) return listOf(createdAt to closedAt)
        return sessions.split(';').filter { it.isNotBlank() }.mapNotNull { part ->
            val a = part.split('-')
            val o = a.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
            o to a.getOrNull(1)?.toLongOrNull()
        }
    }
}

/** A special day the owner added (local temple festival, a wedding nearby…). */
@Entity(tableName = "special_days")
data class SpecialDay(
    @PrimaryKey val day: Long,
    val title: String,
    @ColumnInfo(defaultValue = "")
    val items: String = ""
)

/** A credit-book line with the person's name, for the day report. */
data class LedgerRow(
    val name: String,
    val partyType: String,
    val type: String,
    val amount: Long,
    val createdAt: Long
)
