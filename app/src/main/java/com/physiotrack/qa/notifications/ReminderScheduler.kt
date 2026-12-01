package com.physiotrack.qa.notifications

import android.app.*
import android.content.*
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import com.physiotrack.qa.MainActivity
import com.physiotrack.qa.R
import java.net.URLEncoder
import java.util.Locale

object ReminderScheduler {
    const val CHANNEL = "appointment_reminders"
    fun schedule(context: Context, appointmentId: Long, clientName: String, phone: String, sessionType: String, at: Long) {
        val trigger = at - 15 * 60 * 1000L
        if (trigger <= System.currentTimeMillis()) return
        val intent = Intent(context, AppointmentAlarmReceiver::class.java).apply {
            putExtra("appointmentId", appointmentId); putExtra("clientName", clientName); putExtra("phone", phone); putExtra("sessionType", sessionType); putExtra("at", at)
        }
        val pi = PendingIntent.getBroadcast(context, appointmentId.toInt(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val am = context.getSystemService(AlarmManager::class.java)
        if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
        } else am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
    }
    fun cancel(context: Context, id: Long) {
        val pi = PendingIntent.getBroadcast(context, id.toInt(), Intent(context, AppointmentAlarmReceiver::class.java), PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
        pi?.let { context.getSystemService(AlarmManager::class.java).cancel(it); it.cancel() }
    }
    fun waLink(phone: String, name: String, session: String, time: String, remaining: Int, arabic: Boolean = false): String {
        val clean = phone.filter { it.isDigit() }.let { if (it.startsWith("974")) it else "974$it" }
        val msg = if (remaining <= 1) {
            if (arabic) "مرحباً $name، نود تذكيرك بأن رصيد جلساتك المتبقي هو $remaining. يرجى التواصل معنا لتجديد الباقة."
            else "Hi $name, you have $remaining session remaining. Please contact us to renew your advance package."
        } else if (arabic) "مرحباً $name، تذكير بموعد جلسة $session اليوم الساعة $time. نراكم قريباً!"
        else "Hi $name, reminder for your $session session today at $time. See you soon!"
        return "https://wa.me/$clean?text=" + URLEncoder.encode(msg, "UTF-8")
    }
}

class AppointmentAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val name = intent.getStringExtra("clientName") ?: "Client"
        val phone = intent.getStringExtra("phone") ?: ""
        val session = intent.getStringExtra("sessionType") ?: "Physiotherapy"
        val at = intent.getLongExtra("at", System.currentTimeMillis())
        val id = intent.getLongExtra("appointmentId", 0L)
        val time = java.text.SimpleDateFormat("h:mm a", Locale.getDefault()).format(java.util.Date(at))
        val action = Intent(context, NotificationActionReceiver::class.java).apply { putExtra("phone", phone); putExtra("name", name); putExtra("session", session); putExtra("time", time) }
        val actionPi = PendingIntent.getBroadcast(context, id.toInt() + 100000, action, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(NotificationChannel(CHANNEL, "Appointment reminders", NotificationManager.IMPORTANCE_HIGH))
        val n = NotificationCompat.Builder(context, CHANNEL).setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Session in 15 minutes").setContentText("$name · $session").setPriority(NotificationCompat.PRIORITY_HIGH).addAction(0, "Send WhatsApp", actionPi).setAutoCancel(true).build()
        manager.notify(id.toInt(), n)
    }
}
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val url = ReminderScheduler.waLink(intent.getStringExtra("phone") ?: "", intent.getStringExtra("name") ?: "", intent.getStringExtra("session") ?: "Physiotherapy", intent.getStringExtra("time") ?: "", 2)
        val open = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(open) }
    }
}
class BootReceiver : BroadcastReceiver() { override fun onReceive(context: Context, intent: Intent) { /* App reschedules alarms when appointments are loaded. */ } }

class DailySummaryWorker(context: Context, params: androidx.work.WorkerParameters) : androidx.work.CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        return try {
            val db = androidx.room.Room.databaseBuilder(applicationContext, com.physiotrack.qa.data.PhysioDatabase::class.java, "physiotrack_qa.db").build()
            val start = java.time.LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
            val end = java.time.LocalDate.now().plusDays(1).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
            val count = db.query("SELECT COUNT(*) FROM appointments WHERE status='SCHEDULED' AND scheduledAt>=? AND scheduledAt<?", arrayOf(start,end)).use { if(it.moveToFirst()) it.getInt(0) else 0 }
            val manager=applicationContext.getSystemService(NotificationManager::class.java)
            if(Build.VERSION.SDK_INT>=26) manager.createNotificationChannel(NotificationChannel("daily_summary","Daily schedule summary",NotificationManager.IMPORTANCE_DEFAULT))
            val notification=NotificationCompat.Builder(applicationContext,"daily_summary").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Good morning, Thaha!").setContentText("You have $count sessions today.").setAutoCancel(true).build()
            manager.notify(8001,notification); db.close(); Result.success()
        } catch (_: Exception) { Result.retry() }
    }
}
object DailySummaryScheduler {
    fun schedule(context: Context) {
        val now=java.time.ZonedDateTime.now(); val next=now.toLocalDate().plusDays(if(now.hour>=8) 1 else 0).atTime(8,0).atZone(java.time.ZoneId.systemDefault())
        val delay=java.time.Duration.between(now,next).toMillis().coerceAtLeast(0)
        val request=androidx.work.PeriodicWorkRequestBuilder<DailySummaryWorker>(24,java.util.concurrent.TimeUnit.HOURS).setInitialDelay(delay,java.util.concurrent.TimeUnit.MILLISECONDS).build()
        androidx.work.WorkManager.getInstance(context).enqueueUniquePeriodicWork("physiotrack_daily_summary",androidx.work.ExistingPeriodicWorkPolicy.UPDATE,request)
    }
}
