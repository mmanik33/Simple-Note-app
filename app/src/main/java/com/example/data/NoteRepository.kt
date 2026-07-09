package com.example.data

import kotlinx.coroutines.flow.Flow

class NoteRepository(private val noteDao: NoteDao) {
    val allNotes: Flow<List<Note>> = noteDao.getAllNotes()
    val allFolders: Flow<List<Folder>> = noteDao.getAllFolders()

    suspend fun getNoteById(id: Int): Note? = noteDao.getNoteById(id)

    suspend fun insert(note: Note) = noteDao.insertNote(note)

    suspend fun update(note: Note) = noteDao.updateNote(note)

    suspend fun delete(note: Note) = noteDao.deleteNote(note)

    fun searchNotes(query: String): Flow<List<Note>> {
        val searchPattern = "%$query%"
        return noteDao.searchNotes(searchPattern)
    }

    suspend fun insertFolder(folder: Folder): Long = noteDao.insertFolder(folder)

    suspend fun deleteFolder(folder: Folder) = noteDao.deleteFolder(folder)

    fun getNotesByFolder(folderId: Int): Flow<List<Note>> = noteDao.getNotesByFolder(folderId)
}
