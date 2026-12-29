package com.example.weatherforecast.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [DiaryEntity::class],
    version = 3,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class DiaryDatabase : RoomDatabase() {

    abstract fun diaryDao(): DiaryDao

    companion object {
        private const val DB_NAME = "diary.db"

        /**
         * v1 → v2：去掉 title 列。
         * SQLite 3.22（API 29 内置）不支持 DROP COLUMN，因此走"建新表 + 拷数据 + 换名"。
         * 列的声明必须与 Room 为 v2 生成的建表语句一致，否则启动时校验会失败。
         */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `diary_new` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`content` TEXT NOT NULL, " +
                        "`diaryDate` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "`imageUri` TEXT, " +
                        "`imageSource` TEXT, " +
                        "`cityName` TEXT, " +
                        "`weatherText` TEXT, " +
                        "`temperature` TEXT, " +
                        "`weatherIcon` TEXT, " +
                        "`latitude` REAL, " +
                        "`longitude` REAL)"
                )
                db.execSQL(
                    "INSERT INTO `diary_new` (`id`, `content`, `diaryDate`, `createdAt`, `imageUri`, " +
                        "`imageSource`, `cityName`, `weatherText`, `temperature`, `weatherIcon`, " +
                        "`latitude`, `longitude`) " +
                        "SELECT `id`, `content`, `diaryDate`, `createdAt`, `imageUri`, " +
                        "`imageSource`, `cityName`, `weatherText`, `temperature`, `weatherIcon`, " +
                        "`latitude`, `longitude` FROM `diary`"
                )
                db.execSQL("DROP TABLE `diary`")
                db.execSQL("ALTER TABLE `diary_new` RENAME TO `diary`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_diary_diaryDate` ON `diary` (`diaryDate`)")
            }
        }

        /**
         * v2 → v3：diaryDate 从"本地零点毫秒"改为"epochDay 日历日"。
         * 先按本地时区取出原来的日历日，再换算成 UTC 纪元日，跨时区不会漂移。
         * 列类型仍是 INTEGER，所以只迁移数据，不改表结构。
         */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "UPDATE `diary` SET `diaryDate` = " +
                        "CAST(julianday(date(`diaryDate` / 1000, 'unixepoch', 'localtime')) " +
                        "- 2440587.5 AS INTEGER)"
                )
            }
        }

        fun build(context: Context): DiaryDatabase =
            Room.databaseBuilder(context, DiaryDatabase::class.java, DB_NAME)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()
    }
}
