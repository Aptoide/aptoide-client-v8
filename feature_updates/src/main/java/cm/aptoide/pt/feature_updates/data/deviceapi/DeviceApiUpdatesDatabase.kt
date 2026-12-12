package cm.aptoide.pt.feature_updates.data.deviceapi

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

/**
 * The updates the new services answered, in a file of their own: the one v7's are kept in
 * is opened by every build at every start, whichever backend is read, and stays as it is.
 */
@Database(version = 1, entities = [DeviceApiAppUpdateData::class])
abstract class DeviceApiUpdatesDatabase : RoomDatabase() {
  abstract fun appUpdateDao(): DeviceApiAppUpdateDao

  companion object {
    const val FILE_NAME = "device_api_updates.db"
  }
}

/** An update of [packageName], kept as the app the service sent ([data], its JSON). */
@Entity(tableName = "DeviceApiAppUpdate")
data class DeviceApiAppUpdateData(
  @PrimaryKey val packageName: String,
  val data: String,
)

@Dao
interface DeviceApiAppUpdateDao {

  @Query("SELECT * from DeviceApiAppUpdate")
  fun getAll(): Flow<List<DeviceApiAppUpdateData>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun save(data: List<DeviceApiAppUpdateData>)

  @Query("DELETE FROM DeviceApiAppUpdate WHERE packageName IN (:packageNames)")
  suspend fun remove(packageNames: List<String>)
}
