package com.airinnote

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import android.graphics.Color as AndroidColor
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class Section(var header: String = "", var body: String = "")

data class Note(
    val id: String = UUID.randomUUID().toString(),
    var title: String = "",
    val sections: MutableList<Section> = mutableListOf()
) {
    fun fullPrompt(): String = sections
        .map { s ->
            listOf(s.header.trim(), s.body.trim())
                .filter { it.isNotEmpty() }
                .joinToString("\n")
        }
        .filter { it.isNotEmpty() }
        .joinToString("\n\n")
}

class NoteStore(context: Context) {
    private val prefs = context.getSharedPreferences("airin_note", Context.MODE_PRIVATE)

    fun load(): MutableList<Note> {
        val raw = prefs.getString("notes", "[]") ?: "[]"
        val result = mutableListOf<Note>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val sections = mutableListOf<Section>()
                val secArr = obj.optJSONArray("sections") ?: JSONArray()
                for (j in 0 until secArr.length()) {
                    val s = secArr.getJSONObject(j)
                    sections.add(Section(s.optString("header"), s.optString("body")))
                }
                result.add(
                    Note(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        title = obj.optString("title"),
                        sections = sections
                    )
                )
            }
        } catch (_: Exception) {
        }
        return result
    }

    fun save(notes: List<Note>) {
        val arr = JSONArray()
        for (note in notes) {
            val obj = JSONObject()
            obj.put("id", note.id)
            obj.put("title", note.title)
            val secArr = JSONArray()
            for (s in note.sections) {
                val so = JSONObject()
                so.put("header", s.header)
                so.put("body", s.body)
                secArr.put(so)
            }
            obj.put("sections", secArr)
            arr.put(obj)
        }
        prefs.edit().putString("notes", arr.toString()).apply()
    }
}

private sealed class Screen {
    data object List : Screen()
    data class Full(val noteId: String) : Screen()
    data class Edit(val noteId: String?) : Screen()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Tema terang: ikon status bar gelap agar terbaca.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )
        val store = NoteStore(this)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
                    AirinNoteApp(store)
                }
            }
        }
    }
}

@Composable
private fun AirinNoteApp(store: NoteStore) {
    val context = LocalContext.current
    val notes = remember { mutableStateListOf<Note>().apply { addAll(store.load()) } }
    var screen by remember { mutableStateOf<Screen>(Screen.List) }

    fun persist() = store.save(notes)

    when (val current = screen) {
        is Screen.List -> NoteListScreen(
            notes = notes,
            onAdd = {
                // Draft saja: catatan baru masuk daftar/storage hanya saat Simpan.
                screen = Screen.Edit(null)
            },
            onFull = { screen = Screen.Full(it) },
            onEdit = { screen = Screen.Edit(it) },
            onDelete = { id ->
                notes.removeAll { it.id == id }
                persist()
            }
        )

        is Screen.Full -> {
            val note = notes.firstOrNull { it.id == current.noteId }
            if (note == null) {
                screen = Screen.List
            } else {
                FullPromptScreen(
                    note = note,
                    onBack = { screen = Screen.List },
                    onEdit = { screen = Screen.Edit(note.id) },
                    onCopyAll = {
                        copyToClipboard(context, note.fullPrompt())
                        Toast.makeText(context, "Full prompt tersalin.", Toast.LENGTH_SHORT).show()
                    }
                )
            }
        }

        is Screen.Edit -> {
            val existing = current.noteId?.let { id -> notes.firstOrNull { it.id == id } }
            if (current.noteId != null && existing == null) {
                screen = Screen.List
            } else {
                EditNoteScreen(
                    initialTitle = existing?.title ?: "Catatan baru",
                    initialSections = existing?.sections ?: listOf(Section()),
                    onBack = { screen = Screen.List },
                    onSave = { title, sections ->
                        if (existing == null) {
                            notes.add(0, Note(title = title, sections = sections.toMutableList()))
                        } else {
                            existing.title = title
                            existing.sections.clear()
                            existing.sections.addAll(sections)
                        }
                        persist()
                        Toast.makeText(context, "Catatan tersimpan.", Toast.LENGTH_SHORT).show()
                        screen = Screen.List
                    }
                )
            }
        }
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("Airin Note", text))
}

@Composable
private fun NoteListScreen(
    notes: List<Note>,
    onAdd: () -> Unit,
    onFull: (String) -> Unit,
    onEdit: (String) -> Unit,
    onDelete: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Airin Note", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Catatan prompt tersimpan di HP ini.")
        Button(onClick = onAdd, modifier = Modifier.fillMaxWidth()) {
            Text("+ Catatan Baru")
        }
        if (notes.isEmpty()) {
            Text("Belum ada catatan. Buat catatan pertamamu.")
        }
        for (note in notes) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        note.title.ifBlank { "(Tanpa judul)" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    val headers = note.sections.map { it.header.trim() }.filter { it.isNotEmpty() }
                    if (headers.isNotEmpty()) {
                        Text(headers.joinToString(" • "), style = MaterialTheme.typography.bodySmall)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onFull(note.id) }) { Text("Full Prompt") }
                        OutlinedButton(onClick = { onEdit(note.id) }) { Text("Edit") }
                        TextButton(onClick = { onDelete(note.id) }) { Text("Hapus") }
                    }
                }
            }
        }
    }
}

@Composable
private fun FullPromptScreen(
    note: Note,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onCopyAll: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TextButton(onClick = onBack) { Text("← Kembali") }
        Text(
            note.title.ifBlank { "(Tanpa judul)" },
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Text("Full Prompt (tidak bisa diedit di sini)")
        Card(modifier = Modifier.fillMaxWidth()) {
            SelectionContainer {
                Text(
                    note.fullPrompt().ifBlank { "(Prompt masih kosong. Isi lewat Edit.)" },
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
        Button(onClick = onCopyAll, modifier = Modifier.fillMaxWidth()) {
            Text("Salin Semua")
        }
        OutlinedButton(onClick = onEdit, modifier = Modifier.fillMaxWidth()) {
            Text("Edit")
        }
    }
}

@Composable
private fun EditNoteScreen(
    initialTitle: String,
    initialSections: List<Section>,
    onBack: () -> Unit,
    onSave: (String, List<Section>) -> Unit
) {
    var title by remember { mutableStateOf(initialTitle) }
    val sections = remember {
        mutableStateListOf<Section>().apply {
            addAll(initialSections.map { Section(it.header, it.body) })
            if (isEmpty()) add(Section())
        }
    }
    // Recomposition trigger when section text changes.
    var tick by remember { mutableStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TextButton(onClick = onBack) { Text("← Kembali (tanpa simpan)") }
        Text("Edit Catatan", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Judul catatan") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        sections.forEachIndexed { index, section ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "Bagian ${index + 1}",
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = {
                            sections.removeAt(index)
                            tick++
                        }) { Text("Hapus Bagian") }
                    }
                    OutlinedTextField(
                        value = section.header,
                        onValueChange = {
                            section.header = it
                            tick++
                        },
                        label = { Text("Header (contoh: Negative Prompt)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = section.body,
                        onValueChange = {
                            section.body = it
                            tick++
                        },
                        label = { Text("Isi") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                    )
                }
            }
        }

        OutlinedButton(
            onClick = {
                sections.add(Section())
                tick++
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("+ Tambah Bagian Prompt")
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text("Pratinjau Full Prompt", fontWeight = FontWeight.Bold)
        Card(modifier = Modifier.fillMaxWidth()) {
            Text(
                run {
                    @Suppress("UNUSED_EXPRESSION") tick
                    Note(title = title, sections = sections.toMutableList()).fullPrompt()
                        .ifBlank { "(Masih kosong)" }
                },
                modifier = Modifier.padding(16.dp)
            )
        }

        Button(
            onClick = {
                onSave(title, sections.map { Section(it.header, it.body) })
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Simpan")
        }
    }
}
