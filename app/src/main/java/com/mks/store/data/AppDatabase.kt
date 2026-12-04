package com.mks.store.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        Product::class, PriceHistory::class, Party::class, Bill::class, BillItem::class,
        Purchase::class, PurchaseItem::class, StockMove::class, LedgerEntry::class, Setting::class,
        Expense::class, DayClose::class, SpecialDay::class
    , PriceRule::class, ProductUnit::class, CashMove::class, HeldBill::class],
    version = 15,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): MksDao

    companion object {
        const val NAME = "mks.db"

        /** v2 adds the item category. Existing data is kept. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE products ADD COLUMN category TEXT NOT NULL DEFAULT ''")
            }
        }

        /** v3 adds the UPI part of each bill. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE bills ADD COLUMN upiPaise INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** v4: bill discount and returns, shop expenses, day closing. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE bills ADD COLUMN discountPaise INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE bills ADD COLUMN returnOf INTEGER")
                db.execSQL("CREATE TABLE IF NOT EXISTS `expenses` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `category` TEXT NOT NULL, `amountPaise` INTEGER NOT NULL, `note` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_createdAt` ON `expenses` (`createdAt`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `day_close` (`day` INTEGER NOT NULL, `openingPaise` INTEGER NOT NULL, `expectedPaise` INTEGER NOT NULL, `countedPaise` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`day`))")
            }
        }

        /** v5: Day In / Day Out. Days closed before this are marked closed. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE day_close ADD COLUMN closedAt INTEGER")
                db.execSQL("UPDATE day_close SET closedAt = createdAt WHERE countedPaise >= 0")
            }
        }

        /** v6: leave days and the owner's own special days. */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE day_close ADD COLUMN leave INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE TABLE IF NOT EXISTS `special_days` (`day` INTEGER NOT NULL, `title` TEXT NOT NULL, `items` TEXT NOT NULL DEFAULT '', PRIMARY KEY(`day`))")
            }
        }

        /** v7: the shop can open again after Day Out on the same day. */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE day_close ADD COLUMN sessions TEXT NOT NULL DEFAULT ''")
            }
        }

        /** v8: low-stock alert as a % of the stock after the last purchase. */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE products ADD COLUMN fullStock INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE products SET fullStock = currentStock WHERE currentStock > 0")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE products ADD COLUMN code TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE products ADD COLUMN emoji TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE products ADD COLUMN barcode TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE bills ADD COLUMN keptPaise INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE bills ADD COLUMN fromVaravuPaise INTEGER NOT NULL DEFAULT 0")
            }
        }

        const val TEST_NAME = "mks_test.db"

        /** The file in use: the practice one in test mode. */
        fun fileName(context: Context): String = if (com.mks.store.TestMode.on(context)) TEST_NAME else NAME

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE products ADD COLUMN mrpPaise INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE products ADD COLUMN lossBp INTEGER NOT NULL DEFAULT -1")
                db.execSQL("ALTER TABLE products ADD COLUMN compPaise INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE TABLE IF NOT EXISTS price_rules (category TEXT NOT NULL, lossBp INTEGER NOT NULL, minBp INTEGER NOT NULL, recBp INTEGER NOT NULL, maxBp INTEGER NOT NULL, PRIMARY KEY(category))")
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE products ADD COLUMN expiryDay INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE purchases ADD COLUMN discountPaise INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE purchases ADD COLUMN extraPaise INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE purchases ADD COLUMN returnOf INTEGER")
                db.execSQL("ALTER TABLE stock_moves ADD COLUMN note TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE price_history ADD COLUMN sellPaise INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE parties ADD COLUMN limitPaise INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE parties ADD COLUMN dueDays INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS product_units (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, productId INTEGER NOT NULL, name TEXT NOT NULL, qty INTEGER NOT NULL, pricePaise INTEGER NOT NULL, forBuy INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS cash_moves (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, amountPaise INTEGER NOT NULL, note TEXT NOT NULL, createdAt INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS held_bills (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, partyId INTEGER, note TEXT NOT NULL, delivery INTEGER NOT NULL, data TEXT NOT NULL, createdAt INTEGER NOT NULL)")
                db.execSQL("ALTER TABLE expenses ADD COLUMN upi INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE ledger ADD COLUMN upi INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE purchases ADD COLUMN paidUpi INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE products ADD COLUMN wholesalePaise INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE parties ADD COLUMN wholesale INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, fileName(context))
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15)
                .build()
    }
}
