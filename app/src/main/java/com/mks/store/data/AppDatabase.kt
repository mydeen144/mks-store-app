package com.mks.store.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        Product::class, PriceHistory::class, Party::class, Bill::class, BillItem::class,
        Purchase::class, PurchaseItem::class, StockMove::class, LedgerEntry::class, Setting::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): MksDao

    companion object {
        const val NAME = "mks.db"

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, NAME).build()
    }
}
