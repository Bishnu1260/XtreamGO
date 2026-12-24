package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        WatchlistItem::class,
        AdminCatalogEntity::class,
        DeletedMediaEntity::class,
        HomePinEntity::class,
        AdminCategoryEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class XtreamDatabase : RoomDatabase() {

    abstract fun watchlistDao(): WatchlistDao
    abstract fun catalogDao(): CatalogDao

    companion object {
        @Volatile
        private var INSTANCE: XtreamDatabase? = null

        @Volatile
        private var INSTANCE_APP_HASH: Int = 0

        fun getDatabase(context: Context): XtreamDatabase {
            val appCtx = context.applicationContext
            val appHash = System.identityHashCode(appCtx)
            val current = INSTANCE
            if (current != null && INSTANCE_APP_HASH == appHash) {
                return current
            }
            return synchronized(this) {
                val existing = INSTANCE
                if (existing != null && INSTANCE_APP_HASH == appHash) {
                    existing
                } else {
                    try {
                        existing?.close()
                    } catch (_: Throwable) {}
                    val instance = Room.databaseBuilder(
                        appCtx,
                        XtreamDatabase::class.java,
                        "xtreamgo_local.db"
                    )
                        .fallbackToDestructiveMigration(true)
                        .build()
                    INSTANCE = instance
                    INSTANCE_APP_HASH = appHash
                    instance
                }
            }
        }
    }
}
