package com.example.notes

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.*

data class Note(val id: String, val title: String, val text: String, val colorIndex: Int, val date: String)

class NotesStore(context: Context) {
    private val prefs = context.getSharedPreferences("notes", Context.MODE_PRIVATE)
    fun load(): List<Note> {
        val raw = prefs.getString("data", "[]") ?: "[]"
        val arr = JSONArray(raw)
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Note(o.getString("id"), o.getString("title"), o.getString("text"), o.optInt("colorIndex", 0), o.optString("date", ""))
        }
    }
    fun save(notes: List<Note>) {
        val arr = JSONArray()
        notes.forEach { n ->
            arr.put(JSONObject().apply {
                put("id", n.id); put("title", n.title); put("text", n.text)
                put("colorIndex", n.colorIndex); put("date", n.date)
            })
        }
        prefs.edit().putString("data", arr.toString()).apply()
    }
}

val noteColors = listOf(
    Color(0xFFF5F5F5), Color(0xFFF57C00), Color(0xFF673AB7), 
    Color(0xFF009688), Color(0xFF424242), Color(0xFF03A9F4)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = NotesStore(this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(background = Color(0xFF15151A))) {
                AppNavigator(store)
            }
        }
    }
}

@Composable
fun AppNavigator(store: NotesStore) {
    var notes by remember { mutableStateOf(store.load()) }
    var isEditing by remember { mutableStateOf(false) }
    var editingNote by remember { mutableStateOf<Note?>(null) }

    fun persist(newNotes: List<Note>) {
        notes = newNotes
        store.save(newNotes)
    }

    if (isEditing) {
        EditScreen(
            note = editingNote,
            onSave = { title, text ->
                val currentDate = SimpleDateFormat("dd MMM", Locale.getDefault()).format(Date())
                if (editingNote == null) {
                    val randomColor = (0..5).random()
                    persist(listOf(Note(UUID.randomUUID().toString(), title, text, randomColor, currentDate)) + notes)
                } else {
                    persist(notes.map { if (it.id == editingNote?.id) it.copy(title = title, text = text, date = currentDate) else it })
                }
                isEditing = false
            },
            onCancel = { isEditing = false }
        )
    } else {
        MainScreen(
            notes = notes,
            onAddClick = { editingNote = null; isEditing = true },
            onEditClick = { editingNote = it; isEditing = true },
            onDelete = { persist(notes - it) },
            onMove = { from, to ->
                if (to in notes.indices) {
                    val mutableNotes = notes.toMutableList()
                    Collections.swap(mutableNotes, from, to)
                    persist(mutableNotes)
                }
            }
        )
    }
}

fun checkForUpdates(context: Context, onStatus: (String) -> Unit) {
    val repoUrl = "https://api.github.com/repos/NikitaFomincev/AppNotes/releases/latest"
    Thread {
        try {
            val connection = URL(repoUrl).openConnection() as HttpURLConnection
            connection.setRequestProperty("Accept", "application/vnd.github.v3+json")
            connection.connect()
            
            if (connection.responseCode == 200) {
                val response = connection.inputStream.bufferedReader().readText()
                val json = JSONObject(response)
                val assets = json.getJSONArray("assets")
                
                if (assets.length() > 0) {
                    val downloadUrl = assets.getJSONObject(0).getString("browser_download_url")
                    val fileName = "update.apk"
                    
                    onStatus("Начинаю скачивание...")
                    
                    val request = DownloadManager.Request(Uri.parse(downloadUrl))
                    request.setTitle("Обновление Заметок")
                    request.setDescription("Скачивание новой версии...")
                    request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    request.setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, fileName)
                    
                    val downloadManager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                    val downloadId = downloadManager.enqueue(request)
                    
                    val onComplete = object : BroadcastReceiver() {
                        override fun onReceive(ctxt: Context?, intent: Intent?) {
                            val id = intent?.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1)
                            if (id == downloadId) {
                                onStatus("Установка...")
                                val file = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), fileName)
                                val uri = FileProvider.getUriForFile(context, "com.example.notes.fileprovider", file)
                                
                                val installIntent = Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(uri, "application/vnd.android.package-archive")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(installIntent)
                                context.unregisterReceiver(this)
                            }
                        }
                    }
                    context.registerReceiver(onComplete, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE), Context.RECEIVER_EXPORTED)
                }
            } else {
                onStatus("Ошибка проверки: ${connection.responseCode}")
            }
        } catch (e: Exception) {
            onStatus("Ошибка: ${e.message}")
        }
    }.start()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    notes: List<Note>,
    onAddClick: () -> Unit,
    onEditClick: (Note) -> Unit,
    onDelete: (Note) -> Unit,
    onMove: (Int, Int) -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var isGridView by remember { mutableStateOf(false) }
    var expandedNoteId by remember { mutableStateOf<String?>(null) }
    var updateStatus by remember { mutableStateOf<String?>(null) }

    if (updateStatus != null) {
        AlertDialog(
            onDismissRequest = { updateStatus = null },
            title = { Text("Обновление") },
            text = { Text(updateStatus!!) },
            confirmButton = { TextButton(onClick = { updateStatus = null }) { Text("ОК") } }
        )
    }

    val filteredNotes = notes.filter {
        it.title.contains(searchQuery, ignoreCase = true) || it.text.contains(searchQuery, ignoreCase = true)
    }

    Scaffold(
        topBar = {
            Column(modifier = Modifier.background(Color(0xFF1E1E1E))) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Поиск...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(24.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.Transparent, unfocusedBorderColor = Color.Transparent,
                            focusedContainerColor = Color(0xFF333333), unfocusedContainerColor = Color(0xFF333333)
                        )
                    )
                    IconButton(onClick = { isGridView = !isGridView }) {
                        Icon(if (isGridView) Icons.Filled.List else Icons.Filled.GridView, "Сменить вид", tint = Color.White)
                    }
                    IconButton(onClick = { 
                        updateStatus = "Проверка обновлений..."
                        checkForUpdates(context) { status -> updateStatus = status } 
                    }) {
                        Icon(Icons.Filled.Refresh, "Обновить", tint = Color.White)
                    }
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddClick,
                containerColor = Color(0xFF673AB7),
                contentColor = Color.White
            ) { Icon(Icons.Filled.Add, contentDescription = "Добавить") }
        }
    ) { padding ->
        if (filteredNotes.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("Нет заметок", color = Color.Gray)
            }
        } else {
            LazyVerticalGrid(
                columns = if (isGridView) GridCells.Fixed(2) else GridCells.Fixed(1),
                modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(filteredNotes, key = { _, note -> note.id }) { index, note ->
                    NoteCard(
                        note = note,
                        isExpanded = expandedNoteId == note.id,
                        onClick = { expandedNoteId = if (expandedNoteId == note.id) null else note.id },
                        onEdit = { onEditClick(note) },
                        onDelete = { onDelete(note) },
                        onMoveUp = { onMove(index, index - 1) },
                        onMoveDown = { onMove(index, index + 1) }
                    )
                }
            }
        }
    }
}

@Composable
fun NoteCard(
    note: Note,
    isExpanded: Boolean,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    val cardColor = noteColors[note.colorIndex % noteColors.size]
    val textColor = if (cardColor == Color(0xFFF5F5F5)) Color.Black else Color.White

    Card(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardColor)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = note.title.ifBlank { "Без названия" },
                    fontWeight = FontWeight.Bold,
                    color = textColor,
                    modifier = Modifier.weight(1f)
                )
                Text(note.date, color = textColor.copy(alpha = 0.6f), style = MaterialTheme.typography.bodySmall)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = note.text,
                color = textColor.copy(alpha = 0.9f),
                maxLines = if (isExpanded) Int.MAX_VALUE else 3,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )

            if (isExpanded) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onMoveUp) { Icon(Icons.Filled.KeyboardArrowUp, "Вверх", tint = textColor) }
                    IconButton(onClick = onMoveDown) { Icon(Icons.Filled.KeyboardArrowDown, "Вниз", tint = textColor) }
                    IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, "Редактировать", tint = textColor) }
                    IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, "Удалить", tint = textColor) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditScreen(note: Note?, onSave: (String, String) -> Unit, onCancel: () -> Unit) {
    var title by remember { mutableStateOf(note?.title ?: "") }
    var text by remember { mutableStateOf(note?.text ?: "") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (note == null) "Новая заметка" else "Редактирование") },
                navigationIcon = {
                    IconButton(onClick = onCancel) { Icon(Icons.Filled.Close, contentDescription = "Закрыть") }
                },
                actions = {
                    TextButton(onClick = { onSave(title, text) }) {
                        Text("Сохранить", color = Color(0xFF673AB7), fontWeight = FontWeight.Bold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF1E1E1E))
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp).background(Color(0xFF1E1E1E))
        ) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                placeholder = { Text("Заголовок", color = Color.Gray) },
                modifier = Modifier.fillMaxWidth(),
                textStyle = MaterialTheme.typography.headlineSmall,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.Transparent, unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White
                )
            )
            Divider(color = Color.DarkGray, modifier = Modifier.padding(vertical = 8.dp))
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("Текст заметки...", color = Color.Gray) },
                modifier = Modifier.fillMaxSize().weight(1f),
                textStyle = MaterialTheme.typography.bodyLarge,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.Transparent, unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White
                )
            )
        }
    }
}package com.example.notes

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.*

data class Note(val id: String, val title: String, val text: String, val colorIndex: Int, val date: String)

class NotesStore(context: Context) {
    private val prefs = context.getSharedPreferences("notes", Context.MODE_PRIVATE)
    fun load(): List<Note> {
        val raw = prefs.getString("data", "[]") ?: "[]"
        val arr = JSONArray(raw)
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Note(o.getString("id"), o.getString("title"), o.getString("text"), o.optInt("colorIndex", 0), o.optString("date", ""))
        }
    }
    fun save(notes: List<Note>) {
        val arr = JSONArray()
        notes.forEach { n ->
            arr.put(JSONObject().apply {
                put("id", n.id); put("title", n.title); put("text", n.text)
                put("colorIndex", n.colorIndex); put("date", n.date)
            })
        }
        prefs.edit().putString("data", arr.toString()).apply()
    }
}

val noteColors = listOf(
    Color(0xFFF5F5F5), Color(0xFFF57C00), Color(0xFF673AB7), 
    Color(0xFF009688), Color(0xFF424242), Color(0xFF03A9F4)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = NotesStore(this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(background = Color(0xFF15151A))) {
                AppNavigator(store)
            }
        }
    }
}

@Composable
fun AppNavigator(store: NotesStore) {
    var notes by remember { mutableStateOf(store.load()) }
    var isEditing by remember { mutableStateOf(false) }
    var editingNote by remember { mutableStateOf<Note?>(null) }

    fun persist(newNotes: List<Note>) {
        notes = newNotes
        store.save(newNotes)
    }

    if (isEditing) {
        EditScreen(
            note = editingNote,
            onSave = { title, text ->
                val currentDate = SimpleDateFormat("dd MMM", Locale.getDefault()).format(Date())
                if (editingNote == null) {
                    val randomColor = (0..5).random()
                    persist(listOf(Note(UUID.randomUUID().toString(), title, text, randomColor, currentDate)) + notes)
                } else {
                    persist(notes.map { if (it.id == editingNote?.id) it.copy(title = title, text = text, date = currentDate) else it })
                }
                isEditing = false
            },
            onCancel = { isEditing = false }
        )
    } else {
        MainScreen(
            notes = notes,
            onAddClick = { editingNote = null; isEditing = true },
            onEditClick = { editingNote = it; isEditing = true },
            onDelete = { persist(notes - it) },
            onMove = { from, to ->
                if (to in notes.indices) {
                    val mutableNotes = notes.toMutableList()
                    Collections.swap(mutableNotes, from, to)
                    persist(mutableNotes)
                }
            }
        )
    }
}

fun checkForUpdates(context: Context, onStatus: (String) -> Unit) {
    val repoUrl = "https://api.github.com/repos/NikitaFomincev/AppNotes/releases/latest"
    Thread {
        try {
            val connection = URL(repoUrl).openConnection() as HttpURLConnection
            connection.setRequestProperty("Accept", "application/vnd.github.v3+json")
            connection.connect()
            
            if (connection.responseCode == 200) {
                val response = connection.inputStream.bufferedReader().readText()
                val json = JSONObject(response)
                val assets = json.getJSONArray("assets")
                
                if (assets.length() > 0) {
                    val downloadUrl = assets.getJSONObject(0).getString("browser_download_url")
                    val fileName = "update.apk"
                    
                    onStatus("Начинаю скачивание...")
                    
                    val request = DownloadManager.Request(Uri.parse(downloadUrl))
                    request.setTitle("Обновление Заметок")
                    request.setDescription("Скачивание новой версии...")
                    request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    request.setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, fileName)
                    
                    val downloadManager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                    val downloadId = downloadManager.enqueue(request)
                    
                    val onComplete = object : BroadcastReceiver() {
                        override fun onReceive(ctxt: Context?, intent: Intent?) {
                            val id = intent?.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1)
                            if (id == downloadId) {
                                onStatus("Установка...")
                                val file = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), fileName)
                                val uri = FileProvider.getUriForFile(context, "com.example.notes.fileprovider", file)
                                
                                val installIntent = Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(uri, "application/vnd.android.package-archive")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(installIntent)
                                context.unregisterReceiver(this)
                            }
                        }
                    }
                    context.registerReceiver(onComplete, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE), Context.RECEIVER_EXPORTED)
                }
            } else {
                onStatus("Ошибка проверки: ${connection.responseCode}")
            }
        } catch (e: Exception) {
            onStatus("Ошибка: ${e.message}")
        }
    }.start()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    notes: List<Note>,
    onAddClick: () -> Unit,
    onEditClick: (Note) -> Unit,
    onDelete: (Note) -> Unit,
    onMove: (Int, Int) -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var isGridView by remember { mutableStateOf(false) }
    var expandedNoteId by remember { mutableStateOf<String?>(null) }
    var updateStatus by remember { mutableStateOf<String?>(null) }

    if (updateStatus != null) {
        AlertDialog(
            onDismissRequest = { updateStatus = null },
            title = { Text("Обновление") },
            text = { Text(updateStatus!!) },
            confirmButton = { TextButton(onClick = { updateStatus = null }) { Text("ОК") } }
        )
    }

    val filteredNotes = notes.filter {
        it.title.contains(searchQuery, ignoreCase = true) || it.text.contains(searchQuery, ignoreCase = true)
    }

    Scaffold(
        topBar = {
            Column(modifier = Modifier.background(Color(0xFF1E1E1E))) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Поиск...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(24.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.Transparent, unfocusedBorderColor = Color.Transparent,
                            focusedContainerColor = Color(0xFF333333), unfocusedContainerColor = Color(0xFF333333)
                        )
                    )
                    IconButton(onClick = { isGridView = !isGridView }) {
                        Icon(if (isGridView) Icons.Filled.List else Icons.Filled.GridView, "Сменить вид", tint = Color.White)
                    }
                    IconButton(onClick = { 
                        updateStatus = "Проверка обновлений..."
                        checkForUpdates(context) { status -> updateStatus = status } 
                    }) {
                        Icon(Icons.Filled.Refresh, "Обновить", tint = Color.White)
                    }
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddClick,
                containerColor = Color(0xFF673AB7),
                contentColor = Color.White
            ) { Icon(Icons.Filled.Add, contentDescription = "Добавить") }
        }
    ) { padding ->
        if (filteredNotes.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("Нет заметок", color = Color.Gray)
            }
        } else {
            LazyVerticalGrid(
                columns = if (isGridView) GridCells.Fixed(2) else GridCells.Fixed(1),
                modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(filteredNotes, key = { _, note -> note.id }) { index, note ->
                    NoteCard(
                        note = note,
                        isExpanded = expandedNoteId == note.id,
                        onClick = { expandedNoteId = if (expandedNoteId == note.id) null else note.id },
                        onEdit = { onEditClick(note) },
                        onDelete = { onDelete(note) },
                        onMoveUp = { onMove(index, index - 1) },
                        onMoveDown = { onMove(index, index + 1) }
                    )
                }
            }
        }
    }
}

@Composable
fun NoteCard(
    note: Note,
    isExpanded: Boolean,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    val cardColor = noteColors[note.colorIndex % noteColors.size]
    val textColor = if (cardColor == Color(0xFFF5F5F5)) Color.Black else Color.White

    Card(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardColor)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = note.title.ifBlank { "Без названия" },
                    fontWeight = FontWeight.Bold,
                    color = textColor,
                    modifier = Modifier.weight(1f)
                )
                Text(note.date, color = textColor.copy(alpha = 0.6f), style = MaterialTheme.typography.bodySmall)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = note.text,
                color = textColor.copy(alpha = 0.9f),
                maxLines = if (isExpanded) Int.MAX_VALUE else 3,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )

            if (isExpanded) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onMoveUp) { Icon(Icons.Filled.KeyboardArrowUp, "Вверх", tint = textColor) }
                    IconButton(onClick = onMoveDown) { Icon(Icons.Filled.KeyboardArrowDown, "Вниз", tint = textColor) }
                    IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, "Редактировать", tint = textColor) }
                    IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, "Удалить", tint = textColor) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditScreen(note: Note?, onSave: (String, String) -> Unit, onCancel: () -> Unit) {
    var title by remember { mutableStateOf(note?.title ?: "") }
    var text by remember { mutableStateOf(note?.text ?: "") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (note == null) "Новая заметка" else "Редактирование") },
                navigationIcon = {
                    IconButton(onClick = onCancel) { Icon(Icons.Filled.Close, contentDescription = "Закрыть") }
                },
                actions = {
                    TextButton(onClick = { onSave(title, text) }) {
                        Text("Сохранить", color = Color(0xFF673AB7), fontWeight = FontWeight.Bold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF1E1E1E))
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp).background(Color(0xFF1E1E1E))
        ) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                placeholder = { Text("Заголовок", color = Color.Gray) },
                modifier = Modifier.fillMaxWidth(),
                textStyle = MaterialTheme.typography.headlineSmall,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.Transparent, unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White
                )
            )
            Divider(color = Color.DarkGray, modifier = Modifier.padding(vertical = 8.dp))
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("Текст заметки...", color = Color.Gray) },
                modifier = Modifier.fillMaxSize().weight(1f),
                textStyle = MaterialTheme.typography.bodyLarge,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.Transparent, unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White
                )
            )
        }
    }
}
