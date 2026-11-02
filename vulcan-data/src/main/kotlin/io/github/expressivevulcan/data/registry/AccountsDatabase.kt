package io.github.expressivevulcan.data.registry

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface RegistryDao {

    @Query("SELECT * FROM stored_account ORDER BY position")
    fun observeAll(): Flow<List<StoredAccount>>

    @Query("SELECT * FROM stored_account ORDER BY position")
    suspend fun all(): List<StoredAccount>

    @Query("SELECT * FROM stored_account WHERE id = :id")
    suspend fun byId(id: String): StoredAccount?

    @Upsert
    suspend fun upsert(account: StoredAccount)

    @Query("DELETE FROM stored_account WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT accountId FROM active_account WHERE slot = 0")
    fun observeActiveId(): Flow<String?>

    @Query("SELECT accountId FROM active_account WHERE slot = 0")
    suspend fun activeId(): String?

    @Upsert
    suspend fun setActiveRow(row: ActiveAccountRow)

    suspend fun setActive(id: String) = setActiveRow(ActiveAccountRow(accountId = id))

    @Query("DELETE FROM active_account")
    suspend fun clearActive()

    @Query(
        "UPDATE stored_account SET loginId = :loginId, pupilName = :pupilName, " +
            "classDisplay = :classDisplay, isParent = :isParent WHERE id = :id",
    )
    suspend fun updateDetails(id: String, loginId: Int?, pupilName: String, classDisplay: String?, isParent: Boolean?)

    @Query("UPDATE stored_account SET picturePath = :path WHERE id = :id")
    suspend fun updatePicture(id: String, path: String?)

    @Query("SELECT COUNT(*) FROM stored_account WHERE keyAlias = :alias")
    suspend fun countUsingAlias(alias: String): Int
}

@Database(entities = [StoredAccount::class, ActiveAccountRow::class], version = 1)
abstract class AccountsDatabase : RoomDatabase() {

    abstract fun registryDao(): RegistryDao

    companion object {
        fun create(context: Context, name: String = "accounts.db"): AccountsDatabase =
            Room.databaseBuilder(context, AccountsDatabase::class.java, name).build()
    }
}
