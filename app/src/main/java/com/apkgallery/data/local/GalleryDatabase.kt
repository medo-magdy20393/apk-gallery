package com.apkgallery.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [FavouriteEntity::class, IgnoredFolderEntity::class, MediaAnalysisEntity::class],
    version = 4,
    exportSchema = false,
)
abstract class GalleryDatabase : RoomDatabase() {
    abstract fun favouriteDao(): FavouriteDao
    abstract fun ignoredFolderDao(): IgnoredFolderDao
    abstract fun mediaAnalysisDao(): MediaAnalysisDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE favourites ADD COLUMN favouritedAt INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS ignored_folders (bucketId TEXT NOT NULL PRIMARY KEY)")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS media_analysis (
                        mediaStoreId INTEGER NOT NULL,
                        isVideo INTEGER NOT NULL,
                        sizeBytes INTEGER NOT NULL,
                        dateModified INTEGER NOT NULL,
                        contentHash TEXT,
                        perceptualHash INTEGER,
                        topics TEXT,
                        PRIMARY KEY(mediaStoreId, isVideo)
                    )""".trimIndent(),
                )
            }
        }

        @Volatile
        private var INSTANCE: GalleryDatabase? = null

        fun getInstance(context: Context): GalleryDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    GalleryDatabase::class.java,
                    "apk-gallery.db",
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4).build().also { INSTANCE = it }
            }
        }
    }
}
