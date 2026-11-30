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

    @Query("SELECT * FROM products WHERE isActive = 1 AND minStock > 0 AND currentStock <= minStock ORDER BY nameTa COLLATE NOCASE")
    fun observeLowStock(): Flow<List<Product>>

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

    @Query("SELECT COUNT(*) FROM bills WHERE status != 'CANCELLED' AND createdAt >= :s AND createdAt < :e")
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

    @Query("SELECT COALESCE(SUM(totalPaise - creditPaise), 0) FROM bills WHERE status != 'CANCELLED' AND createdAt >= :s AND createdAt < :e")
    fun observeCashSales(s: Long, e: Long): Flow<Long>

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

    @Query("SELECT COALESCE(SUM(totalPaise), 0) FROM purchases WHERE createdAt >= :s AND createdAt < :e")
    fun observePurchases(s: Long, e: Long): Flow<Long>

    // ---------- Settings ----------
    @Query("SELECT * FROM settings")
    fun observeSettings(): Flow<List<Setting>>

    @Query("SELECT v FROM settings WHERE k = :k")
    suspend fun setting(k: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putSetting(s: Setting)
}
