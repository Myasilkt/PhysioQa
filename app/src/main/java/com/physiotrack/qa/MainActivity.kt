package com.physiotrack.qa

import android.Manifest
import android.app.AlarmManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.work.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewModelScope
import com.physiotrack.qa.data.*
import com.physiotrack.qa.notifications.ReminderScheduler
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 11)
        DailySummaryScheduler.schedule(this)
        setContent { MaterialTheme(colorScheme = darkColorScheme(primary = Mint, background = Ink, surface = Panel, onSurface = Color.White)) { val vm: PhysioViewModel = viewModel(factory = PhysioViewModel.Factory(application)); PhysioTrackApp(vm) } }
    }
}

class PhysioViewModel(private val repo: PhysioRepository, private val app: android.app.Application) : ViewModel() {
    val clients = repo.clients.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val appointments = repo.appointments.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    fun addClient(c: Client) = viewModelScope.launch { repo.addClient(c) }
    fun addAppointment(client: Client, at: Long) = viewModelScope.launch {
        val id = repo.addAppointment(Appointment(clientId = client.id, scheduledAt = at))
        ReminderScheduler.schedule(app, id, client.name, client.phone, client.sessionType, at)
    }
    fun complete(a: Appointment, note: String = "") = viewModelScope.launch { ReminderScheduler.cancel(app,a.id); repo.complete(a,note) }
    fun cancel(a: Appointment) = viewModelScope.launch { ReminderScheduler.cancel(app,a.id); repo.cancel(a) }
    fun renew(c: Client, count: Int, amount: Double) = viewModelScope.launch { repo.renew(c.id,count,amount,System.currentTimeMillis()) }
    suspend fun backup() = BackupManager.encode(repo.allClientsOnce(),repo.allAppointmentsOnce(),repo.allRenewalsOnce())
    suspend fun restore(json: String) { val data=BackupManager.decode(json);repo.importSnapshot(data.first,data.second,data.third) }
    class Factory(private val app: android.app.Application) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST") override fun <T: ViewModel> create(modelClass: Class<T>): T = PhysioViewModel(PhysioRepository(app),app) as T
    }
}

private val Ink = Color(0xFF090C12)
private val Panel = Color(0xFF151B24)
private val Mint = Color(0xFF7CE0C3)
private val Amber = Color(0xFFFFC46B)
private val Muted = Color(0xFF9AA6B5)

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun PhysioTrackApp(vm: PhysioViewModel) {
    var tab by remember { mutableStateOf("Today") }
    val clients by vm.clients.collectAsState()
    val appointments by vm.appointments.collectAsState()
    val context = LocalContext.current
    var showClient by remember { mutableStateOf(false) }
    var showBooking by remember { mutableStateOf(false) }
    var renewTarget by remember { mutableStateOf<Client?>(null) }
    var selectedClient by remember { mutableStateOf<Client?>(null) }
    var waTarget by remember { mutableStateOf<Pair<Client, Appointment>?>(null) }
    val scope = rememberCoroutineScope()
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch { runCatching { context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { vm.restore(it.readText()) } }.onFailure { android.widget.Toast.makeText(context,"Import failed: ${it.message}",android.widget.Toast.LENGTH_LONG).show() } }
    }
    Scaffold(containerColor = Ink, bottomBar = {
        NavigationBar(containerColor = Panel, contentColor = Mint) {
            listOf("Today" to Icons.Default.Today, "Clients" to Icons.Default.People, "Schedule" to Icons.Default.CalendarMonth, "Settings" to Icons.Default.Settings).forEach { (name,icon) ->
                NavigationBarItem(selected = tab==name, onClick={tab=name}, icon={Icon(icon,null)}, label={Text(name)}, colors=NavigationBarItemDefaults.colors(selectedIconColor=Mint,selectedTextColor=Mint,indicatorColor=Color(0xFF263B3A),unselectedIconColor=Muted,unselectedTextColor=Muted))
            }
        }
    }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(horizontal=16.dp)) {
            Row(Modifier.fillMaxWidth().padding(top=12.dp,bottom=12.dp), verticalAlignment=Alignment.CenterVertically) {
                Image(painterResource(R.drawable.physio_logo), contentDescription="FIT-T The Physio logo", modifier=Modifier.size(76.dp,48.dp))
                Spacer(Modifier.width(10.dp)); Column { Text("PHYSIOTRACK QA",color=Color.White,fontWeight=FontWeight.Bold);Text("THAHA · CLINIC MANAGER",color=Muted,style=MaterialTheme.typography.labelSmall) }
            }
            when(tab) {
                "Today" -> TodayScreen(clients,appointments, onComplete={vm.complete(it)},onCancel={vm.cancel(it)}, onWhatsApp={c,a -> waTarget=c to a}, onNavigate={c -> runCatching { context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(if(c.location.startsWith("http")) c.location else "https://www.google.com/maps/search/?api=1&query="+Uri.encode(c.location)))) } })
                "Clients" -> ClientsScreen(clients, onAdd={showClient=true}, onRenew={renewTarget=it}, onDetail={selectedClient=it})
                "Schedule" -> ScheduleScreen(clients,appointments,onAdd={showBooking=true},onComplete={vm.complete(it)},onCancel={vm.cancel(it)},onWhatsApp={c,a->waTarget=c to a})
                else -> SettingsScreen(onExport={scope.launch { runCatching { val json=vm.backup(); val send=Intent(Intent.ACTION_SEND).apply { type="application/json";putExtra(Intent.EXTRA_TEXT,json);putExtra(Intent.EXTRA_SUBJECT,"PhysioTrack QA backup") };context.startActivity(Intent.createChooser(send,"Share backup")) } } },onImport={importLauncher.launch(arrayOf("application/json","text/plain"))},onExactAlarm={ if(Build.VERSION.SDK_INT>=31) runCatching { context.startActivity(Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)) } })
            }
        }
    }
    if(showClient) ClientDialog(onDismiss={showClient=false},onSave={vm.addClient(it);showClient=false})
    if(showBooking) BookingDialog(clients,onDismiss={showBooking=false},onSave={c,t->vm.addAppointment(c,t);showBooking=false})
    renewTarget?.let { c -> RenewDialog(c,onDismiss={renewTarget=null},onSave={n,amount->vm.renew(c,n,amount);renewTarget=null}) }
    selectedClient?.let { c -> ClientDetailDialog(c,appointments,onDismiss={selectedClient=null}) }
    waTarget?.let { target -> WhatsAppLanguageDialog(onDismiss={waTarget=null}, onChoose={arabic -> openWhatsApp(context,target.first,target.second,arabic);waTarget=null}) }
}

@Composable private fun TodayScreen(clients: List<Client>, appointments: List<Appointment>, onComplete:(Appointment)->Unit,onCancel:(Appointment)->Unit,onWhatsApp:(Client,Appointment)->Unit,onNavigate:(Client)->Unit) {
    val now=LocalTime.now(); val greeting=when(now.hour){in 4..11->"Good morning";in 12..16->"Good afternoon";else->"Good evening"}
    val start=LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();val end=LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val today=appointments.filter { it.scheduledAt>=start && it.scheduledAt<end && it.status=="SCHEDULED" }.sortedBy { it.scheduledAt }
    val phys=today.count { ap->clients.firstOrNull{it.id==ap.clientId}?.sessionType=="PHYSIOTHERAPY" };val strength=today.size-phys
    Column {
        Card(colors=CardDefaults.cardColors(containerColor=Panel),shape=RoundedCornerShape(22.dp),modifier=Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp)) { Text("$greeting, Thaha",color=Color.White,style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold);Spacer(Modifier.height(6.dp));Text(if(today.isEmpty()) "You have 0 sessions scheduled today." else "You have ${today.size} sessions today ($phys Physio, $strength Strengthening).",color=Muted);Spacer(Modifier.height(12.dp));Row(verticalAlignment=Alignment.CenterVertically){Text("${today.size}",color=Mint,style=MaterialTheme.typography.displaySmall,fontWeight=FontWeight.Bold);Spacer(Modifier.width(8.dp));Text("SESSIONS TODAY",color=Muted,style=MaterialTheme.typography.labelMedium)} }
        }
        Spacer(Modifier.height(18.dp));SectionTitle("Today's appointments")
        if(today.isEmpty()) EmptyState("No sessions scheduled", "Add an appointment from the Schedule tab.")
        LazyColumn(verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(bottom=18.dp)) {
            items(today,key={it.id}) { a -> val c=clients.firstOrNull{it.id==a.clientId}; if(c!=null) AppointmentCard(c,a,onComplete,onCancel,{onWhatsApp(c,a)},onNavigate) }
        }
    }
}

@Composable private fun AppointmentCard(c:Client,a:Appointment,onComplete:(Appointment)->Unit,onCancel:(Appointment)->Unit,onWhatsApp:()->Unit,onNavigate:(Client)->Unit) {
    Card(colors=CardDefaults.cardColors(containerColor=Panel),shape=RoundedCornerShape(18.dp),modifier=Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(SimpleDateFormat("h:mm a",Locale.getDefault()).format(Date(a.scheduledAt)),color=Mint,fontWeight=FontWeight.Bold);Text(c.name,color=Color.White,style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.SemiBold);Text(c.phone,color=Muted,style=MaterialTheme.typography.bodySmall) };Badge(c.sessionType.replace("PHYSIOTHERAPY","PHYSIO").replace("STRENGTHENING","STRENGTH"),Mint) }
            Spacer(Modifier.height(10.dp));Row(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) { Badge(c.visitType.replace("HOME_VISIT","HOME VISIT"),Color(0xFF9FC6FF));Badge("Advance · QAR ${"%.0f".format(c.advanceQar)}",Color(0xFFD4B1FF));Badge("${c.sessionsRemaining} left",if(c.sessionsRemaining<=1) Amber else Mint) }
            if(c.visitType=="HOME_VISIT" && c.location.isNotBlank()) TextButton(onClick={onNavigate(c)}) { Icon(Icons.Default.Navigation,null);Text("Navigate") }
            Spacer(Modifier.height(8.dp));Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) { Button(onClick={onComplete(a)},modifier=Modifier.weight(1f),colors=ButtonDefaults.buttonColors(containerColor=Mint,contentColor=Ink),contentPadding=PaddingValues(horizontal=8.dp)){Text("Complete")};OutlinedButton(onClick={onCancel(a)},modifier=Modifier.weight(1f),contentPadding=PaddingValues(horizontal=6.dp)){Text("Cancel / Postpone")};IconButton(onClick=onWhatsApp){Icon(Icons.Default.Chat,color=Mint)} }
        }
    }
}

@Composable private fun ClientsScreen(clients:List<Client>,onAdd:()->Unit,onRenew:(Client)->Unit,onDetail:(Client)->Unit) {
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){SectionTitle("Clients");Spacer(Modifier.weight(1f));Button(onClick=onAdd,colors=ButtonDefaults.buttonColors(containerColor=Mint,contentColor=Ink)){Icon(Icons.Default.Add,null);Text("Add")}}
    if(clients.isEmpty()) EmptyState("No clients yet","Add your first client and advance package.")
    LazyColumn(verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(bottom=20.dp)) { items(clients,key={it.id}) { c -> Card(colors=CardDefaults.cardColors(containerColor=Panel),shape=RoundedCornerShape(16.dp),modifier=Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp)) { Text(c.name,color=Color.White,fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleMedium);Text(c.phone,color=Muted);Spacer(Modifier.height(8.dp));Row(verticalAlignment=Alignment.CenterVertically){Text("${c.sessionsRemaining}/${c.totalSessions} sessions",color=if(c.sessionsRemaining<=1) Amber else Mint);Spacer(Modifier.weight(1f));Text("QAR ${"%.2f".format(c.advanceQar)} advance",color=Muted)};Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){TextButton(onClick={onDetail(c)}){Text("History")};TextButton(onClick={onRenew(c)}){Text("Add package / advance")}} } } } }
}

@Composable private fun ScheduleScreen(clients:List<Client>,appointments:List<Appointment>,onAdd:()->Unit,onComplete:(Appointment)->Unit,onCancel:(Appointment)->Unit,onWhatsApp:(Client,Appointment)->Unit) {
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){SectionTitle("Schedule");Spacer(Modifier.weight(1f));Button(onClick=onAdd,colors=ButtonDefaults.buttonColors(containerColor=Mint,contentColor=Ink)){Icon(Icons.Default.Add,null);Text("Book")}}
    val sorted=appointments.sortedByDescending{it.scheduledAt}
    if(sorted.isEmpty()) EmptyState("No appointments","Create an appointment for a client.")
    LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp),contentPadding=PaddingValues(bottom=20.dp)){items(sorted,key={it.id}){a->val c=clients.firstOrNull{it.id==a.clientId};if(c!=null) Card(colors=CardDefaults.cardColors(containerColor=Panel)){Column(Modifier.padding(12.dp)){Row(verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text(c.name,color=Color.White,fontWeight=FontWeight.Bold);Text(SimpleDateFormat("EEE, d MMM · h:mm a",Locale.getDefault()).format(Date(a.scheduledAt)),color=Muted)};Badge(a.status,if(a.status=="COMPLETED")Mint else if(a.status=="CANCELLED")Muted else Amber)};if(a.status=="SCHEDULED")Row{TextButton(onClick={onComplete(a)}){Text("Complete")};TextButton(onClick={onCancel(a)}){Text("Cancel / Postpone")};TextButton(onClick={onWhatsApp(c,a)}){Text("WhatsApp")}}}}} }
}

@Composable private fun SettingsScreen(onExport:()->Unit,onImport:()->Unit,onExactAlarm:()->Unit) {
    SectionTitle("Settings & backup")
    Card(colors=CardDefaults.cardColors(containerColor=Panel),shape=RoundedCornerShape(18.dp)){Column(Modifier.padding(16.dp)){Text("Your data stays on this device",color=Color.White,fontWeight=FontWeight.Bold);Text("Export a JSON backup to share it through WhatsApp, Drive or another app. Import replaces the current local database.",color=Muted);Spacer(Modifier.height(12.dp));Button(onClick=onExport,modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=Mint,contentColor=Ink)){Icon(Icons.Default.Share,null);Text("Export JSON backup")};OutlinedButton(onClick=onImport,modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.FileOpen,null);Text("Import JSON backup")}}}
    Spacer(Modifier.height(12.dp));Card(colors=CardDefaults.cardColors(containerColor=Panel)){Column(Modifier.padding(16.dp)){Text("Appointment reminders",color=Color.White,fontWeight=FontWeight.Bold);Text("Allow exact alarms in Android settings for the most accurate 15-minute reminders. If unavailable, the app uses an inexact fallback.",color=Muted);TextButton(onClick=onExactAlarm){Text("Open exact alarm permission")}}}
    Spacer(Modifier.height(12.dp));Text("PhysioTrack QA · Version 1.0.0",color=Muted)
}

@Composable private fun ClientDialog(onDismiss:()->Unit,onSave:(Client)->Unit) {
    var name by remember{mutableStateOf("")};var phone by remember{mutableStateOf("")};var type by remember{mutableStateOf("PHYSIOTHERAPY")};var visit by remember{mutableStateOf("CLINIC")};var location by remember{mutableStateOf("")};var count by remember{mutableStateOf("10")};var amount by remember{mutableStateOf("")}
    AlertDialog(onDismissRequest=onDismiss, title={Text("New client")}, text={Column(verticalArrangement=Arrangement.spacedBy(7.dp),modifier=Modifier.heightIn(max=480.dp)){Field("Full name",name,{name=it});Field("Phone (Qatar number)",phone,{phone=it},KeyboardType.Phone);Text("Session type");Choice(type,listOf("PHYSIOTHERAPY","STRENGTHENING")){type=it};Text("Visit type");Choice(visit,listOf("CLINIC","HOME_VISIT")){visit=it};if(visit=="HOME_VISIT")Field("Maps link / area (optional)",location,{location=it});Field("Package sessions",count,{count=it},KeyboardType.Number);Field("Advance paid (QAR)",amount,{amount=it},KeyboardType.Decimal)}},confirmButton={TextButton(enabled=name.isNotBlank()&&phone.isNotBlank()&&(count.toIntOrNull()?:0)>0&&(amount.toDoubleOrNull()?:-1.0)>=0,onClick={val digits=phone.filter{it.isDigit()};onSave(Client(name=name.trim(),phone=if(digits.startsWith("974"))digits else "974$digits",sessionType=type,visitType=visit,location=location,totalSessions=count.toInt(),sessionsRemaining=count.toInt(),advanceQar=amount.toDouble(),packageStart=System.currentTimeMillis()))}){Text("Save client")} },dismissButton={TextButton(onClick=onDismiss){Text("Cancel")}})
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun BookingDialog(clients:List<Client>,onDismiss:()->Unit,onSave:(Client,Long)->Unit) {
    var clientId by remember{mutableStateOf(clients.firstOrNull()?.id?:0L)};var date by remember{mutableStateOf(LocalDate.now().toString())};var time by remember{mutableStateOf("09:00")};var error by remember{mutableStateOf("")}
    AlertDialog(onDismissRequest=onDismiss,title={Text("Book appointment")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){if(clients.isEmpty())Text("Add a client first.") else {Text("Client");var expanded by remember{mutableStateOf(false)};ExposedDropdownMenuBox(expanded=expanded,onExpandedChange={expanded=it}){OutlinedTextField(value=clients.firstOrNull{it.id==clientId}?.name?:"Select",onValueChange={},readOnly=true,trailingIcon={ExposedDropdownMenuDefaults.TrailingIcon(expanded)},modifier=Modifier.menuAnchor().fillMaxWidth());ExposedDropdownMenu(expanded=expanded,onDismissRequest={expanded=false}){clients.forEach{DropdownMenuItem(text={Text(it.name)},onClick={clientId=it.id;expanded=false})}}};Field("Date (YYYY-MM-DD)",date,{date=it});Field("Time (24-hour HH:MM)",time,{time=it});if(error.isNotBlank())Text(error,color=Color.Red)}}},confirmButton={TextButton(enabled=clients.isNotEmpty(),onClick={try { val dt=LocalDateTime.parse("$date $time",DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")); val c=clients.first{it.id==clientId}; onSave(c,dt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()) } catch (_: Exception) { error="Enter a valid date and time." }}){Text("Save appointment")}},dismissButton={TextButton(onClick=onDismiss){Text("Cancel")}})
}

@Composable private fun RenewDialog(c:Client,onDismiss:()->Unit,onSave:(Int,Double)->Unit){var sessions by remember{mutableStateOf("10")};var amount by remember{mutableStateOf("")};AlertDialog(onDismissRequest=onDismiss,title={Text("New advance package")},text={Column{Text("${c.name} · currently ${c.sessionsRemaining} sessions remaining");Field("Additional sessions",sessions,{sessions=it},KeyboardType.Number);Field("Additional advance (QAR)",amount,{amount=it},KeyboardType.Decimal)}},confirmButton={TextButton(enabled=(sessions.toIntOrNull()?:0)>0&&(amount.toDoubleOrNull()?:-1.0)>=0,onClick={onSave(sessions.toInt(),amount.toDouble())}){Text("Add package")}},dismissButton={TextButton(onClick=onDismiss){Text("Cancel")}})}

@Composable private fun ClientDetailDialog(c:Client,appointments:List<Appointment>,onDismiss:()->Unit){val history=appointments.filter{it.clientId==c.id}.sortedByDescending{it.scheduledAt};AlertDialog(onDismissRequest=onDismiss,title={Text(c.name)},text={Column(Modifier.heightIn(max=440.dp)){Text("${c.sessionsRemaining} sessions remaining · QAR ${c.advanceQar} advance",color=Mint);Text("Package started ${SimpleDateFormat("d MMM yyyy",Locale.getDefault()).format(Date(c.packageStart))}",color=Muted);Spacer(Modifier.height(12.dp));Text("Appointment history",fontWeight=FontWeight.Bold);history.forEach{Text("${SimpleDateFormat("d MMM yyyy, h:mm a",Locale.getDefault()).format(Date(it.scheduledAt))} · ${it.status}",color=if(it.status=="COMPLETED")Mint else Muted);if(it.sessionNote.isNotBlank())Text(it.sessionNote,color=Muted)}}},confirmButton={TextButton(onClick=onDismiss){Text("Close")}})}

@Composable private fun Field(label:String,value:String,onChange:(String)->Unit,type:KeyboardType=KeyboardType.Text){OutlinedTextField(value=value,onValueChange=onChange,label={Text(label)},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=type),modifier=Modifier.fillMaxWidth())}
@Composable private fun Choice(value:String,options:List<String>,onSelect:(String)->Unit){var expanded by remember{mutableStateOf(false)};Box{OutlinedButton(onClick={expanded=true},modifier=Modifier.fillMaxWidth()){Text(value)};DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}){options.forEach{DropdownMenuItem(text={Text(it)},onClick={onSelect(it);expanded=false})}}}}
@Composable private fun Badge(text:String,color:Color){Surface(color=color.copy(alpha=.14f),shape=RoundedCornerShape(50)){Text(text,color=color,style=MaterialTheme.typography.labelSmall,fontWeight=FontWeight.SemiBold,modifier=Modifier.padding(horizontal=9.dp,vertical=5.dp))}}
@Composable private fun SectionTitle(text:String){Text(text,color=Color.White,style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold,modifier=Modifier.padding(vertical=10.dp))}
@Composable private fun EmptyState(title:String,subtitle:String){Column(Modifier.fillMaxWidth().padding(vertical=38.dp),horizontalAlignment=Alignment.CenterHorizontally){Icon(Icons.Default.EventAvailable,null,tint=Muted,modifier=Modifier.size(36.dp));Spacer(Modifier.height(8.dp));Text(title,color=Color.White,fontWeight=FontWeight.Bold);Text(subtitle,color=Muted)}}
private fun openWhatsApp(context:android.content.Context,c:Client,a:Appointment,arabic:Boolean=false){val time=SimpleDateFormat("h:mm a",Locale.getDefault()).format(Date(a.scheduledAt));val url=ReminderScheduler.waLink(c.phone,c.name,c.sessionType.lowercase().replaceFirstChar{it.uppercase()},time,c.sessionsRemaining,arabic);runCatching{context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url))) } }

@Composable private fun WhatsAppLanguageDialog(onDismiss:()->Unit,onChoose:(Boolean)->Unit){
    AlertDialog(onDismissRequest=onDismiss,title={Text("WhatsApp reminder")},text={Text("Choose the message language. The advance-renewal reminder is used automatically when one or fewer sessions remain.")},confirmButton={Row{TextButton(onClick={onChoose(false)}){Text("English")};TextButton(onClick={onChoose(true)}){Text("العربية")}}},dismissButton={TextButton(onClick=onDismiss){Text("Cancel")}})
}
