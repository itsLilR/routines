package dev.lilrajoo.routines.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** Turns a v1 single-trigger row into the v2 `triggersJson` list: `[{"id":...,"config":{...}}]`. */
fun migrateRuleRow1to2(triggerId: String, triggerConfigJson: String): String {
    val id = Json.encodeToString(String.serializer(), triggerId)
    return """[{"id":$id,"config":$triggerConfigJson}]"""
}

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `rules_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, `enabled` INTEGER NOT NULL, `kind` TEXT NOT NULL, `category` TEXT NOT NULL, " +
                "`triggersJson` TEXT NOT NULL, `conditionsJson` TEXT NOT NULL, `actionsJson` TEXT NOT NULL, " +
                "`color` INTEGER NOT NULL, `icon` TEXT NOT NULL, `lastRunMillis` INTEGER, `lastRunOk` INTEGER)",
        )
        db.query("SELECT id, name, enabled, triggerId, triggerConfigJson, conditionsJson, actionsJson FROM rules").use { c ->
            while (c.moveToNext()) {
                val triggers = migrateRuleRow1to2(c.getString(3), c.getString(4))
                db.execSQL(
                    "INSERT INTO rules_new (id, name, enabled, kind, category, triggersJson, conditionsJson, actionsJson, color, icon) " +
                        "VALUES (?, ?, ?, 'AUTOMATION', 'Other', ?, ?, ?, 0, '')",
                    arrayOf<Any>(c.getLong(0), c.getString(1), c.getInt(2), triggers, c.getString(5), c.getString(6)),
                )
            }
        }
        db.execSQL("DROP TABLE `rules`")
        db.execSQL("ALTER TABLE `rules_new` RENAME TO `rules`")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `modes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, " +
                "`color` INTEGER NOT NULL, `icon` TEXT NOT NULL, `changesJson` TEXT NOT NULL, " +
                "`startTriggersJson` TEXT NOT NULL, `endTriggersJson` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `active_mode` (`slot` INTEGER NOT NULL, `modeId` INTEGER NOT NULL, " +
                "`startedMillis` INTEGER NOT NULL, `savedJson` TEXT NOT NULL, PRIMARY KEY(`slot`))",
        )
    }
}
