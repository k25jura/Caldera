package io.github.expressivevulcan.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/** Dates are ISO text, so SQL ordering and BETWEEN work on calendar days with no time zone involved. */
internal class Converters {

    @TypeConverter
    fun fromDate(value: LocalDate?): String? = value?.toString()

    @TypeConverter
    fun toDate(value: String?): LocalDate? = value?.let(LocalDate::parse)

    @TypeConverter
    fun fromTime(value: LocalTime?): String? = value?.toString()

    @TypeConverter
    fun toTime(value: String?): LocalTime? = value?.let(LocalTime::parse)

    @TypeConverter
    fun fromInstant(value: Instant?): Long? = value?.toEpochMilli()

    @TypeConverter
    fun toInstant(value: Long?): Instant? = value?.let(Instant::ofEpochMilli)

    @TypeConverter
    fun fromList(value: List<String>): String = value.joinToString(LIST_SEPARATOR)

    @TypeConverter
    fun toList(value: String): List<String> = if (value.isEmpty()) emptyList() else value.split(LIST_SEPARATOR)

    private companion object {
        const val LIST_SEPARATOR = "\n"
    }
}

@Database(
    entities = [
        JournalEntry::class,
        JournalFlag::class,
        AccountEntity::class,
        PeriodEntity::class,
        GradeEntity::class,
        LessonEntity::class,
        AttendanceEntity::class,
        SyncStatusEntity::class,
        TermSummaryEntity::class,
        BehaviourGradeEntity::class,
        ExamEntity::class,
        LuckyNumberEntity::class,
        DayOffEntity::class,
        PresenceMonthEntity::class,
        GradeReadEntity::class,
        SchoolInfoEntity::class,
        TeacherEntity::class,
        NotifiedEntity::class,
    ],
    version = 10,
)
@TypeConverters(Converters::class, JournalConverters::class)
abstract class VulcanDatabase : RoomDatabase() {

    abstract fun journalDao(): JournalDao
    abstract fun accountDao(): AccountDao
    abstract fun gradeDao(): GradeDao
    abstract fun lessonDao(): LessonDao
    abstract fun attendanceDao(): AttendanceDao
    abstract fun syncStatusDao(): SyncStatusDao
    abstract fun termSummaryDao(): TermSummaryDao
    abstract fun behaviourGradeDao(): BehaviourGradeDao
    abstract fun examDao(): ExamDao
    abstract fun luckyNumberDao(): LuckyNumberDao
    abstract fun dayOffDao(): DayOffDao
    abstract fun presenceMonthDao(): PresenceMonthDao
    abstract fun gradeReadDao(): GradeReadDao
    abstract fun schoolInfoDao(): SchoolInfoDao
    abstract fun teacherDao(): TeacherDao
    abstract fun notifiedDao(): NotifiedDao

    companion object {
        fun create(context: Context, name: String = "vulcan.db"): VulcanDatabase =
            Room.databaseBuilder(context, VulcanDatabase::class.java, name)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10)
                .build()
    }
}
