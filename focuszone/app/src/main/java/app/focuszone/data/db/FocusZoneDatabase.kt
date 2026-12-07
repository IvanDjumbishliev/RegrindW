package app.focuszone.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [FocusSessionEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class FocusZoneDatabase : RoomDatabase() {
    abstract fun focusSessionDao(): FocusSessionDao
}
