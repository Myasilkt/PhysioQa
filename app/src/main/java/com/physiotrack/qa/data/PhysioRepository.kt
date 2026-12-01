package com.physiotrack.qa.data

import android.content.Context
import androidx.room.Room
import kotlinx.coroutines.flow.Flow

class PhysioRepository(context: Context) {
    private val db = Room.databaseBuilder(context, PhysioDatabase::class.java, "physiotrack_qa.db").build()
    val clients: Flow<List<Client>> = db.clients().observeAll()
    val appointments: Flow<List<Appointment>> = db.appointments().observeAll()
    fun todayAppointments(from: Long, to: Long) = db.appointments().observeRange(from, to)
    fun history(clientId: Long) = db.appointments().history(clientId)
    fun renewals(clientId: Long) = db.renewals().history(clientId)
    suspend fun client(id: Long) = db.clients().get(id)
    suspend fun addClient(c: Client) = db.clients().insert(c)
    suspend fun addAppointment(a: Appointment) = db.appointments().insert(a)
    suspend fun updateAppointment(a: Appointment) = db.appointments().update(a)
    suspend fun updateClient(c: Client) = db.clients().update(c)
    suspend fun complete(a: Appointment, note: String = "") {
        if (a.status != "SCHEDULED") return
        db.appointments().update(a.copy(status = "COMPLETED", sessionNote = note))
        db.clients().get(a.clientId)?.let { c -> db.clients().update(c.copy(sessionsRemaining = (c.sessionsRemaining - 1).coerceAtLeast(0))) }
    }
    suspend fun cancel(a: Appointment) { if (a.status == "SCHEDULED") db.appointments().update(a.copy(status = "CANCELLED")) }
    suspend fun renew(clientId: Long, sessions: Int, amount: Double, start: Long) {
        val c = db.clients().get(clientId) ?: return
        db.renewals().insert(PackageRenewal(clientId = clientId, totalSessions = sessions, advanceQar = amount, startDate = start))
        db.clients().update(c.copy(totalSessions = sessions, sessionsRemaining = c.sessionsRemaining + sessions, advanceQar = c.advanceQar + amount, packageStart = start))
    }
    suspend fun exportSnapshot(): Triple<List<Client>, List<Appointment>, List<PackageRenewal>> {
        val cs = db.clients().observeAll()
        return Triple(emptyList(), db.appointments().scheduled(), emptyList())
    }
    suspend fun allClientsOnce() = db.query("SELECT * FROM clients", null).use { cur ->
        buildList { while (cur.moveToNext()) add(Client(cur.getLong(0), cur.getString(1), cur.getString(2), cur.getString(3), cur.getString(4), cur.getString(5), cur.getInt(6), cur.getInt(7), cur.getDouble(8), cur.getLong(9), cur.getLong(10))) }
    }
    suspend fun allAppointmentsOnce() = db.query("SELECT * FROM appointments", null).use { cur ->
        buildList { while (cur.moveToNext()) add(Appointment(cur.getLong(0), cur.getLong(1), cur.getLong(2), cur.getString(3), cur.getString(4), cur.getLong(5))) }
    }
    suspend fun allRenewalsOnce() = db.query("SELECT * FROM package_renewals", null).use { cur ->
        buildList { while (cur.moveToNext()) add(PackageRenewal(cur.getLong(0), cur.getLong(1), cur.getInt(2), cur.getDouble(3), cur.getLong(4), cur.getLong(5))) }
    }
    suspend fun importSnapshot(cs: List<Client>, aps: List<Appointment>, rs: List<PackageRenewal>) {
        db.clearAllTables()
        cs.forEach { db.clients().insert(it) }
        aps.forEach { db.appointments().insert(it) }
        rs.forEach { db.renewals().insert(it) }
    }
}
