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
}

@Database(
    entities = [
        AccountEntity::class,
        PeriodEntity::class,
        GradeEntity::class,
        LessonEntity::class,
        AttendanceEntity::class,
        SyncStatusEntity::class,
    ],
    version = 1,
)
@TypeConverters(Converters::class)
abstract class VulcanDatabase : RoomDatabase() {

    abstract fun accountDao(): AccountDao
    abstract fun gradeDao(): GradeDao
    abstract fun lessonDao(): LessonDao
    abstract fun attendanceDao(): AttendanceDao
    abstract fun syncStatusDao(): SyncStatusDao

    companion object {
        fun create(context: Context): VulcanDatabase =
            Room.databaseBuilder(context, VulcanDatabase::class.java, "vulcan.db").build()
    }
}
