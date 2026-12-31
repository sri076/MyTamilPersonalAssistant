package lk.personalassistant.tamil

import android.Manifest
import android.app.Activity
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lk.personalassistant.tamil.assistant.TamilTaskParser
import lk.personalassistant.tamil.data.AppDatabase
import lk.personalassistant.tamil.data.AssistantPreferences
import lk.personalassistant.tamil.data.RepeatType
import lk.personalassistant.tamil.data.Task
import lk.personalassistant.tamil.data.TaskBackupManager
import lk.personalassistant.tamil.data.TaskCategories
import lk.personalassistant.tamil.reminder.ReminderScheduler
import lk.personalassistant.tamil.reminder.ReminderSpeechService
import lk.personalassistant.tamil.ui.theme.TamilAssistantTheme
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent {
            TamilAssistantTheme {
                AssistantScreen()
            }
        }
    }
}

private enum class TaskFilter(val label: String) {
    ALL("அனைத்தும்"),
    TODAY("இன்று"),
    PENDING("நிலுவை"),
    COMPLETED("முடிந்தது")
}

private fun tamilGreeting(userName: String): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val base = when (hour) {
        in 4..11 -> "காலை வணக்கம்"
        in 12..15 -> "மதிய வணக்கம்"
        in 16..19 -> "மாலை வணக்கம்"
        else -> "இனிய இரவு வணக்கம்"
    }
    return if (userName.isNotBlank()) "$base, $userName!" else "$base!"
}

private fun isToday(millis: Long): Boolean {
    val c1 = Calendar.getInstance()
    val c2 = Calendar.getInstance().apply { timeInMillis = millis }
    return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) &&
        c1.get(Calendar.DAY_OF_YEAR) == c2.get(Calendar.DAY_OF_YEAR)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssistantScreen() {
    val context = LocalContext.current
    val dao = remember { AppDatabase.get(context).taskDao() }
    val prefs = remember { AssistantPreferences(context) }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var tasks by remember { mutableStateOf<List<Task>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(TaskFilter.ALL) }

    var userName by remember { mutableStateOf(prefs.userName) }
    var speechRate by remember { mutableFloatStateOf(prefs.speechRate) }
    var speakOnReminder by remember { mutableStateOf(prefs.speakOnReminder) }
    var phoneNumber by remember { mutableStateOf(prefs.phoneNumber) }
    var callWebhookUrl by remember { mutableStateOf(prefs.callWebhookUrl) }

    // Task Editor Sheet state
    var showTaskDialog by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<Task?>(null) }
    var title by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var selectedTime by remember { mutableLongStateOf(System.currentTimeMillis() + 60 * 60 * 1000L) }
    var selectedCategory by remember { mutableStateOf("பொது") }
    var selectedRepeat by remember { mutableStateOf(RepeatType.NONE) }
    var phoneCall by remember { mutableStateOf(false) }

    var showSettingsDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        dao.observeAll().collectLatest { tasks = it }
    }

    fun speakTamil(message: String) {
        context.startService(
            Intent(context, ReminderSpeechService::class.java)
                .putExtra(ReminderSpeechService.EXTRA_MESSAGE, message)
        )
    }

    fun openNewTask(
        prefillTitle: String = "",
        prefillTime: Long = System.currentTimeMillis() + 60 * 60 * 1000L,
        prefillCategory: String = "பொது",
        prefillRepeat: RepeatType = RepeatType.NONE,
        prefillCall: Boolean = false
    ) {
        editingTask = null
        title = prefillTitle
        note = ""
        selectedTime = prefillTime
        selectedCategory = prefillCategory
        selectedRepeat = prefillRepeat
        phoneCall = prefillCall
        showTaskDialog = true
    }

    fun openEditTask(task: Task) {
        editingTask = task
        title = task.title
        note = task.note
        selectedTime = task.remindAt
        selectedCategory = task.category
        selectedRepeat = RepeatType.entries.firstOrNull { it.name == task.repeatType } ?: RepeatType.NONE
        phoneCall = task.phoneCall
        showTaskDialog = true
    }

    // Tamil Voice Recognition launcher
    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                val parsed = TamilTaskParser.parse(spoken)
                openNewTask(
                    prefillTitle = parsed.title,
                    prefillTime = parsed.remindAt,
                    prefillCategory = parsed.category,
                    prefillRepeat = parsed.repeatType,
                    prefillCall = parsed.phoneCall
                )
                scope.launch {
                    snackbarHostState.showSnackbar("புரிந்துகொண்டேன்: \"${parsed.title}\"")
                }
            }
        }
    }

    fun launchTamilVoiceInput() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ta-IN")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ta-IN")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "உங்கள் வேலையைத் தமிழில் சொல்லுங்கள்...")
        }
        try {
            voiceLauncher.launch(intent)
        } catch (_: Exception) {
            scope.launch {
                snackbarHostState.showSnackbar("இந்த சாதனத்தில் குரல் உள்ளீடு கிடைக்கவில்லை")
            }
        }
    }

    // Backup Export & Import launchers
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val allTasks = withContext(Dispatchers.IO) { dao.getAllOnce() }
                val json = TaskBackupManager.exportToJson(allTasks)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use {
                        it.write(json.toByteArray(Charsets.UTF_8))
                    }
                }
                snackbarHostState.showSnackbar("${allTasks.size} வேலைகள் backup செய்யப்பட்டது")
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                try {
                    val json = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                    }
                    val imported = TaskBackupManager.importFromJson(json)
                    withContext(Dispatchers.IO) {
                        dao.insertAll(imported)
                        val future = dao.getPendingFutureTasks(System.currentTimeMillis())
                        for (t in future) {
                            ReminderScheduler.schedule(context, t.id, t.title, t.remindAt, t.phoneCall, t.repeatType)
                        }
                    }
                    snackbarHostState.showSnackbar("${imported.size} வேலைகள் மீட்டெடுக்கப்பட்டது")
                } catch (_: Exception) {
                    snackbarHostState.showSnackbar("Backup கோப்பைப் படிக்க முடியவில்லை")
                }
            }
        }
    }

    val filteredTasks = remember(tasks, searchQuery, selectedFilter) {
        tasks.filter { task ->
            val matchesQuery = searchQuery.isBlank() ||
                task.title.contains(searchQuery, ignoreCase = true) ||
                task.note.contains(searchQuery, ignoreCase = true) ||
                task.category.contains(searchQuery, ignoreCase = true)
            val matchesFilter = when (selectedFilter) {
                TaskFilter.ALL -> true
                TaskFilter.TODAY -> isToday(task.remindAt)
                TaskFilter.PENDING -> !task.completed
                TaskFilter.COMPLETED -> task.completed
            }
            matchesQuery && matchesFilter
        }
    }

    val todayPendingCount = remember(tasks) { tasks.count { !it.completed && isToday(it.remindAt) } }
    val totalPendingCount = remember(tasks) { tasks.count { !it.completed } }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("எனது தமிழ் உதவியாளர்", fontWeight = FontWeight.Bold)
                        Text(
                            tamilGreeting(userName),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = {
                        val todayTasks = tasks.filter { !it.completed && isToday(it.remindAt) }
                        val summary = if (todayTasks.isEmpty()) {
                            "${tamilGreeting(userName)} இன்று நிலுவையில் எந்த வேலையும் இல்லை."
                        } else {
                            val listText = todayTasks.take(5).joinToString(", ") { it.title }
                            "${tamilGreeting(userName)} இன்று உங்களுக்கு ${todayTasks.size} வேலைகள் உள்ளன: $listText"
                        }
                        speakTamil(summary)
                        scope.launch { snackbarHostState.showSnackbar("இன்றைய சுருக்கம் ஒலிக்கிறது...") }
                    }) {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "இன்றைய சுருக்கம் கேட்க")
                    }
                    IconButton(onClick = { showSettingsDialog = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "அமைப்புகள்")
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { openNewTask() },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("புதிய வேலை") }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 12.dp)
        ) {
            // Exact alarm permission warning on Android 12+
            if (!ReminderScheduler.canScheduleExactAlarms(context)) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer
                        )
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "சரியான நேரத்தில் நினைவூட்ட Exact Alarm அனுமதி தேவை.",
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodySmall
                            )
                            TextButton(onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    context.startActivity(
                                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                                    )
                                }
                            }) { Text("அனுமதி") }
                        }
                    }
                }
            }

            // Voice Assistant Card
            item {
                ElevatedCard(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "தமிழ் குரல் உதவியாளர்",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "எ.கா: \"நாளை காலை 9 மணிக்கு மருத்துவரைப் பார்க்க வேண்டும்\"",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "இன்று: $todayPendingCount  |  மொத்த நிலுவை: $totalPendingCount",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        FilledIconButton(
                            onClick = { launchTamilVoiceInput() },
                            modifier = Modifier.size(56.dp),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(Icons.Default.Mic, contentDescription = "தமிழில் பேசுங்கள்", modifier = Modifier.size(28.dp))
                        }
                    }
                }
            }

            // Search & Filter
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("வேலைகளைத் தேடுங்கள்...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "அழி")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TaskFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { selectedFilter = filter },
                            label = { Text(filter.label) }
                        )
                    }
                }
            }

            if (filteredTasks.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "வேலைகள் எதுவும் இல்லை. கீழே உள்ள '+' அல்லது மைக் பொத்தானை அழுத்தவும்.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            items(filteredTasks, key = { it.id }) { task ->
                TaskCard(
                    task = task,
                    onToggleComplete = {
                        scope.launch {
                            val updated = task.copy(completed = !task.completed)
                            dao.update(updated)
                            if (updated.completed) {
                                ReminderScheduler.cancel(context, updated.id)
                            } else if (updated.remindAt > System.currentTimeMillis()) {
                                ReminderScheduler.schedule(
                                    context, updated.id, updated.title,
                                    updated.remindAt, updated.phoneCall, updated.repeatType
                                )
                            }
                        }
                    },
                    onEdit = { openEditTask(task) },
                    onDelete = {
                        scope.launch {
                            ReminderScheduler.cancel(context, task.id)
                            dao.delete(task)
                            snackbarHostState.showSnackbar("வேலை நீக்கப்பட்டது")
                        }
                    },
                    onSpeak = { speakTamil("நினைவூட்டல்: ${task.title}") }
                )
            }

            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    if (showTaskDialog) {
        AlertDialog(
            onDismissRequest = { showTaskDialog = false },
            title = {
                Text(if (editingTask == null) "புதிய வேலை சேர்க்க" else "வேலையைத் திருத்த")
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("வேலை விவரம்") },
                        trailingIcon = {
                            IconButton(onClick = { launchTamilVoiceInput() }) {
                                Icon(Icons.Default.Mic, contentDescription = "குரல் உள்ளீடு")
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("குறிப்பு (விருப்பம்)") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Category chips
                    Text("வகை:", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TaskCategories.ALL.forEach { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat) }
                            )
                        }
                    }

                    // Date/time picker + Quick presets
                    val dateText = SimpleDateFormat("dd-MM-yyyy  hh:mm a", Locale.getDefault())
                        .format(Date(selectedTime))
                    OutlinedButton(
                        onClick = {
                            val c = Calendar.getInstance().apply { timeInMillis = selectedTime }
                            DatePickerDialog(context, { _, y, m, d ->
                                c.set(y, m, d)
                                TimePickerDialog(context, { _, h, min ->
                                    c.set(Calendar.HOUR_OF_DAY, h)
                                    c.set(Calendar.MINUTE, min)
                                    c.set(Calendar.SECOND, 0)
                                    selectedTime = c.timeInMillis
                                }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), false).show()
                            }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(dateText)
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AssistChip(
                            onClick = { selectedTime = System.currentTimeMillis() + 60 * 60 * 1000L },
                            label = { Text("+1 மணி") }
                        )
                        AssistChip(
                            onClick = {
                                val c = Calendar.getInstance().apply {
                                    set(Calendar.HOUR_OF_DAY, 18); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
                                    if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
                                }
                                selectedTime = c.timeInMillis
                            },
                            label = { Text("மாலை 6:00") }
                        )
                        AssistChip(
                            onClick = {
                                val c = Calendar.getInstance().apply {
                                    add(Calendar.DAY_OF_YEAR, 1)
                                    set(Calendar.HOUR_OF_DAY, 9); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
                                }
                                selectedTime = c.timeInMillis
                            },
                            label = { Text("நாளை 9:00") }
                        )
                    }

                    // Repeat chips
                    Text("மீண்டும் நினைவூட்டல்:", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RepeatType.entries.forEach { rep ->
                            FilterChip(
                                selected = selectedRepeat == rep,
                                onClick = { selectedRepeat = rep },
                                label = { Text(rep.labelTamil) }
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = phoneCall, onCheckedChange = { phoneCall = it })
                        Text("தொலைபேசி அழைப்பும் வேண்டும்", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (title.isBlank()) return@Button
                    scope.launch {
                        val existing = editingTask
                        if (existing == null) {
                            val newTask = Task(
                                title = title.trim(),
                                note = note.trim(),
                                remindAt = selectedTime,
                                category = selectedCategory,
                                repeatType = selectedRepeat.name,
                                phoneCall = phoneCall
                            )
                            val id = dao.insert(newTask)
                            ReminderScheduler.schedule(
                                context, id, newTask.title,
                                newTask.remindAt, newTask.phoneCall, newTask.repeatType
                            )
                            speakTamil("வேலை பதிவு செய்யப்பட்டது: ${newTask.title}")
                        } else {
                            val updated = existing.copy(
                                title = title.trim(),
                                note = note.trim(),
                                remindAt = selectedTime,
                                category = selectedCategory,
                                repeatType = selectedRepeat.name,
                                phoneCall = phoneCall
                            )
                            dao.update(updated)
                            ReminderScheduler.cancel(context, updated.id)
                            if (!updated.completed) {
                                ReminderScheduler.schedule(
                                    context, updated.id, updated.title,
                                    updated.remindAt, updated.phoneCall, updated.repeatType
                                )
                            }
                            speakTamil("வேலை புதுப்பிக்கப்பட்டது: ${updated.title}")
                        }
                        showTaskDialog = false
                    }
                }) {
                    Text("சேமிக்கவும்")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTaskDialog = false }) {
                    Text("ரத்து")
                }
            }
        )
    }

    if (showSettingsDialog) {
        AlertDialog(
            onDismissRequest = { showSettingsDialog = false },
            title = { Text("அமைப்புகள் & Backup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = userName,
                        onValueChange = { userName = it },
                        label = { Text("உங்கள் பெயர்") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = speakOnReminder, onCheckedChange = { speakOnReminder = it })
                        Text("நினைவூட்டலில் தமிழ் குரல் ஒலிக்கட்டும்")
                    }
                    Text("குரல் வேகம்: ${String.format(Locale.US, "%.2f", speechRate)}x")
                    Slider(
                        value = speechRate,
                        onValueChange = { speechRate = it },
                        valueRange = 0.6f..1.4f
                    )
                    OutlinedTextField(
                        value = phoneNumber,
                        onValueChange = { phoneNumber = it },
                        label = { Text("தொலைபேசி எண் (+94...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = callWebhookUrl,
                        onValueChange = { callWebhookUrl = it },
                        label = { Text("Call Backend Webhook URL (விருப்பம்)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { exportLauncher.launch("tamil_assistant_backup.json") },
                            modifier = Modifier.weight(1f)
                        ) { Text("Backup எடு") }
                        OutlinedButton(
                            onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                            modifier = Modifier.weight(1f)
                        ) { Text("Restore செய்") }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    prefs.userName = userName
                    prefs.speechRate = speechRate
                    prefs.speakOnReminder = speakOnReminder
                    prefs.phoneNumber = phoneNumber
                    prefs.callWebhookUrl = callWebhookUrl
                    showSettingsDialog = false
                    scope.launch { snackbarHostState.showSnackbar("அமைப்புகள் சேமிக்கப்பட்டன") }
                }) { Text("சேமி") }
            },
            dismissButton = {
                TextButton(onClick = { showSettingsDialog = false }) { Text("மூடு") }
            }
        )
    }
}

@Composable
private fun TaskCard(
    task: Task,
    onToggleComplete: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onSpeak: () -> Unit
) {
    val dateFormatted = remember(task.remindAt) {
        SimpleDateFormat("dd-MM-yyyy hh:mm a", Locale.getDefault()).format(Date(task.remindAt))
    }
    val repeatLabel = remember(task.repeatType) {
        RepeatType.entries.firstOrNull { it.name == task.repeatType }?.takeIf { it != RepeatType.NONE }?.labelTamil
    }

    ElevatedCard(
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Checkbox(checked = task.completed, onCheckedChange = { onToggleComplete() })
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (task.note.isNotBlank()) {
                        Text(
                            text = task.note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onSpeak) {
                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "வாசிக்கவும்")
                }
            }

            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AssistChip(
                    onClick = {},
                    label = { Text(dateFormatted) },
                    leadingIcon = { Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                AssistChip(
                    onClick = {},
                    label = { Text(task.category) }
                )
                if (repeatLabel != null) {
                    AssistChip(
                        onClick = {},
                        label = { Text(repeatLabel) },
                        leadingIcon = { Icon(Icons.Default.Repeat, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                }
                if (task.phoneCall) {
                    AssistChip(
                        onClick = {},
                        label = { Text("அழைப்பு") },
                        leadingIcon = { Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("திருத்து")
                }
                TextButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("நீக்கு")
                }
            }
        }
    }
}
