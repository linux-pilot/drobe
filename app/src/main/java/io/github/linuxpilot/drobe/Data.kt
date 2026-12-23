package io.github.linuxpilot.drobe

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.io.File

enum class Category { TOP, BOTTOM, SHOES }

@Entity
data class Item(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val photoPath: String,
    val category: Category,
    val colorArgb: Int,
    val createdAt: Long = System.currentTimeMillis(),
    /** Color name typed by the user; null means the name follows from [colorArgb]. */
    val customName: String? = null,
) {
    val colorLabel get() = customName ?: colorName(colorArgb)
}

@Entity
data class Outfit(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val topId: Long,
    val bottomId: Long,
    val shoesId: Long?,
    val saved: Boolean = true,
)

/** One log per day: [date] is the epoch day and unique, so a second "Wear this" replaces it. */
@Entity(indices = [Index(value = ["date"], unique = true)])
data class WearLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val topId: Long,
    val bottomId: Long,
    val shoesId: Long?,
    val date: Long,
)

@Dao
interface DrobeDao {
    @Query("SELECT * FROM Item ORDER BY createdAt DESC")
    fun items(): Flow<List<Item>>

    @Query("SELECT * FROM Item WHERE id = :id")
    suspend fun item(id: Long): Item?

    @Insert
    suspend fun insert(item: Item): Long

    @Update
    suspend fun update(item: Item)

    @Delete
    suspend fun deleteRow(item: Item)

    @Query("DELETE FROM Outfit WHERE topId = :id OR bottomId = :id OR shoesId = :id")
    suspend fun deleteOutfitsWith(id: Long)

    /** Removes the item and every outfit using it. Wear history is kept on purpose. */
    @Transaction
    suspend fun delete(item: Item) {
        deleteOutfitsWith(item.id)
        deleteRow(item)
    }

    @Query("SELECT * FROM Outfit WHERE saved = 1 ORDER BY id DESC")
    fun outfits(): Flow<List<Outfit>>

    @Insert
    suspend fun insert(outfit: Outfit)

    @Query("SELECT * FROM WearLog ORDER BY date DESC")
    fun wearLogs(): Flow<List<WearLog>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: WearLog)
}

@Database(entities = [Item::class, Outfit::class, WearLog::class], version = 2, autoMigrations = [AutoMigration(from = 1, to = 2)])
abstract class DrobeDb : RoomDatabase() {
    abstract fun dao(): DrobeDao

    companion object {
        @Volatile private var instance: DrobeDb? = null

        fun dao(context: Context): DrobeDao = (instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, DrobeDb::class.java, "drobe.db")
                .build().also { instance = it }
        }).dao()
    }
}

/** Deletes the photo file after the rows are gone, so a failed DB delete never orphans a row without its photo. */
suspend fun deleteItem(context: Context, item: Item) {
    DrobeDb.dao(context).delete(item)
    File(item.photoPath).delete()
}

/** Deletes photos of pieces that were never saved (app closed mid-add). Only day-old ones: an open add screen may still use a newer file. */
suspend fun deleteUnusedPhotos(context: Context) {
    val dayAgo = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
    val files = photoDir(context).listFiles { f -> f.lastModified() < dayAgo }.orEmpty()
    val used = DrobeDb.dao(context).items().first().map { File(it.photoPath).name }.toSet()
    files.filter { it.name !in used }.forEach { it.delete() }
}
