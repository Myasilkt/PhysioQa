package com.physiotrack.qa.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "clients")
data class Client(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String,
    val sessionType: String,
    val visitType: String,
    val location: String = "",
    val totalSessions: Int,
    val sessionsRemaining: Int,
    val advanceQar: Double,
    val packageStart: Long,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "appointments", foreignKeys = [ForeignKey(entity = Client::class, parentColumns = ["id"], childColumns = ["clientId"], onDelete = ForeignKey.CASCADE)], indices = [Index("clientId")])
data class Appointment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val clientId: Long,
    val scheduledAt: Long,
    val status: String = "SCHEDULED",
    val sessionNote: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "package_renewals", indices = [Index("clientId")])
data class PackageRenewal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val clientId: Long,
    val totalSessions: Int,
    val advanceQar: Double,
    val startDate: Long,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao interface ClientDao {
    @Query("SELECT * FROM clients ORDER BY name COLLATE NOCASE") fun observeAll(): Flow<List<Client>>
    @Query("SELECT * FROM clients WHERE id=:id") suspend fun get(id: Long): Client?
    @Insert suspend fun insert(client: Client): Long
    @Update suspend fun update(client: Client)
    @Delete suspend fun delete(client: Client)
}
@Dao interface AppointmentDao {
    @Query("SELECT * FROM appointments ORDER BY scheduledAt") fun observeAll(): Flow<List<Appointment>>
    @Query("SELECT * FROM appointments WHERE id=:id") suspend fun get(id: Long): Appointment?
    @Query("SELECT * FROM appointments WHERE scheduledAt BETWEEN :from AND :to ORDER BY scheduledAt") fun observeRange(from: Long, to: Long): Flow<List<Appointment>>
    @Query("SELECT * FROM appointments WHERE status='SCHEDULED' ORDER BY scheduledAt") suspend fun scheduled(): List<Appointment>
    @Insert suspend fun insert(item: Appointment): Long
    @Update suspend fun update(item: Appointment)
    @Query("SELECT * FROM appointments WHERE clientId=:clientId ORDER BY scheduledAt DESC") fun history(clientId: Long): Flow<List<Appointment>>
}
@Dao interface RenewalDao {
    @Query("SELECT * FROM package_renewals WHERE clientId=:id ORDER BY startDate DESC") fun history(id: Long): Flow<List<PackageRenewal>>
    @Insert suspend fun insert(item: PackageRenewal)
}
@Database(entities = [Client::class, Appointment::class, PackageRenewal::class], version = 1, exportSchema = true)
abstract class PhysioDatabase : RoomDatabase() {
    abstract fun clients(): ClientDao
    abstract fun appointments(): AppointmentDao
    abstract fun renewals(): RenewalDao
}
