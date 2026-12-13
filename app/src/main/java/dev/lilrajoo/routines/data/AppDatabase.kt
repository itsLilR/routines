package dev.lilrajoo.routines.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        RuleEntity::class,
        PlaceEntity::class,
        AreaEntity::class,
        DrinkEntity::class,
        LogEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun ruleDao(): RuleDao
    abstract fun placeDao(): PlaceDao
    abstract fun drinkDao(): DrinkDao
    abstract fun logDao(): LogDao
}
