package com.rolla.musicplayer.core.database.migration

import androidx.room.migration.Migration

/** Every migration, oldest first. DatabaseModule installs exactly this list, and MigrationTest replays it from v1. */
val ALL_MIGRATIONS: Array<Migration> =
    arrayOf(
        MIGRATION_1_2,
        MIGRATION_2_3,
        MIGRATION_3_4,
        MIGRATION_4_5,
        MIGRATION_5_6,
        MIGRATION_6_7,
        MIGRATION_7_8,
        MIGRATION_8_9,
    )
