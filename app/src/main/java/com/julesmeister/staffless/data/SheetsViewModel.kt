package com.julesmeister.staffless.data

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

class SheetsViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = SheetRepository(File(app.filesDir, "sheets.json"))

    // The file is small, so reading it here avoids an empty first frame.
    private val _sheets = MutableStateFlow(repo.load().ifEmpty { listOf(Samples.example()) })
    val sheets: StateFlow<List<Sheet>> = _sheets.asStateFlow()

    /** Creates a new sheet, or updates [id] when given. Returns the sheet id. */
    fun save(id: String?, title: String, source: String): String {
        val clean = title.trim().ifBlank { "Untitled chart" }
        val now = System.currentTimeMillis()
        val existing = id?.let { i -> _sheets.value.firstOrNull { it.id == i } }
        val sheet = existing?.copy(title = clean, source = source, updatedAt = now)
            ?: Sheet(title = clean, source = source, updatedAt = now)
        _sheets.update { list ->
            if (existing != null) list.map { if (it.id == sheet.id) sheet else it } else listOf(sheet) + list
        }
        persist()
        return sheet.id
    }

    fun delete(id: String) {
        _sheets.update { list -> list.filterNot { it.id == id } }
        persist()
    }

    private fun persist() {
        val snapshot = _sheets.value
        viewModelScope.launch(Dispatchers.IO) { repo.save(snapshot) }
    }
}
