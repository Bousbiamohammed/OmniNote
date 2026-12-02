package com.example.alarms

import android.Manifest
import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.DateFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class AlarmsViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = AlarmDatabase.get(app).dao()
    val alarms: StateFlow<List<AlarmEntity>> =
        dao.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun save(a: AlarmEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val id = dao.upsert(a)
            AlarmScheduler.schedule(getApplication(), a.copy(id = if (a.id == 0L) id else a.id))
        }
    }

    fun setEnabled(a: AlarmEntity, enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.setEnabled(a.id, enabled)
            AlarmScheduler.schedule(getApplication(), a.copy(enabled = enabled))
        }
    }

    fun delete(a: AlarmEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            AlarmScheduler.cancel(getApplication(), a.id)
            dao.delete(a.id)
        }
    }
}

private val DAY_BITS = listOf(
    Calendar.MONDAY to AlarmTime.MON, Calendar.TUESDAY to AlarmTime.TUE, Calendar.WEDNESDAY to AlarmTime.WED,
    Calendar.THURSDAY to AlarmTime.THU, Calendar.FRIDAY to AlarmTime.FRI, Calendar.SATURDAY to AlarmTime.SAT,
    Calendar.SUNDAY to AlarmTime.SUN
)

private fun dayName(calendarDay: Int): String = DateFormatSymbols.getInstance().shortWeekdays[calendarDay]

private fun repeatLabel(mask: Int): String = when (mask) {
    0 -> tr("Once")
    AlarmTime.EVERY_DAY -> tr("Every day")
    AlarmTime.WEEKDAYS -> tr("Weekdays")
    AlarmTime.WEEKENDS -> tr("Weekends")
    else -> DAY_BITS.filter { (mask and it.second) != 0 }.joinToString(", ") { dayName(it.first) }
}

private fun timeText(hour: Int, minute: Int, is24: Boolean): String {
    val c = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, minute) }
    return SimpleDateFormat(if (is24) "HH:mm" else "h:mm a", Locale.getDefault()).format(Date(c.timeInMillis))
}

private fun dayKey(ms: Long): Long {
    val c = Calendar.getInstance(); c.timeInMillis = ms
    c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
    return c.timeInMillis
}

private fun dayLabel(key: Long, todayKey: Long): String {
    val diffDays = ((key - todayKey) / (24L * 3600 * 1000)).toInt()
    return when (diffDays) {
        0 -> tr("Today")
        1 -> tr("Tomorrow")
        else -> SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(Date(key))
    }
}

private val FILTERS = listOf("All") + AlarmCategory.ALL
private val EMOJIS = listOf("\u23F0", "\uD83D\uDC8A", "\uD83D\uDCDA", "\uD83D\uDED2", "\uD83C\uDFC3", "\u2615", "\uD83D\uDCDE", "\uD83C\uDF19")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmsScreen(onBack: () -> Unit, vm: AlarmsViewModel = viewModel()) {
    val context = LocalContext.current
    val alarms by vm.alarms.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf("All") }
    var editing by remember { mutableStateOf<AlarmEntity?>(null) }
    var creating by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) refresh++ }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }
    val notificationsOk = remember(refresh) { AlarmScheduler.notificationsAllowed(context) }
    val exactOk = remember(refresh) { AlarmScheduler.canScheduleExact(context) }
    val is24 = remember { android.text.format.DateFormat.is24HourFormat(context) }
    val prefs = remember { context.getSharedPreferences("omninote_ui", android.content.Context.MODE_PRIVATE) }
    var hintDone by remember { mutableStateOf(prefs.getBoolean("alarm_hint_done", false)) }
    // Android cannot read Xiaomi's Autostart switch. It can tell if battery optimisation is already off for the app
    // (Xiaomi "No restrictions"), so the hint is hidden then, or once the user taps Done.
    val batteryFree = remember(refresh) {
        (context.getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager).isIgnoringBatteryOptimizations(context.packageName)
    }
    val xiaomi = remember { Build.MANUFACTURER.lowercase().let { it.contains("xiaomi") || it.contains("redmi") || it.contains("poco") } } && !hintDone && !batteryFree

    fun askNotifications() {
        if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        else context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Alarms"), fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("alarms_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Back"))
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    if (!notificationsOk && Build.VERSION.SDK_INT >= 33) askNotifications()
                    creating = true
                },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text(tr("New alarm")) },
                modifier = Modifier.testTag("alarm_add")
            )
        }
    ) { padding ->
        val now = System.currentTimeMillis()
        val todayKey = dayKey(now)
        val visible = alarms.filter { filter == "All" || it.category == filter }
        val groups: List<Pair<String, List<AlarmEntity>>> = run {
            val on = visible.filter { it.enabled }.map { it to AlarmTime.nextTrigger(it.hour, it.minute, it.repeatMask, now) }
                .groupBy { dayKey(it.second) }.toSortedMap()
                .map { (k, v) -> dayLabel(k, todayKey) to v.sortedBy { it.second }.map { it.first } }
            val off = visible.filter { !it.enabled }
            if (off.isEmpty()) on else on + (tr("Off") to off)
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!notificationsOk) item(key = "banner_notif") {
                HintCard(tr("Notifications are off, so alarms cannot ring."), tr("Allow")) { askNotifications() }
            }
            if (!exactOk) item(key = "banner_exact") {
                HintCard(tr("Allow exact alarms so they ring on the minute."), tr("Allow")) {
                    context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + context.packageName)))
                }
            }
            if (xiaomi) item(key = "banner_xiaomi") {
                HintCard(
                    tr("On Xiaomi / Redmi phones also set: Autostart on, Battery saver: No restrictions, and lock the app in Recents."),
                    tr("App settings"),
                    onClick = { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName))) },
                    secondButton = tr("Done, hide"),
                    onSecond = { prefs.edit().putBoolean("alarm_hint_done", true).apply(); hintDone = true }
                )
            }
            item(key = "chips") {
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FILTERS.forEach { f ->
                        FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(tr(f)) }, modifier = Modifier.testTag("alarm_filter_$f"))
                    }
                }
            }
            if (groups.isEmpty()) item(key = "empty") {
                Column(modifier = Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("\u23F0", fontSize = 40.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(tr("No alarms yet. Tap New alarm."), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            groups.forEach { (label, list) ->
                item(key = "h_$label") {
                    Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
                }
                items(list, key = { it.id }) { a ->
                    AlarmCard(a, is24, onClick = { editing = a }, onToggle = { vm.setEnabled(a, it) })
                }
            }
        }
    }

    if (creating) {
        AlarmEditor(null, is24, onDismiss = { creating = false }, onSave = { vm.save(it); creating = false }, onDelete = null)
    }
    editing?.let { a ->
        AlarmEditor(a, is24, onDismiss = { editing = null }, onSave = { vm.save(it); editing = null }, onDelete = { vm.delete(a); editing = null })
    }
}

@Composable
private fun HintCard(text: String, button: String, onClick: () -> Unit, secondButton: String? = null, onSecond: () -> Unit = {}) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                TextButton(onClick = onClick) { Text(button) }
                if (secondButton != null) TextButton(onClick = onSecond, modifier = Modifier.testTag("alarm_hint_done")) { Text(secondButton) }
            }
        }
    }
}

@Composable
private fun AlarmCard(a: AlarmEntity, is24: Boolean, onClick: () -> Unit, onToggle: (Boolean) -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).testTag("alarm_card_${a.id}")
    ) {
        Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.size(44.dp)) {
                Box(contentAlignment = Alignment.Center) { Text(a.emoji, fontSize = 22.sp) }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(a.title.ifBlank { tr("Alarm") }, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1)
                Text(repeatLabel(a.repeatMask) + " \u00B7 " + tr(a.category), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            Text(
                timeText(a.hour, a.minute, is24), fontSize = 24.sp, fontWeight = FontWeight.Light,
                color = if (a.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(8.dp))
            Switch(checked = a.enabled, onCheckedChange = onToggle, modifier = Modifier.testTag("alarm_switch_${a.id}"))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AlarmEditor(existing: AlarmEntity?, is24: Boolean, onDismiss: () -> Unit, onSave: (AlarmEntity) -> Unit, onDelete: (() -> Unit)?) {
    val initial = existing ?: AlarmEntity(title = "", hour = 7, minute = 0)
    val timeState = rememberTimePickerState(initialHour = initial.hour, initialMinute = initial.minute, is24Hour = is24)
    var title by remember { mutableStateOf(initial.title) }
    var mask by remember { mutableIntStateOf(initial.repeatMask) }
    var category by remember { mutableStateOf(initial.category) }
    var emoji by remember { mutableStateOf(initial.emoji) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) tr("New alarm") else tr("Edit alarm")) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TimePicker(state = timeState)
                OutlinedTextField(
                    value = title, onValueChange = { title = it.take(60) }, singleLine = true,
                    label = { Text(tr("Title")) }, modifier = Modifier.fillMaxWidth().testTag("alarm_title")
                )
                Text(tr("Repeat"), style = MaterialTheme.typography.labelLarge)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DAY_BITS.forEach { (day, bit) ->
                        FilterChip(selected = (mask and bit) != 0, onClick = { mask = mask xor bit }, label = { Text(dayName(day)) })
                    }
                }
                Text(
                    repeatLabel(mask),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(tr("Category"), style = MaterialTheme.typography.labelLarge)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AlarmCategory.ALL.forEach { c ->
                        FilterChip(selected = category == c, onClick = { category = c }, label = { Text(tr(c)) })
                    }
                }
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EMOJIS.forEach { e ->
                        Surface(
                            shape = CircleShape,
                            color = if (emoji == e) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.size(40.dp).clickable { emoji = e }
                        ) { Box(contentAlignment = Alignment.Center) { Text(e, fontSize = 20.sp) } }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(initial.copy(title = title.trim(), hour = timeState.hour, minute = timeState.minute, repeatMask = mask, category = category, emoji = emoji, enabled = true)) },
                modifier = Modifier.testTag("alarm_save")
            ) { Text(tr("Save")) }
        },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton(onClick = onDelete) { Text(tr("Delete")) }
                TextButton(onClick = onDismiss) { Text(tr("Cancel")) }
            }
        }
    )
}
