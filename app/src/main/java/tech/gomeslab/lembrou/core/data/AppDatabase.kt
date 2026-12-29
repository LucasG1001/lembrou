package tech.gomeslab.lembrou.core.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.serialization.json.Json
import tech.gomeslab.lembrou.feature.backup.data.BackupDao
import tech.gomeslab.lembrou.feature.reminder.data.ReminderDao
import tech.gomeslab.lembrou.feature.reminder.domain.Category
import tech.gomeslab.lembrou.feature.reminder.domain.DoneEntry
import tech.gomeslab.lembrou.feature.reminder.domain.MagnetColor
import tech.gomeslab.lembrou.feature.reminder.domain.MagnetShape
import tech.gomeslab.lembrou.feature.reminder.domain.Reminder
import tech.gomeslab.lembrou.feature.reminder.domain.Repeat
import java.time.LocalDateTime

class Converters {
    @TypeConverter fun toDateTime(text: String?): LocalDateTime? = text?.let(LocalDateTime::parse)
    @TypeConverter fun fromDateTime(value: LocalDateTime?): String? = value?.toString()
    @TypeConverter fun toRepeat(text: String?): Repeat? = text?.let { Json.decodeFromString(Repeat.serializer(), it) }
    @TypeConverter fun fromRepeat(value: Repeat?): String? = value?.let { Json.encodeToString(Repeat.serializer(), it) }
    @TypeConverter fun toMinutes(text: String): List<Int> = text.split(",").filter { it.isNotEmpty() }.map { it.toInt() }
    @TypeConverter fun fromMinutes(value: List<Int>): String = value.joinToString(",")
}

@Database(entities = [Reminder::class, Category::class, DoneEntry::class], version = 1, exportSchema = true)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun reminders(): ReminderDao
    abstract fun backup(): BackupDao

    companion object {
        private const val NAME = "lembrou.db"

        /**
         * No armazenamento liberado antes do primeiro desbloqueio: se o celular reiniciar sozinho de
         * madrugada, os lembretes ainda precisam tocar.
         */
        fun open(context: Context): AppDatabase =
            Room.databaseBuilder(context.createDeviceProtectedStorageContext(), AppDatabase::class.java, NAME)
                .addCallback(FirstCategories).build()
    }

    object FirstCategories : Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) {
            listOf(
                Triple("Casa", MagnetColor.BLUE, MagnetShape.SQUARE),
                Triple("Trabalho", MagnetColor.PURPLE, MagnetShape.DIAMOND),
                Triple("Saúde", MagnetColor.GREEN, MagnetShape.HEART),
                Triple("Contas", MagnetColor.YELLOW, MagnetShape.CIRCLE),
                Triple("Pessoal", MagnetColor.PINK, MagnetShape.FLOWER),
            ).forEachIndexed { position, (name, color, shape) ->
                db.execSQL(
                    "INSERT INTO Category (name, color, shape, position) VALUES (?, ?, ?, ?)",
                    arrayOf<Any>(name, color.name, shape.name, position),
                )
            }
        }
    }
}
