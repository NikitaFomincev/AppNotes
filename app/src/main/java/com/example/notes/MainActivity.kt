package com.example.notes

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Search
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

// Модель данных
data class Note(val id: String, val title: String, val text: String)

// Хранилище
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

// Палитра цветов из вашего примера
val noteColors = listOf(
    Color(0xFF424242), // Темно-серый
    Color(0xFFFFFFFF), // Белый
    Color(0xFFF57C00), // Оранжевый
    Color(0xFF673AB7), // Фиолетовый
    Color(0xFF009688), // Зеленый
    Color(0xFF03A9F4)  // Голубой
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = NotesStore(this)
        setContent {
            // Принудительно включаем темную тему
            MaterialTheme(colorScheme = darkColorScheme(background = Color(0xFF1E1E1E))) {
                NotesScreen(store)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesScreen(store: NotesStore) {
    var notes by remember { mutableStateOf(store.load()) }
    var editing by remember { mutableStateOf<Note?>(null) }
    var showDialog by remember { mutableStateOf(false) }
    
    // Состояния для поиска и вида
    var searchQuery by remember { mutableStateOf("") }
    var isGridView by remember { mutableStateOf(false) }

    fun persist(newNotes: List<Note>) {
        notes = newNotes
        store.save(newNotes)
    }

    Scaffold(
        topBar = {
            Column(modifier = Modifier.background(Color(0xFF1E1E1E))) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Поиск заметок...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(24.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            focusedContainerColor = Color(0xFF333333),
                            unfocusedContainerColor = Color(0xFF333333)
                        )
                    )
                    IconButton(onClick = { isGridView = !isGridView }) {
                        Icon(
                            if (isGridView) Icons.Filled.List else Icons.Filled.GridView,
                            contentDescription = "Сменить вид",
                            tint = Color.White
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { editing = null; showDialog = true },
                containerColor = Color(0xFF673AB7), // Фиолетовая кнопка как на фото
                contentColor = Color.White
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Добавить")
            }
        }
    ) { padding ->
        val filteredNotes = notes.filter { 
            it.title.contains(searchQuery, ignoreCase = true) || it.text.contains(searchQuery, ignoreCase = true) 
        }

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
                items(filteredNotes, key = { it.id }) { note ->
                    NoteCard(
                        note = note, 
                        isGridView = isGridView, // <-- ВОТ ЗДЕСЬ МЫ ПЕРЕДАЕМ ПЕРЕМЕННУЮ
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
fun NoteCard(
    note: Note, 
    isGridView: Boolean, // <-- ДОБАВЛЯЕМ ПАРАМЕТР СЮДА
    onClick: () -> Unit, 
    onDelete: () -> Unit
) {
    // Выбираем цвет для карточки на основе ID
    val colorIndex = note.id.hashCode().let { if (it < 0) -it else it } % noteColors.size
    val cardColor = noteColors[colorIndex]
    
    // Если цвет белый, текст делаем черным, иначе белым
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
                    Icon(Icons.Filled.Delete, contentDescription = "Удалить", tint = textColor.copy(alpha = 0.7f))
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = note.text,
                color = textColor.copy(alpha = 0.9f),
                maxLines = if (isGridView) 4 else 2 // <-- ТЕПЕРЬ ЗДЕСЬ ВСЁ РАБОТАЕТ
            )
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
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Заголовок") }, singleLine = true)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = text, onValueChange = { text = it }, label = { Text("Текст") }, minLines = 3)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(title, text) }) { Text("Сохранить") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}
