package com.expeysi.app.data.ledger

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import java.util.UUID

@Database(
    entities = [
        BookRow::class,
        AccountRow::class,
        CategoryRow::class,
        PartyRow::class,
        DebtRow::class,
        EventRow::class,
        CashRow::class,
        ClaimRow::class,
        AllocationRow::class,
        CursorRow::class,
    ],
    version = 1,
    exportSchema = true,
)
internal abstract class LedgerDatabase : RoomDatabase() {
    abstract fun dao(): LedgerDao

    companion object {
        // Старый файл не открываем новой схемой даже при первой установке поверх 0.2.0.
        fun hasLegacyData(context: Context): Boolean = context.getDatabasePath("expeysi.db").exists()

        fun open(context: Context, userId: String, familyId: String): LedgerDatabase {
            require(userId.isNotBlank() && familyId.isNotBlank())
            val scope = UUID.nameUUIDFromBytes("${userId.length}:$userId$familyId".toByteArray())
            return Room.databaseBuilder(context.applicationContext, LedgerDatabase::class.java, "books-$scope.db").build()
        }
    }
}
