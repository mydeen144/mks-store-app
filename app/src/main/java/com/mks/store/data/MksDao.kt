package com.mks.store.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MksDao {

    // ---------- Products ----------
    @Query("SELECT * FROM products WHERE isActive = 1 ORDER BY nameTa COLLATE NOCASE")
    fun observeProducts(): Flow<List<Product>>

    @Query("SELECT * FROM products WHERE isActive = 1")
    suspend fun products(): List<Product>

    @Query("SELECT * FROM products WHERE id = :id")
    suspend fun product(id: Long): Product?

    /** Low = at or below its own alert level, or at or below [pct]% of the stock after the last purchase. */
    @Query(
        "SELECT * FROM products WHERE isActive = 1 AND ((minStock > 0 AND currentStock <= minStock) OR " +
            "(fullStock > 0 AND currentStock * 100 <= fullStock * :pct)) ORDER BY nameTa COLLATE NOCASE"
    )
    fun observeLowStock(pct: Int): Flow<List<Product>>

    @Query("UPDATE products SET fullStock = currentStock WHERE id = :id")
    suspend fun markFull(id: Long)

    @Insert
    suspend fun insertProduct(p: Product): Long

    @Query("SELECT nameTa FROM products")
    suspend fun allNamesTa(): List<String>

    @Update
    suspend fun updateProduct(p: Product)

    @Query("SELECT COUNT(*) FROM products WHERE isActive = 1 AND costPaise = 0")
    fun observeMissingPriceCount(): Flow<Int>

    @Query("UPDATE products SET currentStock = currentStock + :delta, updatedAt = :now WHERE id = :id")
    suspend fun addStock(id: Long, delta: Long, now: Long)

    @Query("UPDATE products SET costPaise = :cost, updatedAt = :now WHERE id = :id")
    suspend fun setCost(id: Long, cost: Long, now: Long)

    @Query("UPDATE products SET marginType = :type, marginValue = :value, updatedAt = :now WHERE id = :id")
    suspend fun setMargin(id: Long, type: String, value: Long, now: Long)

    @Insert
    suspend fun insertPrice(h: PriceHistory)

    // ---------- Parties & ledger ----------
    @Insert
    suspend fun insertParty(p: Party): Long

    @Update
    suspend fun updateParty(p: Party)

    @Query("SELECT * FROM parties WHERE id = :id")
    suspend fun party(id: Long): Party?

    @Query("SELECT * FROM parties WHERE id = :id")
    fun observeParty(id: Long): Flow<Party?>

    @Query("SELECT * FROM parties WHERE type = :type ORDER BY name COLLATE NOCASE")
    fun observeParties(type: String): Flow<List<Party>>

    @Query(
        "SELECT p.*, COALESCE((SELECT SUM(l.amountPaise) FROM ledger l WHERE l.partyId = p.id), 0) AS balance " +
            "FROM parties p WHERE p.type = :type ORDER BY balance DESC, p.name COLLATE NOCASE"
    )
    fun observePartyBalances(type: String): Flow<List<PartyBalance>>

    @Query("SELECT COALESCE(SUM(amountPaise), 0) FROM ledger WHERE partyId = :id")
    fun observeBalance(id: Long): Flow<Long>

    @Query("SELECT COALESCE(SUM(amountPaise), 0) FROM ledger WHERE partyId = :id")
    suspend fun balance(id: Long): Long

    @Query("SELECT * FROM ledger WHERE partyId = :id ORDER BY createdAt DESC, id DESC")
    fun observeLedger(id: Long): Flow<List<LedgerEntry>>

    @Insert
    suspend fun insertLedger(e: LedgerEntry): Long

    @Query(
        "SELECT COALESCE(SUM(x.b), 0) FROM (SELECT SUM(l.amountPaise) AS b FROM ledger l " +
            "JOIN parties p ON p.id = l.partyId WHERE p.type = :type GROUP BY l.partyId) x WHERE x.b > 0"
    )
    fun observeOutstanding(type: String): Flow<Long>

    @Query(
        "SELECT COUNT(*) FROM (SELECT SUM(l.amountPaise) AS b FROM ledger l " +
            "JOIN parties p ON p.id = l.partyId WHERE p.type = :type GROUP BY l.partyId) x WHERE x.b > 0"
    )
    fun observeOutstandingCount(type: String): Flow<Int>

    // ---------- Bills ----------
    @Insert
    suspend fun insertBill(b: Bill): Long

    @Insert
    suspend fun insertBillItems(items: List<BillItem>)

    @Query("SELECT * FROM bills WHERE id = :id")
    suspend fun bill(id: Long): Bill?

    @Query("SELECT * FROM bill_items WHERE billId = :id ORDER BY id")
    suspend fun billItems(id: Long): List<BillItem>

    @Query("UPDATE bills SET status = :status WHERE id = :id")
    suspend fun setBillStatus(id: Long, status: String)

    @Query("SELECT * FROM bills WHERE createdAt >= :s AND createdAt < :e ORDER BY createdAt DESC, id DESC")
    fun observeBills(s: Long, e: Long): Flow<List<Bill>>

    @Query("SELECT createdAt, totalPaise FROM bills WHERE status != 'CANCELLED' AND createdAt >= :s AND createdAt < :e")
    fun observeBillTotals(s: Long, e: Long): Flow<List<BillTotal>>

    // ---------- Stock & purchases ----------
    @Insert
    suspend fun insertMove(m: StockMove)

    @Insert
    suspend fun insertPurchase(p: Purchase): Long

    @Insert
    suspend fun insertPurchaseItems(items: List<PurchaseItem>)

    // ---------- Reports ----------
    @Query("SELECT COALESCE(SUM(totalPaise), 0) FROM bills WHERE status != 'CANCELLED' AND createdAt >= :s AND createdAt < :e")
    fun observeSales(s: Long, e: Long): Flow<Long>

    @Query("SELECT COUNT(*) FROM bills WHERE status NOT IN ('CANCELLED', 'RETURN') AND createdAt >= :s AND createdAt < :e")
    fun observeBillCount(s: Long, e: Long): Flow<Int>

    @Query("SELECT COALESCE(SUM(roundOffPaise), 0) FROM bills WHERE status != 'CANCELLED' AND createdAt >= :s AND createdAt < :e")
    fun observeRoundOff(s: Long, e: Long): Flow<Long>

    @Query(
        "SELECT COALESCE(SUM(i.costPaise), 0) FROM bill_items i JOIN bills b ON b.id = i.billId " +
            "WHERE b.status != 'CANCELLED' AND b.createdAt >= :s AND b.createdAt < :e"
    )
    fun observeItemCost(s: Long, e: Long): Flow<Long>

    @Query(
        "SELECT COALESCE(SUM(i.amountPaise - i.costPaise), 0) FROM bill_items i JOIN bills b ON b.id = i.billId " +
            "WHERE b.status != 'CANCELLED' AND b.createdAt >= :s AND b.createdAt < :e"
    )
    fun observeItemMargin(s: Long, e: Long): Flow<Long>

    @Query("SELECT COALESCE(SUM(valuePaise), 0) FROM stock_moves WHERE type = 'HOME_USE' AND createdAt >= :s AND createdAt < :e")
    fun observeHomeUse(s: Long, e: Long): Flow<Long>

    /** money that came in for bills (cash + UPI); the part paid from வரவு is not new money */
    @Query("SELECT COALESCE(SUM(totalPaise - creditPaise - fromVaravuPaise), 0) FROM bills WHERE status != 'CANCELLED' AND createdAt >= :s AND createdAt < :e")
    fun observeCashSales(s: Long, e: Long): Flow<Long>

    /** வரவு cash: + kept in the drawer, − given back (for a supplier read it the other way) */
    @Query(
        "SELECT COALESCE(-SUM(l.amountPaise), 0) FROM ledger l JOIN parties p ON p.id = l.partyId " +
            "WHERE p.type = :type AND l.type IN ('ADVANCE', 'REFUND') AND l.createdAt >= :s AND l.createdAt < :e"
    )
    fun observeVaravuCash(type: String, s: Long, e: Long): Flow<Long>

    /** total of ledger rows of these kinds (signed as stored) */
    @Query(
        "SELECT COALESCE(SUM(l.amountPaise), 0) FROM ledger l JOIN parties p ON p.id = l.partyId " +
            "WHERE p.type = :type AND l.type IN (:kinds) AND l.createdAt >= :s AND l.createdAt < :e"
    )
    fun observeLedgerSum(type: String, kinds: List<String>, s: Long, e: Long): Flow<Long>

    @Query("SELECT * FROM ledger WHERE billId = :billId ORDER BY id")
    suspend fun ledgerOfBill(billId: Long): List<LedgerEntry>

    @Query(
        "SELECT COALESCE(SUM(l.amountPaise), 0) FROM ledger l JOIN parties p ON p.id = l.partyId " +
            "WHERE p.type = 'CUSTOMER' AND l.type IN ('CREDIT', 'CANCEL') AND l.createdAt >= :s AND l.createdAt < :e"
    )
    fun observeCreditGiven(s: Long, e: Long): Flow<Long>

    @Query(
        "SELECT COALESCE(-SUM(l.amountPaise), 0) FROM ledger l JOIN parties p ON p.id = l.partyId " +
            "WHERE p.type = :type AND l.type = 'PAYMENT' AND l.createdAt >= :s AND l.createdAt < :e"
    )
    fun observePayments(type: String, s: Long, e: Long): Flow<Long>

    /** the cash part of [observePayments] (UPI payments don't touch the drawer) */
    @Query(
        "SELECT COALESCE(-SUM(l.amountPaise), 0) FROM ledger l JOIN parties p ON p.id = l.partyId " +
            "WHERE p.type = :type AND l.type = 'PAYMENT' AND l.upi = 0 AND l.createdAt >= :s AND l.createdAt < :e"
    )
    fun observePaymentsCash(type: String, s: Long, e: Long): Flow<Long>

    @Query("SELECT COALESCE(SUM(amountPaise), 0) FROM expenses WHERE upi = 0 AND createdAt >= :s AND createdAt < :e")
    fun observeExpenseCash(s: Long, e: Long): Flow<Long>

    @Insert
    suspend fun insertCashMove(m: CashMove): Long

    @Query("DELETE FROM cash_moves WHERE id = :id")
    suspend fun deleteCashMove(id: Long)

    @Query("SELECT * FROM cash_moves WHERE createdAt >= :s AND createdAt < :e ORDER BY createdAt DESC")
    fun observeCashMoves(s: Long, e: Long): Flow<List<CashMove>>

    @Query("SELECT COALESCE(SUM(amountPaise), 0) FROM cash_moves WHERE createdAt >= :s AND createdAt < :e")
    fun observeCashMoveSum(s: Long, e: Long): Flow<Long>

    // ---------- Held bills / phone orders ----------
    @Insert
    suspend fun insertHeld(h: HeldBill): Long

    @Query("DELETE FROM held_bills WHERE id = :id")
    suspend fun deleteHeld(id: Long)

    @Query("SELECT * FROM held_bills ORDER BY createdAt")
    fun observeHeld(): Flow<List<HeldBill>>

    @Query("SELECT COALESCE(SUM(totalPaise), 0) FROM purchases WHERE createdAt >= :s AND createdAt < :e")
    fun observePurchases(s: Long, e: Long): Flow<Long>

    @Query("SELECT COALESCE(SUM(upiPaise), 0) FROM bills WHERE status != 'CANCELLED' AND createdAt >= :s AND createdAt < :e")
    fun observeUpiSales(s: Long, e: Long): Flow<Long>

    @Query(
        "SELECT i.productId AS productId, MAX(i.productName) AS name, MAX(i.unitType) AS unitType, SUM(i.qty) AS qty, " +
            "SUM(i.amountPaise) AS sales, SUM(i.amountPaise - i.costPaise) AS margin, " +
            "COUNT(DISTINCT CASE WHEN b.status != 'RETURN' THEN i.billId END) AS bills FROM bill_items i JOIN bills b ON b.id = i.billId " +
            "WHERE b.status != 'CANCELLED' AND b.createdAt >= :s AND b.createdAt < :e GROUP BY i.productId"
    )
    fun observeItemStats(s: Long, e: Long): Flow<List<ItemStat>>

    // ---------- Edit / delete ----------
    @Query("SELECT l.* FROM ledger l JOIN parties p ON p.id = l.partyId WHERE p.type = :type ORDER BY l.createdAt, l.id")
    fun observeLedgerOfType(type: String): Flow<List<LedgerEntry>>

    @Query("SELECT * FROM ledger WHERE id = :id")
    suspend fun ledgerEntry(id: Long): LedgerEntry?

    @Query("DELETE FROM ledger WHERE id = :id")
    suspend fun deleteLedger(id: Long)

    @Query("DELETE FROM ledger WHERE partyId = :id")
    suspend fun deleteLedgerOf(id: Long)

    @Query("DELETE FROM parties WHERE id = :id")
    suspend fun deleteParty(id: Long)

    @Query("SELECT * FROM purchases ORDER BY createdAt DESC, id DESC LIMIT 200")
    fun observePurchaseList(): Flow<List<Purchase>>

    @Query("SELECT * FROM purchases WHERE id = :id")
    suspend fun purchase(id: Long): Purchase?

    @Query("SELECT * FROM purchase_items WHERE purchaseId = :id ORDER BY id")
    suspend fun purchaseItems(id: Long): List<PurchaseItem>

    @Query("DELETE FROM purchase_items WHERE purchaseId = :id")
    suspend fun deletePurchaseItems(id: Long)

    @Query("DELETE FROM purchases WHERE id = :id")
    suspend fun deletePurchase(id: Long)

    @Query("DELETE FROM ledger WHERE purchaseId = :id")
    suspend fun deleteLedgerOfPurchase(id: Long)

    @Query("DELETE FROM stock_moves WHERE refId = :id AND type = 'PURCHASE'")
    suspend fun deletePurchaseMoves(id: Long)

    @Query("SELECT * FROM stock_moves WHERE type = 'HOME_USE' AND createdAt >= :s AND createdAt < :e ORDER BY createdAt DESC, id DESC")
    fun observeHomeUseMoves(s: Long, e: Long): Flow<List<StockMove>>

    @Query("SELECT * FROM stock_moves WHERE id = :id")
    suspend fun move(id: Long): StockMove?

    @Query("DELETE FROM stock_moves WHERE id = :id")
    suspend fun deleteMove(id: Long)

    @Insert
    suspend fun insertMoveRow(m: StockMove): Long

    // ---------- Part 4: discount, waste, expenses, returns, day close ----------
    @Query("SELECT COALESCE(SUM(discountPaise), 0) FROM bills WHERE status != 'CANCELLED' AND createdAt >= :s AND createdAt < :e")
    fun observeDiscount(s: Long, e: Long): Flow<Long>

    @Query("SELECT COALESCE(SUM(valuePaise), 0) FROM stock_moves WHERE type = 'WASTE' AND createdAt >= :s AND createdAt < :e")
    fun observeWaste(s: Long, e: Long): Flow<Long>

    @Query("SELECT * FROM stock_moves WHERE type = :type AND createdAt >= :s AND createdAt < :e ORDER BY createdAt DESC, id DESC")
    fun observeMovesOfType(type: String, s: Long, e: Long): Flow<List<StockMove>>

    @Insert
    suspend fun insertExpense(x: Expense): Long

    @Query("SELECT * FROM expenses WHERE id = :id")
    suspend fun expense(id: Long): Expense?

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun deleteExpense(id: Long)

    @Query("SELECT * FROM expenses WHERE createdAt >= :s AND createdAt < :e ORDER BY createdAt DESC, id DESC")
    fun observeExpenses(s: Long, e: Long): Flow<List<Expense>>

    @Query("SELECT COALESCE(SUM(amountPaise), 0) FROM expenses WHERE createdAt >= :s AND createdAt < :e")
    fun observeExpenseTotal(s: Long, e: Long): Flow<Long>

    /** cash out for purchases: paid to the supplier + transport / loading paid on the spot */
    @Query("SELECT COALESCE(SUM(CASE WHEN paidUpi = 1 THEN 0 ELSE paidPaise END + extraPaise), 0) FROM purchases WHERE createdAt >= :s AND createdAt < :e")
    fun observePurchasePaid(s: Long, e: Long): Flow<Long>

    @Query("SELECT bi.* FROM bill_items bi JOIN bills b ON b.id = bi.billId WHERE b.returnOf = :billId AND b.status = 'RETURN'")
    suspend fun returnedItems(billId: Long): List<BillItem>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putDayClose(d: DayClose)

    @Query("SELECT * FROM day_close ORDER BY day DESC LIMIT 1")
    suspend fun lastDayClose(): DayClose?

    @Query("SELECT * FROM day_close WHERE day = :day")
    fun observeDayClose(day: Long): Flow<DayClose?>

    // ---------- Day In / Day Out ----------
    @Query(
        "SELECT p.name AS name, p.type AS partyType, l.type AS type, l.amountPaise AS amount, l.createdAt AS createdAt " +
            "FROM ledger l JOIN parties p ON p.id = l.partyId WHERE l.createdAt >= :s AND l.createdAt < :e ORDER BY l.createdAt"
    )
    suspend fun ledgerRows(s: Long, e: Long): List<LedgerRow>

    @Query("SELECT * FROM day_close WHERE day = :day")
    suspend fun dayClose(day: Long): DayClose?

    @Query("SELECT * FROM day_close WHERE closedAt IS NULL AND leave = 0 AND day < :today ORDER BY day DESC LIMIT 1")
    fun observeOpenOldDay(today: Long): Flow<DayClose?>

    @Query("SELECT * FROM day_close WHERE closedAt IS NOT NULL AND leave = 0 AND day < :day ORDER BY day DESC LIMIT 1")
    suspend fun lastClosedBefore(day: Long): DayClose?

    @Query("SELECT * FROM purchases WHERE createdAt >= :s AND createdAt < :e ORDER BY createdAt")
    suspend fun purchasesBetween(s: Long, e: Long): List<Purchase>

    @Query("SELECT * FROM products")
    suspend fun allProducts(): List<Product>

    // ---------- Fair price rules ----------
    @Query("SELECT * FROM price_rules")
    fun observePriceRules(): Flow<List<PriceRule>>

    @Query("SELECT * FROM price_rules")
    suspend fun priceRules(): List<PriceRule>

    @androidx.room.Upsert
    suspend fun upsertPriceRule(r: PriceRule)

    @Query("DELETE FROM price_rules")
    suspend fun clearPriceRules()

    /** Stock movement per item and kind since [since] (signed: sales and waste are negative). */
    @Query("SELECT productId, type, COALESCE(SUM(qtyChange), 0) AS qty FROM stock_moves WHERE createdAt >= :since GROUP BY productId, type")
    suspend fun moveSums(since: Long): List<MoveSum>

    @Query(
        "SELECT p.category AS category, COALESCE(SUM(bi.amountPaise), 0) AS sales, COALESCE(SUM(bi.amountPaise - bi.costPaise), 0) AS margin " +
            "FROM bill_items bi JOIN bills b ON b.id = bi.billId JOIN products p ON p.id = bi.productId " +
            "WHERE b.status != 'CANCELLED' AND b.createdAt >= :s AND b.createdAt < :e GROUP BY p.category ORDER BY margin DESC"
    )
    suspend fun categoryProfit(s: Long, e: Long): List<CatProfit>

    @Query("SELECT partyId, COALESCE(SUM(totalPaise), 0) AS total, MAX(createdAt) AS lastAt FROM purchases WHERE partyId IS NOT NULL AND createdAt >= :s AND createdAt < :e GROUP BY partyId")
    suspend fun supplierSums(s: Long, e: Long): List<SupplierSum>

    // ---------- Units (தேங்காய், சில்லு, டஜன், மூட்டை …) ----------
    @Query("SELECT * FROM product_units ORDER BY productId, forBuy, qty DESC")
    fun observeUnits(): Flow<List<ProductUnit>>

    @Insert
    suspend fun insertUnit(u: ProductUnit): Long

    @Query("DELETE FROM product_units WHERE id = :id")
    suspend fun deleteUnit(id: Long)

    @Query("DELETE FROM product_units WHERE productId = :pid")
    suspend fun deleteUnitsOf(pid: Long)

    @Query("UPDATE products SET unitType = :unit, currentStock = :stock, minStock = :min, fullStock = :full, costPaise = :cost, marginValue = :margin, updatedAt = :t WHERE id = :id")
    suspend fun convertUnit(id: Long, unit: String, stock: Long, min: Long, full: Long, cost: Long, margin: Long, t: Long)

    @Query("SELECT * FROM stock_moves WHERE productId = :id ORDER BY createdAt DESC, id DESC LIMIT :n")
    suspend fun movesOf(id: Long, n: Int): List<StockMove>

    @Query("SELECT * FROM price_history WHERE productId = :id ORDER BY createdAt DESC, id DESC LIMIT :n")
    suspend fun pricesOf(id: Long, n: Int): List<PriceHistory>

    /** qty already sent back from a purchase, per item */
    @Query("SELECT pi.productId AS productId, 'PRETURN' AS type, COALESCE(SUM(pi.qty), 0) AS qty FROM purchase_items pi JOIN purchases p ON p.id = pi.purchaseId WHERE p.returnOf = :id GROUP BY pi.productId")
    suspend fun returnedFrom(id: Long): List<MoveSum>

    @Query("UPDATE products SET expiryDay = :day WHERE id = :id")
    suspend fun setExpiry(id: Long, day: Long)

    /** Items with an expiry date on stock that is still on the shelf. */
    @Query("SELECT * FROM products WHERE isActive = 1 AND expiryDay > 0 AND currentStock > 0 ORDER BY expiryDay")
    fun observeExpiring(): Flow<List<Product>>

    @Query("UPDATE products SET code = :code WHERE id = :id")
    suspend fun setCode(id: Long, code: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putSpecialDay(d: SpecialDay)

    @Query("DELETE FROM special_days WHERE day = :day")
    suspend fun deleteSpecialDay(day: Long)

    @Query("SELECT * FROM special_days WHERE day >= :s AND day < :e ORDER BY day")
    fun observeSpecialDays(s: Long, e: Long): Flow<List<SpecialDay>>

    @Query("SELECT * FROM special_days WHERE day >= :s AND day < :e ORDER BY day")
    suspend fun specialDays(s: Long, e: Long): List<SpecialDay>

    @Query("DELETE FROM day_close WHERE day = :day")
    suspend fun deleteDayClose(day: Long)

    // ---------- Settings ----------
    @Query("SELECT * FROM settings")
    fun observeSettings(): Flow<List<Setting>>

    @Query("SELECT v FROM settings WHERE k = :k")
    suspend fun setting(k: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putSetting(s: Setting)
}
