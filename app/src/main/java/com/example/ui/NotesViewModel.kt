package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.Folder
import com.example.data.GeminiService
import com.example.data.Note
import com.example.data.NoteDatabase
import com.example.data.NoteRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class NotesViewModel(application: Application) : AndroidViewModel(application) {
    private val repository: NoteRepository

    private val _searchQuery = MutableStateFlow("")
    val searchQuery = _searchQuery.asStateFlow()

    private val _selectedFolder = MutableStateFlow<Folder?>(null)
    val selectedFolder = _selectedFolder.asStateFlow()

    // AI States for UI feedback
    private val _aiLoading = MutableStateFlow(false)
    val aiLoading = _aiLoading.asStateFlow()

    private val _aiStatus = MutableStateFlow("")
    val aiStatus = _aiStatus.asStateFlow()

    init {
        val noteDao = NoteDatabase.getDatabase(application).noteDao()
        repository = NoteRepository(noteDao)
    }

    val foldersState: StateFlow<List<Folder>> = repository.allFolders
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val notesState: StateFlow<List<Note>> = combine(
        repository.allNotes,
        _searchQuery,
        _selectedFolder
    ) { allNotes, query, folder ->
        allNotes.filter { note ->
            val matchesFolder = folder == null || note.folderId == folder.id
            val matchesQuery = query.isBlank() || 
                note.title.contains(query, ignoreCase = true) || 
                note.content.contains(query, ignoreCase = true)
            matchesFolder && matchesQuery
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectFolder(folder: Folder?) {
        _selectedFolder.value = folder
    }

    fun createFolder(name: String) {
        viewModelScope.launch {
            if (name.isNotBlank()) {
                repository.insertFolder(Folder(name = name))
            }
        }
    }

    fun deleteFolder(folder: Folder) {
        viewModelScope.launch {
            repository.deleteFolder(folder)
            // If the deleted folder was selected, reset selection to null (All)
            if (_selectedFolder.value?.id == folder.id) {
                _selectedFolder.value = null
            }
        }
    }

    fun saveNote(
        title: String,
        content: String,
        colorHex: String,
        isPinned: Boolean,
        id: Int? = null,
        folderId: Int? = null,
        mediaJson: String = "[]",
        isList: Boolean = false
    ) {
        viewModelScope.launch {
            if (title.isBlank() && content.isBlank()) return@launch

            val note = if (id != null) {
                Note(
                    id = id,
                    title = title,
                    content = content,
                    colorHex = colorHex,
                    isPinned = isPinned,
                    folderId = folderId,
                    mediaJson = mediaJson,
                    isList = isList
                )
            } else {
                Note(
                    title = title,
                    content = content,
                    colorHex = colorHex,
                    isPinned = isPinned,
                    folderId = folderId,
                    mediaJson = mediaJson,
                    isList = isList
                )
            }

            if (id != null) {
                repository.update(note)
            } else {
                repository.insert(note)
            }
        }
    }

    fun deleteNote(note: Note) {
        viewModelScope.launch {
            repository.delete(note)
        }
    }

    fun togglePin(note: Note) {
        viewModelScope.launch {
            repository.update(note.copy(isPinned = !note.isPinned))
        }
    }

    // --- Gemini AI Actions ---

    fun cleanListWithAI(rawText: String, onComplete: (String) -> Unit) {
        if (rawText.isBlank()) return
        viewModelScope.launch {
            _aiLoading.value = true
            _aiStatus.value = "AI তালিকা গোছাচ্ছে..."
            try {
                val cleanedText = GeminiService.convertMessyListToCleanList(rawText)
                onComplete(cleanedText)
            } catch (e: Exception) {
                onComplete("লিস্ট গোছাতে ব্যর্থ হয়েছে। অনুগ্রহ করে আবার চেষ্টা করুন।")
            } finally {
                _aiLoading.value = false
                _aiStatus.value = ""
            }
        }
    }

    fun transcribeAudioWithAI(audioBytes: ByteArray, mimeType: String, onComplete: (String) -> Unit) {
        viewModelScope.launch {
            _aiLoading.value = true
            _aiStatus.value = "ভয়েস নোট ট্রান্সক্রাইব করা হচ্ছে..."
            try {
                val transcription = GeminiService.transcribeAudio(audioBytes, mimeType)
                onComplete(transcription)
            } catch (e: Exception) {
                onComplete("ট্রান্সক্রিপশনে সমস্যা হয়েছে।")
            } finally {
                _aiLoading.value = false
                _aiStatus.value = ""
            }
        }
    }

    fun analyzeImageWithAI(bitmap: Bitmap, mode: String, onComplete: (String) -> Unit) {
        viewModelScope.launch {
            _aiLoading.value = true
            _aiStatus.value = when (mode) {
                "extract" -> "রসিদ/মেনু থেকে তথ্য নেয়া হচ্ছে..."
                "translate" -> "ছবি অনুবাদ করা হচ্ছে..."
                "summary" -> "সংক্ষিপ্তসার তৈরি হচ্ছে..."
                else -> "ছবি বিশ্লেষণ করা হচ্ছে..."
            }
            try {
                val result = GeminiService.analyzeImage(bitmap, mode)
                onComplete(result)
            } catch (e: Exception) {
                onComplete("ছবি বিশ্লেষণে ব্যর্থ হয়েছে।")
            } finally {
                _aiLoading.value = false
                _aiStatus.value = ""
            }
        }
    }
}
