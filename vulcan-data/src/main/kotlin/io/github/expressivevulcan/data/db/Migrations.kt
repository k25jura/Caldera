package io.github.expressivevulcan.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Keeps the pairing and rebuilds the caches, which `sync_status` being empty refills on the next
 * open. A sample account goes too, because its tabs could not refill. The statements are copied from
 * schemas/.../2.json, since Room validates the exact table definitions.
 */
internal val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) = STATEMENTS_1_2.forEach(db::execSQL)
}

private val STATEMENTS_1_2 = listOf(
    "ALTER TABLE `account` ADD COLUMN `constituentId` INTEGER",
    "ALTER TABLE `account` ADD COLUMN `schoolShort` TEXT",
    "ALTER TABLE `account` ADD COLUMN `schoolAddress` TEXT",
    "ALTER TABLE `account` ADD COLUMN `schoolPatron` TEXT",
    "ALTER TABLE `account` ADD COLUMN `pupilNumber` INTEGER",
    "ALTER TABLE `account` ADD COLUMN `journalStart` TEXT",
    "ALTER TABLE `account` ADD COLUMN `journalEnd` TEXT",
    "ALTER TABLE `account` ADD COLUMN `educators` TEXT NOT NULL DEFAULT ''",
    "ALTER TABLE `period` ADD COLUMN `level` INTEGER",
    "DROP TABLE `grade`",
    "CREATE TABLE IF NOT EXISTS `grade` (`id` INTEGER NOT NULL, `periodId` INTEGER NOT NULL, `subjectId` INTEGER NOT NULL, `subjectName` TEXT NOT NULL, `content` TEXT NOT NULL, `value` REAL, `weight` REAL NOT NULL, `columnName` TEXT NOT NULL, `categoryName` TEXT, `comment` TEXT, `teacherName` TEXT, `createdAt` TEXT, `color` INTEGER, `categoryCode` TEXT, `modifiedAt` TEXT, `replacedContent` TEXT, PRIMARY KEY(`id`))",
    "CREATE INDEX IF NOT EXISTS `index_grade_periodId` ON `grade` (`periodId`)",
    "DROP TABLE `lesson`",
    "CREATE TABLE IF NOT EXISTS `lesson` (`id` INTEGER NOT NULL, `date` TEXT NOT NULL, `startTime` TEXT, `endTime` TEXT, `position` INTEGER NOT NULL, `subjectName` TEXT, `teacherName` TEXT, `room` TEXT, `groupName` TEXT, `status` TEXT NOT NULL, `note` TEXT, `changeGroup` TEXT, `movedTo` TEXT, `movedFrom` TEXT, `changeId` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`, `date`, `position`, `changeId`))",
    "CREATE INDEX IF NOT EXISTS `index_lesson_date` ON `lesson` (`date`)",
    "DROP TABLE `attendance`",
    "CREATE TABLE IF NOT EXISTS `attendance` (`id` INTEGER NOT NULL, `date` TEXT NOT NULL, `position` INTEGER, `subjectName` TEXT, `topic` TEXT, `teacherName` TEXT, `presenceName` TEXT, `presenceSymbol` TEXT, `status` TEXT NOT NULL, `startTime` TEXT, `endTime` TEXT, `groupName` TEXT, PRIMARY KEY(`id`, `date`))",
    "CREATE INDEX IF NOT EXISTS `index_attendance_date` ON `attendance` (`date`)",
    "DROP TABLE `sync_status`",
    "CREATE TABLE IF NOT EXISTS `sync_status` (`domain` TEXT NOT NULL, `lastSuccessAt` INTEGER, `failure` TEXT, `failureDetail` TEXT, PRIMARY KEY(`domain`))",
    "CREATE TABLE IF NOT EXISTS `term_summary` (`periodId` INTEGER NOT NULL, `subjectId` INTEGER NOT NULL, `subjectName` TEXT NOT NULL, `position` INTEGER NOT NULL, `proposed` TEXT, `final` TEXT, `average` REAL, PRIMARY KEY(`periodId`, `subjectId`))",
    "CREATE TABLE IF NOT EXISTS `behaviour_grade` (`id` INTEGER NOT NULL, `periodId` INTEGER NOT NULL, `content` TEXT NOT NULL, `columnName` TEXT, `comment` TEXT, `teacherName` TEXT, `createdAt` TEXT, PRIMARY KEY(`id`))",
    "CREATE INDEX IF NOT EXISTS `index_behaviour_grade_periodId` ON `behaviour_grade` (`periodId`)",
    "CREATE TABLE IF NOT EXISTS `exam` (`id` INTEGER NOT NULL, `subjectName` TEXT NOT NULL, `type` TEXT NOT NULL, `description` TEXT NOT NULL, `deadline` TEXT NOT NULL, `createdAt` TEXT, `modifiedAt` TEXT, `teacherName` TEXT, PRIMARY KEY(`id`))",
    "CREATE INDEX IF NOT EXISTS `index_exam_deadline` ON `exam` (`deadline`)",
    "CREATE TABLE IF NOT EXISTS `lucky_number` (`day` TEXT NOT NULL, `number` INTEGER NOT NULL, PRIMARY KEY(`day`))",
    "CREATE TABLE IF NOT EXISTS `day_off` (`id` INTEGER NOT NULL, `name` TEXT NOT NULL, `start` TEXT NOT NULL, `end` TEXT NOT NULL, PRIMARY KEY(`id`))",
    "CREATE TABLE IF NOT EXISTS `presence_month` (`periodId` INTEGER NOT NULL, `month` INTEGER NOT NULL, `percentage` REAL, `absences` INTEGER NOT NULL, `absencesJustified` INTEGER NOT NULL, `lateArrivals` INTEGER NOT NULL, `lateArrivalsJustified` INTEGER NOT NULL, `exemptions` INTEGER NOT NULL, `absencesDueToSchool` INTEGER NOT NULL, PRIMARY KEY(`periodId`, `month`))",
    "DELETE FROM `account` WHERE `isSample` = 1",
    "DELETE FROM `period` WHERE NOT EXISTS (SELECT 1 FROM `account`)",
)

/** Adds columns and a table only, so no cache is dropped and nothing needs to sync again. */
internal val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) = STATEMENTS_2_3.forEach(db::execSQL)
}

private val STATEMENTS_2_3 = listOf(
    "ALTER TABLE `lesson` ADD COLUMN `plannedSubject` TEXT",
    "ALTER TABLE `lesson` ADD COLUMN `tripName` TEXT",
    "CREATE TABLE IF NOT EXISTS `grade_read` (`gradeId` INTEGER NOT NULL, PRIMARY KEY(`gradeId`))",
)

/** Adds columns and two tables only, so the pairing and every cache stay as they were. */
internal val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) = STATEMENTS_3_4.forEach(db::execSQL)
}

private val STATEMENTS_3_4 = listOf(
    "ALTER TABLE `account` ADD COLUMN `loginId` INTEGER",
    "ALTER TABLE `account` ADD COLUMN `loginRole` TEXT",
    "ALTER TABLE `account` ADD COLUMN `schoolTopic` TEXT",
    "ALTER TABLE `account` ADD COLUMN `constituentName` TEXT",
    "ALTER TABLE `account` ADD COLUMN `constituentAddress` TEXT",
    "ALTER TABLE `account` ADD COLUMN `constituentPatron` TEXT",
    "CREATE TABLE IF NOT EXISTS `school_info` (`id` INTEGER NOT NULL, `topic` TEXT NOT NULL, `content` TEXT NOT NULL, `date` TEXT, `modifiedAt` INTEGER, PRIMARY KEY(`id`))",
    "CREATE TABLE IF NOT EXISTS `notified` (`domain` TEXT NOT NULL, `key` TEXT NOT NULL, PRIMARY KEY(`domain`, `key`))",
)

/** Adds one table only, so the pairing and every cache stay as they were. */
internal val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) = STATEMENTS_4_5.forEach(db::execSQL)
}

internal val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) = db.execSQL("ALTER TABLE `grade` ADD COLUMN `percent` TEXT")
}

internal val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) = db.execSQL("ALTER TABLE `notified` ADD COLUMN `snapshot` TEXT")
}

internal val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) = db.execSQL("ALTER TABLE `attendance` ADD COLUMN `observedChangeOn` TEXT")
}

private val STATEMENTS_4_5 = listOf(
    "CREATE TABLE IF NOT EXISTS `teacher` (`id` INTEGER NOT NULL, `name` TEXT, `surname` TEXT, `displayName` TEXT, `description` TEXT, PRIMARY KEY(`id`))",
)

internal val MIGRATION_9_10 = object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        for (field in listOf("subject", "assignedOn", "createdAt", "answerAt", "deadline")) {
            db.execSQL("ALTER TABLE journal ADD COLUMN assignment_$field TEXT")
        }
    }
}

internal val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE account ADD COLUMN boxKey TEXT")
        db.execSQL("ALTER TABLE account ADD COLUMN boxName TEXT")
        db.execSQL("ALTER TABLE account ADD COLUMN pupilLoginId INTEGER")
        db.execSQL("ALTER TABLE account ADD COLUMN questionnaireRoot TEXT")
        db.execSQL("ALTER TABLE attendance ADD COLUMN lessonClassId INTEGER")
        db.execSQL("ALTER TABLE attendance ADD COLUMN justificationStatus INTEGER")
        db.execSQL("ALTER TABLE behaviour_grade ADD COLUMN positive INTEGER")
        db.execSQL("CREATE TABLE journal_flag (name TEXT NOT NULL PRIMARY KEY)")
        db.execSQL("""CREATE TABLE journal (
            shelf TEXT NOT NULL, id TEXT NOT NULL, title TEXT NOT NULL, body TEXT NOT NULL,
            date TEXT, time TEXT NOT NULL, detail TEXT NOT NULL, people TEXT NOT NULL, thread TEXT,
            attachments TEXT NOT NULL, unread INTEGER NOT NULL, withdrawn INTEGER NOT NULL,
            answerRequired INTEGER NOT NULL, PRIMARY KEY(shelf, id))""")
    }
}
