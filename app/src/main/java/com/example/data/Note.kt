package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "notes")
data class Note(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String,
    val content: String,
    val createdAt: Long = System.currentTimeMillis(),
    val colorHex: String = "#FFFFFF",
    val isPinned: Boolean = false,
    val folderId: Int? = null,
    val mediaJson: String = "[]", // List of media attachment objects as JSON
    val isList: Boolean = false  // If the note is formatted as a checkable shopping/to-do list
)
