package com.example.notes

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class Note(val id: String, val title: String, val text: String)

class NotesStore(context: Context) {
    private val prefs = context.getSharedPreferences("notes", Context.MODE_PRIVATE)

    fun load(): List<Note> {
        val raw = prefs.getString("data", "[]") ?: "[]"
        val arr = JSONArray(raw)
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Note(o.getString("id"), o.getString("title"), o.getString("text"))
        }
    }

    fun save(notes: List<Note>) {
        val arr = JSONArray()
        notes.forEach { n ->
            arr.put(JSONObject().apply {
                put("id", n.id)
                put("title", n.title)
                put("text", n.text)
            })
        }
        prefs.edit().putString("data", arr.toString()).apply()
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = NotesStore(this)
        setContent {
            MaterialTheme { NotesScreen(store) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesScreen(store: NotesStore) {
    var notes by remember { mutableStateOf(store.load()) }
    var editing by remember { mutableStateOf<Note?>(null) }
    var showDialog by remember { mutableStateOf(false) }

    fun persist(newNotes: List<Note>) {
        notes = newNotes
        store.save(newNotes)
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Заметки") }) },
        floatingActionButton = {
            FloatingActionButton(onClick = { editing = null; showDialog = true }) {
                Icon(Icons.Filled.Add, contentDescription = "Добавить")
            }
        }
    ) { padding ->
        if (notes.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("Нет заметок. Нажмите +")
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(padding)) {
                items(notes, key = { it.id }) { note ->
                    ListItem(
                        headlineContent = { Text(note.title.ifBlank { "Без названия" }, fontWeight = FontWeight.Bold) },
                        supportingContent = { Text(note.text, maxLines = 2) },
                        trailingContent = {
                            IconButton(onClick = { persist(notes - note) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Удалить")
                            }
                        },
                        modifier = Modifier.clickable { editing = note; showDialog = true }
                    )
                    HorizontalDivider()
                }
            }
        }
    }

    if (showDialog) {
        NoteDialog(
            initial = editing,
            onDismiss = { showDialog = false },
            onSave = { title, text ->
                val current = editing
                if (current == null) {
                    persist(notes + Note(UUID.randomUUID().toString(), title, text))
                } else {
                    persist(notes.map { if (it.id == current.id) it.copy(title = title, text = text) else it })
                }
                showDialog = false
            }
        )
    }
}

@Composable
fun NoteDialog(initial: Note?, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var title by remember(initial) { mutableStateOf(initial?.title ?: "") }
    var text by remember(initial) { mutableStateOf(initial?.text ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Новая заметка" else "Редактировать") },
        text = {
            Column {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Заголовок") }, singleLine = true)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = text, onValueChange = { text = it }, label = { Text("Текст") }, minLines = 3)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(title, text) }) { Text("Сохранить") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}
