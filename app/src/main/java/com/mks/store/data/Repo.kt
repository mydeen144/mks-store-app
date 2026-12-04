package com.mks.store.data

import kotlinx.coroutines.flow.first

import androidx.room.withTransaction
import com.mks.store.domain.Pricing
import java.util.concurrent.atomic.AtomicLong

private val keyGen = AtomicLong(1)

/** One line in the bill being made. Rates are a snapshot taken when the line was added. */
data class CartLine(
    val product: Product,
    val qty: Long,
    val mode: String,
    val sellRate: Long,
    val costRate: Long,
    val amount: Long,
    val cost: Long,
    val key: Long = keyGen.getAndIncrement()
)

/** Hidden group for the "இதர" item. */
const val MISC = "__misc"

/** Held bills are stored as plain text, one line per item. */
object HeldCodec {
    private fun clean(s: String) = s.replace('\t', ' ').replace('\n', ' ')
    fun encode(lines: List<CartLine>): String = lines.joinToString("\n") {
        listOf(it.product.id, it.qty, it.mode, it.sellRate, it.costRate, it.amount, it.cost, clean(it.product.nameTa), clean(it.product.nameEn)).joinToString("\t")
    }
    fun decode(data: String, products: Map<Long, Product>): List<CartLine> = data.lines().mapNotNull { l ->
        val f = l.split('\t')
        if (f.size < 9) return@mapNotNull null
        val p = products[f[0].toLongOrNull() ?: return@mapNotNull null] ?: return@mapNotNull null
        CartLine(p.copy(nameTa = f[7], nameEn = f[8]), f[1].toLong(), f[2], f[3].toLong(), f[4].toLong(), f[5].toLong(), f[6].toLong())
    }
}

data class PurchaseLine(
    val product: Product,
    val qty: Long,
    val amount: Long,
    /** selling price per kg / L / piece, if the owner said it */
    val sellPerUnit: Long? = null,
    /** expiry date (day start) of this lot; 0 = none */
    val expiryDay: Long = 0,
    val key: Long = keyGen.getAndIncrement()
)

class Repo(private val db: AppDatabase, private val appCtx: android.content.Context) {
    val dao: MksDao = db.dao()

    private fun now() = System.currentTimeMillis()

    /** Price history: one row whenever the cost or the selling price changes. */
    private suspend fun logPrice(id: Long, t: Long) {
        val p = dao.product(id) ?: return
        val sell = Pricing.sellRate(p.costPaise, p.marginType, p.marginValue)
        val last = dao.pricesOf(id, 1).firstOrNull()
        if (last == null || last.costPaise != p.costPaise || last.sellPaise != sell) {
            dao.insertPrice(PriceHistory(productId = id, costPaise = p.costPaise, sellPaise = sell, createdAt = t))
        }
    }

    // ---------------- Products ----------------

    /**
     * Saves a product. For a new product [stockValue] is the opening stock.
     * For an existing product [stockValue] (if not null) is the real counted stock; the
     * difference goes in as an ADJUST movement. currentStock is never overwritten from the UI copy.
     */
    suspend fun saveProduct(input: Product, stockValue: Long?, reason: String = ""): Long = db.withTransaction {
        val t = now()
        if (input.id == 0L) {
            val codes = dao.allProducts().map { it.code }
            val code = com.mks.store.domain.ItemCode.normalize(input.code)?.takeIf { it !in codes }
                ?: com.mks.store.domain.ItemCode.next(com.mks.store.domain.ItemCode.letterOf(input.category), codes)
            val id = dao.insertProduct(input.copy(currentStock = 0, updatedAt = t, code = code))
            logPrice(id, t)
            if (stockValue != null && stockValue != 0L) {
                dao.insertMove(StockMove(productId = id, qtyChange = stockValue, type = MoveType.ADJUST, valuePaise = 0, refId = null, createdAt = t, note = "opening stock"))
                dao.addStock(id, stockValue, t)
                dao.markFull(id)
            }
            id
        } else {
            val old = dao.product(input.id) ?: error("Product missing")
            dao.updateProduct(input.copy(currentStock = old.currentStock, updatedAt = t))
            logPrice(input.id, t)
            if (stockValue != null && stockValue != old.currentStock) {
                val diff = stockValue - old.currentStock
                dao.insertMove(StockMove(productId = input.id, qtyChange = diff, type = MoveType.ADJUST, valuePaise = 0, refId = null, createdAt = t, note = reason))
                dao.addStock(input.id, diff, t)
                if (diff > 0) dao.markFull(input.id)
            }
            input.id
        }
    }

    /**
     * Adds the default shop items that are not there yet (matched by Tamil name).
     * Safe to run again: nothing is duplicated and nothing the owner changed is touched.
     */
    suspend fun seedDefaults(items: List<Product>): Int = db.withTransaction {
        val have = dao.allNamesTa().map { it.trim() }.toHashSet()
        var added = 0
        val t = now()
        for (p in items) {
            if (p.nameTa.trim() in have) continue
            val id = dao.insertProduct(p.copy(currentStock = 0, updatedAt = t))
            if (p.costPaise > 0) dao.insertPrice(PriceHistory(productId = id, costPaise = p.costPaise, createdAt = t))
            added++
        }
        added
    }

    /** Gives every item without one a short billing code (V01, G12 …). */
    suspend fun ensureCodes() = db.withTransaction {
        for ((id, code) in com.mks.store.domain.ItemCode.assign(dao.allProducts())) dao.setCode(id, code)
    }

    /** Remembers another name for an item, e.g. what the voice heard when the owner picked it. */
    suspend fun addAlias(id: Long, alias: String) = db.withTransaction {
        val a = alias.trim()
        if (a.length < 2) return@withTransaction
        val p = dao.product(id) ?: return@withTransaction
        val existing = (listOf(p.nameTa, p.nameEn) + p.aliases.split(',')).map { it.trim().lowercase() }
        if (a.lowercase() in existing) return@withTransaction
        val merged = (p.aliases.split(',').map { it.trim() }.filter { it.isNotEmpty() } + a).joinToString(",")
        dao.updateProduct(p.copy(aliases = merged, updatedAt = now()))
    }

    // ---------------- Stock count, repacking ----------------

    /** Stock-take: the counted quantity per item; differences are recorded with the reason. */
    suspend fun countStock(counted: Map<Long, Long>, reason: String) = db.withTransaction {
        val t = now()
        for ((id, q) in counted) {
            val p = dao.product(id) ?: continue
            val diff = q - p.currentStock
            if (diff == 0L) continue
            dao.insertMove(StockMove(productId = id, qtyChange = diff, type = MoveType.ADJUST, valuePaise = 0, refId = null, createdAt = t, note = reason))
            dao.addStock(id, diff, t)
        }
    }

    /**
     * Loose stock packed into packets: [used] of [fromId] goes out, [made] of [toId] comes in.
     * The packets' cost = loose cost (+ packing cost per packet), so profit stays right.
     */
    suspend fun repack(fromId: Long, used: Long, toId: Long, made: Long, packCostEach: Long) = db.withTransaction {
        require(used > 0 && made > 0 && fromId != toId && packCostEach >= 0)
        val from = dao.product(fromId) ?: error("missing")
        val to = dao.product(toId) ?: error("missing")
        val t = now()
        val value = Pricing.amountFor(from.costPaise, used, from.unitType)
        val packing = if (to.unitType == UnitType.PIECE) packCostEach * made else 0L
        dao.insertMove(StockMove(productId = fromId, qtyChange = -used, type = MoveType.REPACK, valuePaise = value, refId = toId, createdAt = t, note = "→ " + to.nameTa.ifBlank { to.nameEn }))
        dao.addStock(fromId, -used, t)
        dao.insertMove(StockMove(productId = toId, qtyChange = made, type = MoveType.REPACK, valuePaise = value + packing, refId = fromId, createdAt = t, note = "← " + from.nameTa.ifBlank { from.nameEn }))
        dao.addStock(toId, made, t)
        dao.markFull(toId)
        val rate = Pricing.roundDiv((value + packing) * Pricing.divisor(to.unitType), made)
        if (rate > 0) {
            // keep the packet's selling price as it was; only its cost follows the loose stock
            val oldSell = Pricing.sellRate(to.costPaise, to.marginType, to.marginValue)
            dao.setCost(toId, rate, t)
            if (oldSell > 0 && oldSell >= rate) dao.setMargin(toId, MarginType.FIXED, oldSell - rate, t)
            logPrice(toId, t)
        }
    }

    // ---------------- Misc item, held bills ----------------

    /** A hidden item used for "இதர" lines (things not in the list, bags, deposits). */
    suspend fun miscProduct(): Product = db.withTransaction {
        dao.setting("misc_id")?.toLongOrNull()?.let { id -> dao.product(id)?.let { return@withTransaction it } }
        val id = dao.insertProduct(Product(nameTa = "இதர பொருள்", nameEn = "Misc item", unitType = UnitType.PIECE, costPaise = 0, marginType = MarginType.FIXED, marginValue = 0, category = MISC, updatedAt = now()))
        put("misc_id", id.toString())
        dao.product(id)!!
    }

    suspend fun holdBill(lines: List<CartLine>, partyId: Long?, note: String, delivery: Boolean): Long {
        require(lines.isNotEmpty())
        return dao.insertHeld(HeldBill(partyId = partyId, note = note.trim(), delivery = delivery, data = HeldCodec.encode(lines), createdAt = now()))
    }

    suspend fun deleteHeld(id: Long) = dao.deleteHeld(id)

    // ---------------- Units ----------------

    /** Starting units for a few common items (only where the item has none yet). */
    suspend fun seedUnits() = db.withTransaction {
        val have = dao.observeUnits().first().map { it.productId }.toSet()
        fun add(p: Product, name: String, qty: Long, buy: Boolean = false) = ProductUnit(productId = p.id, name = name, qty = qty, pricePaise = 0, forBuy = buy)
        for (p in dao.allProducts()) {
            if (p.id in have) continue
            val n = (p.nameEn + " " + p.nameTa).lowercase()
            val list = when {
                p.unitType == UnitType.WEIGHT && "coconut" in n && "oil" !in n -> listOf(add(p, "1 தேங்காய்", 350), add(p, "அரை மூடி", 175))
                p.unitType == UnitType.WEIGHT && "drumstick" in n -> listOf(add(p, "1 காய்", 60))
                p.unitType == UnitType.PIECE && ("egg" in n || "முட்டை" in n) && "cabbage" !in n -> listOf(add(p, "Tray", 30, true))
                p.unitType == UnitType.WEIGHT && p.category == com.mks.store.domain.Catalog.GRAIN && "rice" in n -> listOf(add(p, "மூட்டை", 25_000, true))
                else -> emptyList()
            }
            for (u in list) dao.insertUnit(u)
        }
    }

    suspend fun addUnit(u: ProductUnit) {
        require(u.name.isNotBlank() && u.qty > 0 && u.pricePaise >= 0)
        dao.insertUnit(u.copy(name = u.name.trim()))
    }

    suspend fun deleteUnit(id: Long) = dao.deleteUnit(id)

    /**
     * An item kept in pieces but priced by weight (coconut): switch it to kg.
     * Stock, alert levels and price are converted with the average weight of one piece.
     */
    suspend fun convertToWeight(id: Long, gramsEach: Long) = db.withTransaction {
        require(gramsEach > 0)
        val p = dao.product(id) ?: return@withTransaction
        require(p.unitType == UnitType.PIECE)
        val t = now()
        val perKg = { paise: Long -> Pricing.roundDiv(paise * 1000, gramsEach) }
        val margin = if (p.marginType == MarginType.FIXED) perKg(p.marginValue) else p.marginValue
        dao.convertUnit(id, UnitType.WEIGHT, p.currentStock * gramsEach, p.minStock * gramsEach, p.fullStock * gramsEach, perKg(p.costPaise), margin, t)
        dao.deleteUnitsOf(id)
        dao.insertUnit(ProductUnit(productId = id, name = "1 " + p.nameTa.ifBlank { p.nameEn }, qty = gramsEach, pricePaise = 0, forBuy = false))
        dao.insertMove(StockMove(productId = id, qtyChange = 0, type = MoveType.ADJUST, valuePaise = 0, refId = null, createdAt = t, note = "எண்ணிக்கை → கிலோ (1 = ${gramsEach}g)"))
        logPrice(id, t)
    }

    // ---------------- Fair prices ----------------

    /** Rules per group: the owner's, else the starting values. */
    suspend fun priceRules(): Map<String, com.mks.store.domain.PriceEngine.Rule> {
        val saved = dao.priceRules().associate { it.category to com.mks.store.domain.PriceEngine.Rule(it.category, it.lossBp, it.minBp, it.recBp, it.maxBp) }
        return com.mks.store.domain.PriceEngine.defaults.associateBy { it.category } + saved
    }

    suspend fun savePriceRule(r: com.mks.store.domain.PriceEngine.Rule) {
        require(r.lossBp in 0..com.mks.store.domain.PriceEngine.MAX_LOSS_BP && r.minBp in 0..9000 && r.minBp <= r.recBp && r.recBp <= r.maxBp && r.maxBp <= 9000)
        dao.upsertPriceRule(PriceRule(r.category, r.lossBp, r.minBp, r.recBp, r.maxBp))
    }

    suspend fun resetPriceRules() = dao.clearPriceRules()

    /** Loss seen in the last 30 days per item (spoiled + missing at count), where there is enough data. */
    suspend fun learnedLoss(products: List<Product>): Map<Long, Int> {
        val since = now() - 30L * 24 * 3600 * 1000
        val sums = dao.moveSums(since).groupBy { it.productId }
        val out = HashMap<Long, Int>()
        for (p in products) {
            val m = sums[p.id] ?: continue
            fun q(type: String) = m.filter { it.type == type }.sumOf { it.qty }
            val sold = -(q(MoveType.SALE) + q(MoveType.CANCEL) + q(MoveType.RETURN))
            val wasted = -q(MoveType.WASTE)
            val shrink = -q(MoveType.ADJUST)
            val minOut = if (p.unitType == UnitType.PIECE) 20L else 5_000L
            com.mks.store.domain.PriceEngine.learnedLossBp(sold, wasted, shrink, minOut)?.let { out[p.id] = it }
        }
        return out
    }

    /** The loss % to use: the item's own, else the shop's data, else the group's starting value. */
    fun lossFor(p: Product, rule: com.mks.store.domain.PriceEngine.Rule, learned: Int?): Int =
        if (p.lossBp >= 0) p.lossBp else learned ?: rule.lossBp

    /** Owner picked a price: store it (cost unchanged). */
    suspend fun setSellPrice(id: Long, sell: Long) = db.withTransaction {
        val p = dao.product(id) ?: return@withTransaction
        require(sell >= 0)
        require(p.mrpPaise <= 0 || sell <= p.mrpPaise) { "Above MRP" }
        dao.setMargin(id, MarginType.FIXED, sell - p.costPaise, now())
        logPrice(id, now())
    }

    /** Test mode only: a price and some stock for every item without one, and a few customers. */
    suspend fun fillTestData() = db.withTransaction {
        val t = now()
        for (p in dao.allProducts()) {
            if (com.mks.store.ui.screens.sellRateOf(p) <= 0L) {
                val sell = when (p.category) {
                    com.mks.store.domain.Catalog.VEG -> 4000L; com.mks.store.domain.Catalog.FRUIT -> 8000L
                    com.mks.store.domain.Catalog.MILK -> 3000L; com.mks.store.domain.Catalog.GRAIN -> 6000L
                    com.mks.store.domain.Catalog.FLOUR -> 5000L; com.mks.store.domain.Catalog.OIL -> 16000L
                    com.mks.store.domain.Catalog.SPICE -> 30000L; com.mks.store.domain.Catalog.SUGAR -> 4500L
                    com.mks.store.domain.Catalog.TEA -> 40000L; com.mks.store.domain.Catalog.SNACK -> 2000L
                    else -> 5000L
                }
                val cost = sell * 85 / 100
                dao.setCost(p.id, cost, t)
                dao.setMargin(p.id, MarginType.FIXED, sell - cost, t)
            }
            if (p.currentStock <= 0L) {
                dao.addStock(p.id, if (p.unitType == UnitType.PIECE) 20L else 10_000L, t)
                dao.markFull(p.id)
            }
        }
        if (dao.observeParties(PartyType.CUSTOMER).first().isEmpty()) {
            for (n in listOf("ராஜா (Test)", "செல்வி (Test)", "முருகன் (Test)")) dao.insertParty(Party(name = n, type = PartyType.CUSTOMER))
        }
        put("shop_name", "MKS Store (TEST)")
        put("setup_done", "1")
    }

    suspend fun deactivateProduct(id: Long) = db.withTransaction {
        val p = dao.product(id) ?: return@withTransaction
        dao.updateProduct(p.copy(isActive = false, updatedAt = now()))
    }

    /**
     * Today's price screen: productId -> new cost per kg / L / piece.
     * [sells]: productId -> selling price per unit; stored as a fixed ₹ margin over cost.
     */
    suspend fun updateCosts(changes: Map<Long, Long>, sells: Map<Long, Long> = emptyMap()) = db.withTransaction {
        val t = now()
        for ((id, cost) in changes) {
            if (cost < 0) continue
            dao.setCost(id, cost, t)
        }
        for ((id, sell) in sells) {
            val cost = changes[id] ?: dao.product(id)?.costPaise ?: continue
            if (sell >= cost) dao.setMargin(id, MarginType.FIXED, sell - cost, t)
        }
        for (id in changes.keys + sells.keys) logPrice(id, t)
    }

    // ---------------- Billing ----------------

    data class BillResult(val billId: Long, val total: Long, val received: Long, val change: Long, val credit: Long, val kept: Long = 0, val fromVaravu: Long = 0)

    /**
     * Saves bill + items + stock movements + credit entry in ONE transaction.
     * If anything fails nothing is saved.
     */
    suspend fun saveBill(
        lines: List<CartLine>, partyId: Long?, roundStep: Long, receivedPaise: Long, upi: Boolean = false, discountPaise: Long = 0,
        /** change not given: keep it as the customer's வரவு */
        keepChange: Boolean = false,
        /** pay this much of the bill from the customer's வரவு */
        useVaravu: Long = 0,
        /** Cash + UPI on one bill: the UPI part */
        upiAmount: Long? = null
    ): BillResult {
        require(lines.isNotEmpty()) { "Empty bill" }
        require(receivedPaise >= 0) { "Bad amount" }
        val subtotal = lines.sumOf { it.amount }
        require(discountPaise in 0..subtotal) { "Bad discount" }
        val total = Pricing.roundBill(subtotal - discountPaise, roundStep)
        val roundOff = total - (subtotal - discountPaise)
        val use = useVaravu.coerceIn(0L, total)
        val payable = total - use
        val credit = if (receivedPaise < payable) payable - receivedPaise else 0L
        val change = if (receivedPaise > payable) receivedPaise - payable else 0L
        val kept = if (keepChange) change else 0L
        require(credit == 0L || partyId != null) { "Customer needed for credit" }
        require(kept == 0L || partyId != null) { "Customer needed to keep change" }
        val status = when {
            credit == 0L -> BillStatus.PAID
            receivedPaise == 0L && use == 0L -> BillStatus.CREDIT
            else -> BillStatus.PARTIAL
        }
        val id = db.withTransaction {
            val t = now()
            if (use > 0) require(partyId != null && -dao.balance(partyId) >= use) { "Not enough வரவு" }
            val before = partyId?.let { dao.balance(it) } ?: 0L
            val billId = dao.insertBill(
                Bill(
                    partyId = partyId, subtotalPaise = subtotal, roundOffPaise = roundOff, totalPaise = total,
                    receivedPaise = receivedPaise, changePaise = change, creditPaise = credit, status = status, createdAt = t,
                    // UPI with change paid back in cash: all of it came by UPI, the change left the drawer
                    upiPaise = when {
                        upiAmount != null -> minOf(upiAmount, payable)
                        upi -> if (kept > 0) minOf(receivedPaise, payable) else receivedPaise
                        else -> 0L
                    },
                    discountPaise = discountPaise, keptPaise = kept, fromVaravuPaise = use
                )
            )
            dao.insertBillItems(lines.map {
                BillItem(
                    billId = billId, productId = it.product.id, productName = it.product.nameTa.ifBlank { it.product.nameEn },
                    unitType = it.product.unitType, qty = it.qty, entryMode = it.mode, sellRatePaise = it.sellRate,
                    costRatePaise = it.costRate, amountPaise = it.amount, costPaise = it.cost
                )
            })
            for (l in lines) {
                dao.insertMove(StockMove(productId = l.product.id, qtyChange = -l.qty, type = MoveType.SALE, valuePaise = l.cost, refId = billId, createdAt = t))
                dao.addStock(l.product.id, -l.qty, t)
            }
            if (partyId != null) {
                if (credit > 0) dao.insertLedger(LedgerEntry(partyId = partyId, type = LedgerType.CREDIT, amountPaise = credit, billId = billId, note = "Bill #$billId", createdAt = t))
                if (use > 0) dao.insertLedger(LedgerEntry(partyId = partyId, type = LedgerType.USE, amountPaise = use, billId = billId, note = "Bill #$billId", createdAt = t))
                if (kept > 0) keepFor(partyId, kept, before, upi, t, billId = billId)
            }
            billId
        }
        return BillResult(id, total, receivedPaise, change, credit, kept, use)
    }

    /**
     * Extra money kept for a person. If they already owe the shop (or the shop owes a supplier),
     * it first clears that due; the rest is their வரவு.
     */
    private suspend fun keepFor(partyId: Long, amount: Long, balanceBefore: Long, upi: Boolean, t: Long, billId: Long? = null, purchaseId: Long? = null) {
        val toDue = if (balanceBefore > 0 && !upi) minOf(amount, balanceBefore) else 0L
        val ref = billId?.let { "Bill #$it" } ?: purchaseId?.let { "Purchase #$it" } ?: ""
        if (toDue > 0) dao.insertLedger(LedgerEntry(partyId = partyId, type = LedgerType.PAYMENT, amountPaise = -toDue, billId = billId, purchaseId = purchaseId, note = "$ref சில்லறை → பாக்கியில் கழிப்பு", createdAt = t))
        val rest = amount - toDue
        if (rest > 0) dao.insertLedger(LedgerEntry(
            partyId = partyId, type = if (upi) LedgerType.ADVANCE_UPI else LedgerType.ADVANCE, amountPaise = -rest,
            billId = billId, purchaseId = purchaseId, note = "$ref சில்லறை வரவு", createdAt = t
        ))
    }

    /** Cancel = reverse entries, never delete. Safe to call twice. */
    suspend fun cancelBill(billId: Long) = db.withTransaction {
        val b = dao.bill(billId) ?: return@withTransaction
        if (b.status == BillStatus.CANCELLED) return@withTransaction
        val t = now()
        dao.setBillStatus(billId, BillStatus.CANCELLED)
        for (i in dao.billItems(billId)) {
            dao.insertMove(StockMove(productId = i.productId, qtyChange = i.qty, type = MoveType.CANCEL, valuePaise = i.costPaise, refId = billId, createdAt = t))
            dao.addStock(i.productId, i.qty, t)
        }
        if (b.creditPaise > 0 && b.partyId != null) {
            dao.insertLedger(LedgerEntry(partyId = b.partyId, type = LedgerType.CANCEL, amountPaise = -b.creditPaise, billId = billId, note = "Bill #$billId cancelled", createdAt = t))
        }
        // வரவு used or kept on this bill goes back as it was
        for (e in dao.ledgerOfBill(billId)) {
            if (e.type in listOf(LedgerType.USE, LedgerType.ADVANCE, LedgerType.ADVANCE_UPI, LedgerType.PAYMENT) && e.createdAt == b.createdAt) {
                dao.insertLedger(e.copy(id = 0, amountPaise = -e.amountPaise, note = "Bill #$billId cancelled", createdAt = t))
            }
        }
    }

    /** Money the person leaves with the shop (advance / change not given). */
    suspend fun addAdvance(partyId: Long, amount: Long, note: String, upi: Boolean = false) {
        require(amount > 0)
        dao.insertLedger(LedgerEntry(partyId = partyId, type = if (upi) LedgerType.ADVANCE_UPI else LedgerType.ADVANCE, amountPaise = -amount, note = note, createdAt = now()))
    }

    /** வரவு given back in cash (or, for a supplier, the change they gave us). */
    suspend fun refundVaravu(partyId: Long, amount: Long, note: String) = db.withTransaction {
        require(amount > 0)
        require(amount <= -dao.balance(partyId)) { "More than the வரவு" }
        dao.insertLedger(LedgerEntry(partyId = partyId, type = LedgerType.REFUND, amountPaise = amount, note = note, createdAt = now()))
    }

    /** A customer whose name is not known: "வரவு #12". */
    suspend fun newTokenParty(): Party = db.withTransaction {
        val n = (dao.setting("varavu_token")?.toIntOrNull() ?: 0) + 1
        put("varavu_token", n.toString())
        val id = dao.insertParty(Party(name = "வரவு #$n", type = PartyType.CUSTOMER))
        dao.party(id)!!
    }

    // ---------------- Purchases & home use ----------------

    /**
     * A purchase. [discountPaise] = supplier's discount on the bill; [extraPaise] = transport / loading paid in cash.
     * Both are shared over the lines by value, so each item's cost is its real landed cost
     * (and they are not counted again as expenses).
     */
    suspend fun savePurchase(
        partyId: Long?, lines: List<PurchaseLine>, paidPaise: Long, updateCost: Boolean, keepChange: Boolean = false,
        discountPaise: Long = 0, extraPaise: Long = 0, paidUpi: Boolean = false
    ): Long {
        require(lines.isNotEmpty()) { "Empty purchase" }
        require(paidPaise >= 0 && discountPaise >= 0 && extraPaise >= 0)
        val linesTotal = lines.sumOf { it.amount }
        require(discountPaise <= linesTotal) { "Discount more than the bill" }
        val total = linesTotal - discountPaise
        val credit = if (paidPaise < total) total - paidPaise else 0L
        require(credit == 0L || partyId != null) { "Supplier needed for credit" }
        val landed = com.mks.store.domain.Landed.share(lines.map { it.amount }, extraPaise - discountPaise)
        return db.withTransaction {
            val t = now()
            val pid = dao.insertPurchase(Purchase(partyId = partyId, totalPaise = total, paidPaise = minOf(paidPaise, total), creditPaise = credit, createdAt = t, discountPaise = discountPaise, extraPaise = extraPaise, paidUpi = paidUpi))
            val items = lines.mapIndexed { idx, it ->
                val rate = if (it.qty > 0) Pricing.roundDiv(landed[idx] * Pricing.divisor(it.product.unitType), it.qty) else 0L
                PurchaseItem(purchaseId = pid, productId = it.product.id, qty = it.qty, costRatePaise = rate, amountPaise = it.amount)
            }
            dao.insertPurchaseItems(items)
            for ((idx, i) in items.withIndex()) {
                // expiry: the earliest date among what is on the shelf
                val before = dao.product(i.productId)
                if (before != null) {
                    val newDay = lines[idx].expiryDay
                    val keepOld = before.currentStock > 0 && before.expiryDay > 0
                    val day = when {
                        newDay > 0 && keepOld -> minOf(before.expiryDay, newDay)
                        newDay > 0 -> newDay
                        keepOld -> before.expiryDay
                        else -> 0L
                    }
                    if (day != before.expiryDay) dao.setExpiry(i.productId, day)
                }
                dao.insertMove(StockMove(productId = i.productId, qtyChange = i.qty, type = MoveType.PURCHASE, valuePaise = landed[idx], refId = pid, createdAt = t))
                dao.addStock(i.productId, i.qty, t)
                dao.markFull(i.productId)
                if (updateCost && i.costRatePaise > 0) {
                    dao.setCost(i.productId, i.costRatePaise, t)
                    val sell = lines[idx].sellPerUnit
                    if (sell != null && sell >= i.costRatePaise) dao.setMargin(i.productId, MarginType.FIXED, sell - i.costRatePaise, t)
                    logPrice(i.productId, t)
                }
            }
            if (credit > 0 && partyId != null) {
                dao.insertLedger(LedgerEntry(partyId = partyId, type = LedgerType.CREDIT, amountPaise = credit, purchaseId = pid, note = "Purchase #$pid", createdAt = t))
            }
            // We paid more and the supplier had no change: they hold it for us
            if (keepChange && partyId != null && paidPaise > total) {
                keepFor(partyId, paidPaise - total, dao.balance(partyId), false, t, purchaseId = pid)
            }
            pid
        }
    }

    /**
     * Goods sent back to the supplier from purchase [purchaseId]: stock goes down; either they give cash back
     * ([cash] = true, money into the drawer) or we owe them less.
     */
    suspend fun returnToSupplier(purchaseId: Long, qtyByProduct: Map<Long, Long>, cash: Boolean): Long = db.withTransaction {
        val orig = dao.purchase(purchaseId) ?: error("Purchase missing")
        require(orig.returnOf == null) { "Not a purchase" }
        require(cash || orig.partyId != null) { "Supplier needed" }
        val origItems = dao.purchaseItems(purchaseId)
        val done = dao.returnedFrom(purchaseId).associate { it.productId to -it.qty }
        val t = now()
        val lines = ArrayList<PurchaseItem>()
        var value = 0L
        for ((pid, q) in qtyByProduct) {
            if (q <= 0) continue
            val i = origItems.firstOrNull { it.productId == pid } ?: continue
            require(q <= i.qty - (done[pid] ?: 0L)) { "More than bought" }
            val v = Pricing.roundDiv(i.amountPaise * q, i.qty)
            value += v
            lines += PurchaseItem(purchaseId = 0, productId = pid, qty = -q, costRatePaise = i.costRatePaise, amountPaise = -v)
        }
        require(lines.isNotEmpty()) { "Nothing to return" }
        val rid = dao.insertPurchase(Purchase(
            partyId = orig.partyId, totalPaise = -value, paidPaise = if (cash) -value else 0L, creditPaise = if (cash) 0L else -value,
            createdAt = t, returnOf = purchaseId
        ))
        dao.insertPurchaseItems(lines.map { it.copy(purchaseId = rid) })
        for (l in lines) {
            dao.insertMove(StockMove(productId = l.productId, qtyChange = l.qty, type = MoveType.PURCHASE, valuePaise = l.amountPaise, refId = rid, createdAt = t, note = "returned to supplier"))
            dao.addStock(l.productId, l.qty, t)
        }
        if (!cash && orig.partyId != null) {
            dao.insertLedger(LedgerEntry(partyId = orig.partyId, type = LedgerType.PRETURN, amountPaise = -value, purchaseId = rid, note = "Return of #$purchaseId", createdAt = t))
        }
        rid
    }

    /** Taken home: stock goes down, value at cost is deducted from profit in reports. */
    suspend fun homeUse(productId: Long, qty: Long, type: String = MoveType.HOME_USE) = db.withTransaction {
        require(qty > 0)
        require(type == MoveType.HOME_USE || type == MoveType.WASTE)
        val p = dao.product(productId) ?: return@withTransaction
        val t = now()
        val value = Pricing.amountFor(p.costPaise, qty, p.unitType)
        dao.insertMove(StockMove(productId = productId, qtyChange = -qty, type = type, valuePaise = value, refId = null, createdAt = t))
        dao.addStock(productId, -qty, t)
    }

    // ---------------- Parties ----------------

    suspend fun addParty(name: String, phone: String, type: String): Long =
        dao.insertParty(Party(name = name.trim(), phone = phone.trim(), type = type))

    suspend fun updateParty(p: Party) = dao.updateParty(p.copy(name = p.name.trim(), phone = p.phone.trim()))

    /** Money received from a customer, or paid to a supplier. */
    suspend fun addPayment(partyId: Long, amount: Long, note: String, upi: Boolean = false) {
        require(amount > 0)
        dao.insertLedger(LedgerEntry(partyId = partyId, type = LedgerType.PAYMENT, amountPaise = -amount, note = note, createdAt = now(), upi = upi))
    }

    /** Owner's own money in (+) or out (−) of the drawer: not a sale, not an expense. */
    suspend fun addCashMove(amount: Long, note: String) {
        require(amount != 0L)
        dao.insertCashMove(CashMove(amountPaise = amount, note = note.trim(), createdAt = now()))
    }

    suspend fun deleteCashMove(id: Long) = dao.deleteCashMove(id)

    /** Old balance or manual credit. */
    suspend fun addCredit(partyId: Long, amount: Long, note: String) {
        require(amount > 0)
        dao.insertLedger(LedgerEntry(partyId = partyId, type = LedgerType.OPENING, amountPaise = amount, note = note, createdAt = now()))
    }

    // ---------------- Edit / delete ----------------

    suspend fun restoreProduct(id: Long) = db.withTransaction {
        val p = dao.product(id) ?: return@withTransaction
        dao.updateProduct(p.copy(isActive = true, updatedAt = now()))
    }

    /** Payments and manually added dues can be deleted. Bill / purchase entries change with their bill. */
    suspend fun deleteLedgerEntry(id: Long): LedgerEntry? = db.withTransaction {
        val e = dao.ledgerEntry(id) ?: return@withTransaction null
        if (e.billId != null || e.purchaseId != null) return@withTransaction null
        dao.deleteLedger(id)
        e
    }

    suspend fun restoreLedgerEntry(e: LedgerEntry) = dao.insertLedger(e)

    /** Changes the amount / note of a payment or a manual due. */
    suspend fun editLedgerEntry(id: Long, amount: Long, note: String) = db.withTransaction {
        require(amount > 0)
        val e = dao.ledgerEntry(id) ?: return@withTransaction
        if (e.billId != null || e.purchaseId != null) return@withTransaction
        dao.deleteLedger(id)
        dao.insertLedger(e.copy(amountPaise = if (e.amountPaise < 0) -amount else amount, note = note))
    }

    /** A person can be removed only when nothing is pending. Their history goes with them. */
    suspend fun deleteParty(id: Long): Boolean = db.withTransaction {
        if (dao.balance(id) != 0L) return@withTransaction false
        dao.deleteLedgerOf(id)
        dao.deleteParty(id)
        true
    }

    /** Undo a purchase completely: stock comes back down and any supplier due is removed. */
    suspend fun deletePurchase(id: Long) = db.withTransaction {
        val p = dao.purchase(id) ?: return@withTransaction
        val t = now()
        for (i in dao.purchaseItems(id)) dao.addStock(i.productId, -i.qty, t)
        dao.deletePurchaseMoves(id)
        dao.deleteLedgerOfPurchase(id)
        dao.deletePurchaseItems(id)
        dao.deletePurchase(p.id)
    }

    /** Removes a "taken home" entry; the stock goes back. Returns it for undo. */
    suspend fun deleteHomeUse(moveId: Long): StockMove? = db.withTransaction {
        val m = dao.move(moveId) ?: return@withTransaction null
        if (m.type != MoveType.HOME_USE && m.type != MoveType.WASTE) return@withTransaction null
        dao.deleteMove(moveId)
        dao.addStock(m.productId, -m.qtyChange, now())
        m
    }

    suspend fun restoreHomeUse(m: StockMove) = db.withTransaction {
        dao.insertMoveRow(m)
        dao.addStock(m.productId, m.qtyChange, now())
    }

    /**
     * Edit a bill: it is cancelled (stock and credit go back) and its lines come back
     * so the bill can be made again with changes.
     */
    suspend fun reopenBill(billId: Long): Pair<List<CartLine>, Long?> {
        val b = dao.bill(billId) ?: return emptyList<CartLine>() to null
        val items = dao.billItems(billId)
        cancelBill(billId)
        val lines = items.mapNotNull { i ->
            val p = dao.product(i.productId) ?: return@mapNotNull null
            CartLine(p, i.qty, i.entryMode, i.sellRatePaise, i.costRatePaise, i.amountPaise, i.costPaise)
        }
        return lines to b.partyId
    }

    // ---------------- Expenses ----------------

    suspend fun addExpense(category: String, amount: Long, note: String, upi: Boolean = false) {
        require(amount > 0)
        dao.insertExpense(Expense(category = category, amountPaise = amount, note = note.trim(), createdAt = now(), upi = upi))
    }

    suspend fun deleteExpense(id: Long): Expense? = db.withTransaction {
        val x = dao.expense(id) ?: return@withTransaction null
        dao.deleteExpense(id)
        x
    }

    suspend fun restoreExpense(x: Expense) = dao.insertExpense(x)

    // ---------------- Customer returns ----------------

    /** How much of each bill line can still come back (sold minus already returned), by line id. */
    suspend fun returnable(billId: Long): Map<Long, Long> {
        val items = dao.billItems(billId)
        val back = dao.returnedItems(billId)
        val left = HashMap<Long, Long>()
        val backByProduct = back.groupBy { it.productId }.mapValues { (_, l) -> -l.sumOf { it.qty } }.toMutableMap()
        for (i in items) {
            val used = minOf(backByProduct[i.productId] ?: 0L, i.qty)
            backByProduct[i.productId] = (backByProduct[i.productId] ?: 0L) - used
            left[i.id] = i.qty - used
        }
        return left
    }

    /**
     * Goods came back: a RETURN bill with negative amounts, stock goes back up.
     * [toCredit] = take it off the customer's due instead of giving cash back.
     * Returns the money value of the return.
     */
    suspend fun returnItems(billId: Long, qtyByLine: Map<Long, Long>, toCredit: Boolean): Long = db.withTransaction {
        val orig = dao.bill(billId) ?: return@withTransaction 0L
        if (orig.status == BillStatus.CANCELLED || orig.status == BillStatus.RETURN) return@withTransaction 0L
        val left = returnable(billId)
        val items = dao.billItems(billId).associateBy { it.id }
        val lines = qtyByLine.mapNotNull { (lineId, q) ->
            val i = items[lineId] ?: return@mapNotNull null
            val qq = minOf(q, left[lineId] ?: 0L)
            if (qq <= 0 || i.qty <= 0) null else Triple(i, qq, Pricing.roundDiv(i.amountPaise * qq, i.qty) to Pricing.roundDiv(i.costPaise * qq, i.qty))
        }
        if (lines.isEmpty()) return@withTransaction 0L
        val refund = lines.sumOf { it.third.first }
        val credit = if (toCredit && orig.partyId != null) refund else 0L
        val t = now()
        val rid = dao.insertBill(
            Bill(
                partyId = orig.partyId, subtotalPaise = -refund, roundOffPaise = 0, totalPaise = -refund,
                receivedPaise = -(refund - credit), changePaise = 0, creditPaise = -credit, status = BillStatus.RETURN,
                createdAt = t, returnOf = billId
            )
        )
        dao.insertBillItems(lines.map { (i, q, money) ->
            BillItem(
                billId = rid, productId = i.productId, productName = i.productName, unitType = i.unitType, qty = -q,
                entryMode = i.entryMode, sellRatePaise = i.sellRatePaise, costRatePaise = i.costRatePaise,
                amountPaise = -money.first, costPaise = -money.second
            )
        })
        for ((i, q, money) in lines) {
            dao.insertMove(StockMove(productId = i.productId, qtyChange = q, type = MoveType.RETURN, valuePaise = money.second, refId = rid, createdAt = t))
            dao.addStock(i.productId, q, t)
        }
        if (credit > 0 && orig.partyId != null) {
            dao.insertLedger(LedgerEntry(partyId = orig.partyId, type = LedgerType.CANCEL, amountPaise = -credit, billId = rid, note = "Return · Bill #$billId", createdAt = t))
        }
        refund
    }

    // ---------------- Day close ----------------

    /**
     * Day In. First time in the day: [opening] = cash counted in the drawer.
     * After a Day Out the same day it opens again (the drawer was counted at Day Out).
     */
    suspend fun dayIn(day: Long, opening: Long) = db.withTransaction {
        val old = dao.dayClose(day)
        val t = now()
        when {
            old == null -> dao.putDayClose(DayClose(day = day, openingPaise = opening, expectedPaise = 0, countedPaise = -1, createdAt = t, sessions = "$t-"))
            old.closedAt != null -> {
                val past = old.sessions.ifBlank { "${old.createdAt}-${old.closedAt}" }
                dao.putDayClose(old.copy(closedAt = null, leave = false, sessions = "$past;$t-"))
            }
            old.leave && old.sessions.isBlank() -> dao.putDayClose(old.copy(openingPaise = opening, leave = false, createdAt = t, sessions = "$t-"))
            else -> dao.putDayClose(old.copy(openingPaise = opening, leave = false, sessions = old.sessions.ifBlank { "${old.createdAt}-" }))
        }
    }

    /** Shop closed that day. [on] = false undoes it. */
    suspend fun setLeave(day: Long, on: Boolean) = db.withTransaction {
        val old = dao.dayClose(day)
        if (on) dao.putDayClose(
            (old ?: DayClose(day = day, openingPaise = 0, expectedPaise = 0, countedPaise = -1, createdAt = now())).copy(leave = true)
        ) else if (old != null) {
            if (old.countedPaise < 0 && old.closedAt == null && old.openingPaise == 0L) dao.deleteDayClose(day)
            else dao.putDayClose(old.copy(leave = false))
        }
    }

    /** Day Out: what should be there, what was counted. Closes the open part of the day. */
    suspend fun dayOut(day: Long, opening: Long, expected: Long, counted: Long) = db.withTransaction {
        val old = dao.dayClose(day)
        val t = now()
        val base = old?.sessions?.ifBlank { "${old.createdAt}-" } ?: "$t-"
        val sessions = if (base.endsWith("-")) base + t else base
        dao.putDayClose(
            DayClose(
                day = day, openingPaise = opening, expectedPaise = expected, countedPaise = counted,
                createdAt = old?.createdAt ?: t, closedAt = t, leave = false, sessions = sessions
            )
        )
    }

    // ---------------- Settings ----------------

    suspend fun put(k: String, v: String) {
        if (k in com.mks.store.SharedSettings.KEYS) com.mks.store.SharedSettings.put(appCtx, k, v)
        dao.putSetting(Setting(k, v))
    }
}
