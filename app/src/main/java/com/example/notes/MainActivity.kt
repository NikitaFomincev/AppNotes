package com.example.notes

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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

val noteColors = listOf(
    Color(0xFF424242), Color(0xFFFFFFFF), Color(0xFFF57C00), 
    Color(0xFF673AB7), Color(0xFF009688), Color(0xFF03A9F4)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = NotesStore(this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(background = Color(0xFF1E1E1E))) {
                NotesScreen(store)
            }
        }
    }
}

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
        floatingActionButton = {
            FloatingActionButton(
                onClick = { editing = null; showDialog = true },
                containerColor = Color(0xFF673AB7)
            ) { Icon(Icons.Filled.Add, contentDescription = "Добавить", tint = Color.White) }
        }
    ) { padding ->
        if (notes.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("Нет заметок", color = Color.Gray)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(notes, key = { it.id }) { note ->
                    NoteCard(
                        note = note,
                        onClick = { editing = note; showDialog = true },
                        onDelete = { persist(notes - note) }
                    )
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
fun NoteCard(note: Note, onClick: () -> Unit, onDelete: () -> Unit) {
    val colorIndex = note.id.hashCode().let { if (it < 0) -it else it } % noteColors.size
    val cardColor = noteColors[colorIndex]
    val textColor = if (cardColor == Color(0xFFFFFFFF)) Color.Black else Color.White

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
                IconButton(onClick = onDelete, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Filled.Delete, contentDescription = "Удалить", tint = textColor.copy(alpha = 0.5f))
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = note.text, color = textColor.copy(alpha = 0.8f), maxLines = 3)
        }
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
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Заголовок") })
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = text, onValueChange = { text = it }, label = { Text("Текст") })
            }
        },
        confirmButton = { TextButton(onClick = { onSave(title, text) }) { Text("Сохранить") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}
