package com.example.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.launch
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.data.Folder
import com.example.data.Note
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

// Pastel colors list for note backgrounds
val NoteColors = listOf(
    "#FFFFFF" to Color(0xFFFFFFFF), // Default White
    "#FFF0F5" to Color(0xFFFFF5F7), // Soft Rose
    "#E8F5E9" to Color(0xFFEAF9EB), // Soft Green
    "#E3F2FD" to Color(0xFFEBF6FF), // Soft Blue
    "#FFFDE7" to Color(0xFFFFFEE5), // Soft Yellow
    "#FFF3E0" to Color(0xFFFFF7EA), // Soft Orange
    "#F3E5F5" to Color(0xFFFAF0FC), // Soft Purple
    "#FFEBEE" to Color(0xFFFFECEF)  // Soft Coral/Red
)

// Maps a hex code to the appropriate compose Color depending on Light/Dark theme for a Frosted Glass look
fun getNoteColor(hex: String, isDarkTheme: Boolean): Color {
    val color = NoteColors.find { it.first == hex }?.second ?: Color(0xFFFFFFFF)
    return if (isDarkTheme) {
        Color(
            red = (color.red * 0.12f) + 0.04f,
            green = (color.green * 0.12f) + 0.04f,
            blue = (color.blue * 0.12f) + 0.04f,
            alpha = 0.65f
        )
    } else {
        color.copy(alpha = 0.45f)
    }
}

// Format note creation timestamp
fun formatNoteDate(timestamp: Long): String {
    val date = Date(timestamp)
    val sdf = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
    return sdf.format(date)
}

// Media Attachment representation
data class MediaAttachment(
    val id: String,
    val type: String, // "image", "audio", "video"
    val uriOrPath: String,
    val caption: String = ""
)

fun parseMediaJson(jsonStr: String?): List<MediaAttachment> {
    if (jsonStr.isNullOrBlank()) return emptyList()
    val list = mutableListOf<MediaAttachment>()
    try {
        val array = JSONArray(jsonStr)
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            list.add(
                MediaAttachment(
                    id = obj.optString("id", ""),
                    type = obj.optString("type", ""),
                    uriOrPath = obj.optString("uriOrPath", ""),
                    caption = obj.optString("caption", "")
                )
            )
        }
    } catch (e: Exception) {
        e.printStackTrace()
    }
    return list
}

fun serializeMediaList(list: List<MediaAttachment>): String {
    val array = JSONArray()
    for (item in list) {
        val obj = JSONObject().apply {
            put("id", item.id)
            put("type", item.type)
            put("uriOrPath", item.uriOrPath)
            put("caption", item.caption)
        }
        array.put(obj)
    }
    return array.toString()
}

// Helper to convert plain text into checklist format
fun convertTextToChecklist(text: String): String {
    if (text.isBlank()) return "• [ ] "
    return text.lines().map { line ->
        val trimmed = line.trim()
        if (trimmed.startsWith("• [ ] ") || trimmed.startsWith("• [x] ")) {
            line
        } else if (trimmed.startsWith("• ")) {
            "• [ ] " + trimmed.substring(2)
        } else if (trimmed.startsWith("[ ] ") || trimmed.startsWith("[x] ")) {
            "• " + trimmed
        } else {
            "• [ ] " + trimmed
        }
    }.joinToString("\n")
}

// Helper to toggle a checklist line
fun toggleLineChecked(content: String, lineIndex: Int): String {
    val lines = content.lines().toMutableList()
    if (lineIndex in lines.indices) {
        val line = lines[lineIndex]
        if (line.startsWith("• [ ] ")) {
            lines[lineIndex] = "• [x] " + line.substring(6)
        } else if (line.startsWith("• [x] ")) {
            lines[lineIndex] = "• [ ] " + line.substring(6)
        } else if (line.startsWith("[ ] ")) {
            lines[lineIndex] = "[x] " + line.substring(4)
        } else if (line.startsWith("[x] ")) {
            lines[lineIndex] = "[ ] " + line.substring(4)
        } else if (line.startsWith("• ")) {
            lines[lineIndex] = "• [x] " + line.substring(2)
        } else {
            lines[lineIndex] = "• [x] " + line
        }
    }
    return lines.joinToString("\n")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesScreen(
    viewModel: NotesViewModel,
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val allNotes by viewModel.notesState.collectAsState()
    val allFolders by viewModel.foldersState.collectAsState()
    val selectedFolder by viewModel.selectedFolder.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val aiLoading by viewModel.aiLoading.collectAsState()
    val aiStatus by viewModel.aiStatus.collectAsState()

    // Tab state: 0 = All Notes, 1 = Pinned Notes
    var selectedTab by remember { mutableIntStateOf(0) }

    // Folder Management State
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var newFolderNameInput by remember { mutableStateOf("") }

    // Filtered Notes
    val notes = remember(allNotes, selectedTab) {
        if (selectedTab == 1) {
            allNotes.filter { it.isPinned }
        } else {
            allNotes
        }
    }

    // Editor States
    var isEditorOpen by remember { mutableStateOf(false) }
    var currentEditId by remember { mutableStateOf<Int?>(null) }
    var noteTitleInput by remember { mutableStateOf("") }
    var noteContentInput by remember { mutableStateOf("") }
    var noteColorInput by remember { mutableStateOf("#FFFFFF") }
    var notePinnedInput by remember { mutableStateOf(false) }
    var noteFolderIdInput by remember { mutableStateOf<Int?>(null) }
    var noteIsListInput by remember { mutableStateOf(false) }
    var noteAttachmentsList by remember { mutableStateOf<List<MediaAttachment>>(emptyList()) }

    // Audio Recorder and Player states inside Editor
    var mediaRecorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var isRecordingAudio by remember { mutableStateOf(false) }
    var currentRecordFile by remember { mutableStateOf<File?>(null) }
    var audioTimerSeconds by remember { mutableStateOf(0) }

    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var playingAttachmentId by remember { mutableStateOf<String?>(null) }

    // Image Picker & Camera Launchers
    val takePictureLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        if (bitmap != null) {
            val file = File(context.filesDir, "img_${System.currentTimeMillis()}.jpg")
            try {
                FileOutputStream(file).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
                }
                val newAttachment = MediaAttachment(
                    id = UUID.randomUUID().toString(),
                    type = "image",
                    uriOrPath = file.absolutePath,
                    caption = "ক্যামেরা ছবি"
                )
                noteAttachmentsList = noteAttachmentsList + newAttachment
            } catch (e: Exception) {
                Toast.makeText(context, "ছবি সেভ করতে সমস্যা হয়েছে", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val pickImageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            try {
                val inputStream = context.contentResolver.openInputStream(uri)
                val bitmap = BitmapFactory.decodeStream(inputStream)
                val file = File(context.filesDir, "img_${System.currentTimeMillis()}.jpg")
                FileOutputStream(file).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
                }
                val newAttachment = MediaAttachment(
                    id = UUID.randomUUID().toString(),
                    type = "image",
                    uriOrPath = file.absolutePath,
                    caption = "গ্যালারি ছবি"
                )
                noteAttachmentsList = noteAttachmentsList + newAttachment
            } catch (e: Exception) {
                Toast.makeText(context, "ছবি যুক্ত করতে সমস্যা হয়েছে", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val pickVideoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val newAttachment = MediaAttachment(
                id = UUID.randomUUID().toString(),
                type = "video",
                uriOrPath = uri.toString(),
                caption = "ভিডিও ক্লিপ"
            )
            noteAttachmentsList = noteAttachmentsList + newAttachment
        }
    }

    // Permission check
    val requestPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val recordAudioGranted = permissions[Manifest.permission.RECORD_AUDIO] ?: false
        val cameraGranted = permissions[Manifest.permission.CAMERA] ?: false
        if (!recordAudioGranted && !cameraGranted) {
            Toast.makeText(context, "ক্যামেরা এবং অডিও রেকর্ডিং এর অনুমতি প্রয়োজন", Toast.LENGTH_LONG).show()
        }
    }

    fun checkAndRequestPermissions() {
        val audioPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
        val cameraPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
        if (audioPermission != PackageManager.PERMISSION_GRANTED || cameraPermission != PackageManager.PERMISSION_GRANTED) {
            requestPermissionLauncher.launch(
                arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
            )
        }
    }

    // Audio Timer
    LaunchedEffect(isRecordingAudio) {
        if (isRecordingAudio) {
            audioTimerSeconds = 0
            while (isRecordingAudio) {
                kotlinx.coroutines.delay(1000)
                audioTimerSeconds++
            }
        }
    }

    // Audio Recorder start / stop
    fun startAudioRecording() {
        checkAndRequestPermissions()
        try {
            val file = File(context.filesDir, "audio_${System.currentTimeMillis()}.3gp")
            currentRecordFile = file
            mediaRecorder = MediaRecorder().apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.THREE_GPP)
                setAudioEncoder(MediaRecorder.AudioEncoder.AMR_NB)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            isRecordingAudio = true
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(context, "রেকর্ডিং শুরু করতে ব্যর্থ হয়েছে", Toast.LENGTH_SHORT).show()
        }
    }

    fun stopAudioRecording() {
        try {
            mediaRecorder?.apply {
                stop()
                release()
            }
            mediaRecorder = null
            isRecordingAudio = false

            val file = currentRecordFile
            if (file != null && file.exists()) {
                val newAttachment = MediaAttachment(
                    id = UUID.randomUUID().toString(),
                    type = "audio",
                    uriOrPath = file.absolutePath,
                    caption = "রেকর্ড করা ভয়েস"
                )
                noteAttachmentsList = noteAttachmentsList + newAttachment
            }
        } catch (e: Exception) {
            e.printStackTrace()
            mediaRecorder = null
            isRecordingAudio = false
        }
    }

    // Audio play / stop
    fun playAudioAttachment(attachment: MediaAttachment) {
        try {
            mediaPlayer?.release()
            mediaPlayer = MediaPlayer().apply {
                setDataSource(attachment.uriOrPath)
                prepare()
                start()
                setOnCompletionListener {
                    playingAttachmentId = null
                }
            }
            playingAttachmentId = attachment.id
        } catch (e: Exception) {
            Toast.makeText(context, "অডিও প্লে করতে সমস্যা হয়েছে", Toast.LENGTH_SHORT).show()
        }
    }

    fun stopAudioAttachment() {
        mediaPlayer?.stop()
        mediaPlayer?.release()
        mediaPlayer = null
        playingAttachmentId = null
    }

    // Editor Reset/Close Helpers
    val closeEditor = {
        stopAudioAttachment()
        if (isRecordingAudio) {
            stopAudioRecording()
        }
        isEditorOpen = false
        currentEditId = null
        noteTitleInput = ""
        noteContentInput = ""
        noteColorInput = "#FFFFFF"
        notePinnedInput = false
        noteFolderIdInput = null
        noteIsListInput = false
        noteAttachmentsList = emptyList()
    }

    val openEditorForNew = {
        checkAndRequestPermissions()
        currentEditId = null
        noteTitleInput = ""
        noteContentInput = ""
        noteColorInput = "#FFFFFF"
        notePinnedInput = false
        noteFolderIdInput = selectedFolder?.id
        noteIsListInput = false
        noteAttachmentsList = emptyList()
        isEditorOpen = true
    }

    val openEditorForExisting = { note: Note ->
        checkAndRequestPermissions()
        currentEditId = note.id
        noteTitleInput = note.title
        noteContentInput = note.content
        noteColorInput = note.colorHex
        notePinnedInput = note.isPinned
        noteFolderIdInput = note.folderId
        noteIsListInput = note.isList
        noteAttachmentsList = parseMediaJson(note.mediaJson)
        isEditorOpen = true
    }

    if (isEditorOpen) {
        BackHandler {
            closeEditor()
        }
    }

    // Render Home Screen
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(if (isDarkTheme) Color(0xFF0F0E13) else Color(0xFFFAF8FF))
    ) {
        // Decorative Frosted Glass blobs
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (isDarkTheme) {
                drawCircle(
                    color = Color(0xFF3F51B5).copy(alpha = 0.15f),
                    radius = size.width * 0.45f,
                    center = androidx.compose.ui.geometry.Offset(size.width * 0.15f, size.height * 0.25f)
                )
                drawCircle(
                    color = Color(0xFFE91E63).copy(alpha = 0.12f),
                    radius = size.width * 0.4f,
                    center = androidx.compose.ui.geometry.Offset(size.width * 0.85f, size.height * 0.65f)
                )
            } else {
                drawCircle(
                    color = Color(0xFFEADDFF).copy(alpha = 0.65f),
                    radius = size.width * 0.55f,
                    center = androidx.compose.ui.geometry.Offset(size.width * 0.15f, size.height * 0.2f)
                )
                drawCircle(
                    color = Color(0xFFD3E4FF).copy(alpha = 0.65f),
                    radius = size.width * 0.45f,
                    center = androidx.compose.ui.geometry.Offset(size.width * 0.85f, size.height * 0.65f)
                )
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val width = maxWidth
            val columns = if (width < 600.dp) 1 else if (width < 900.dp) 2 else 3

            Scaffold(
                containerColor = Color.Transparent,
                topBar = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                    ) {
                        // Title Header Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.linearGradient(
                                                listOf(
                                                    MaterialTheme.colorScheme.primaryContainer,
                                                    MaterialTheme.colorScheme.secondaryContainer
                                                )
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "স",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }

                                Column {
                                    Text(
                                        text = "সহজ নোট",
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isDarkTheme) Color.White else Color(0xFF1C1B1F),
                                        modifier = Modifier.testTag("notes_title_text")
                                    )
                                    Text(
                                        text = "আপনার প্রতিদিনের খাতা",
                                        fontSize = 12.sp,
                                        color = (if (isDarkTheme) Color.LightGray else Color(0xFF49454F)).copy(alpha = 0.8f)
                                    )
                                }
                            }

                            // Quick settings icon
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(if (isDarkTheme) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.04f))
                                    .clickable {
                                        Toast.makeText(context, "সহজ নোট এ স্বাগতম!", Toast.LENGTH_SHORT).show()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.EditNote,
                                    contentDescription = "নোট বুক",
                                    tint = if (isDarkTheme) Color.LightGray else Color(0xFF49454F),
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }

                        // Folder Filter Chips
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            item {
                                FilterChip(
                                    selected = selectedFolder == null,
                                    onClick = { viewModel.selectFolder(null) },
                                    label = { Text("সব নোট") },
                                    leadingIcon = { Icon(Icons.Default.Notes, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                )
                            }

                            items(allFolders) { folder ->
                                var showMenu by remember { mutableStateOf(false) }
                                Box {
                                    FilterChip(
                                        selected = selectedFolder?.id == folder.id,
                                        onClick = { viewModel.selectFolder(folder) },
                                        label = { Text(folder.name) },
                                        leadingIcon = { Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                        trailingIcon = {
                                            IconButton(
                                                onClick = { showMenu = true },
                                                modifier = Modifier.size(16.dp)
                                            ) {
                                                Icon(Icons.Default.MoreVert, contentDescription = "মেনু", modifier = Modifier.size(12.dp))
                                            }
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    )

                                    DropdownMenu(
                                        expanded = showMenu,
                                        onDismissRequest = { showMenu = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("মুছে ফেলুন") },
                                            leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                                            onClick = {
                                                viewModel.deleteFolder(folder)
                                                showMenu = false
                                            }
                                        )
                                    }
                                }
                            }

                            item {
                                InputChip(
                                    selected = false,
                                    onClick = { showCreateFolderDialog = true },
                                    label = { Text("+ ফোল্ডার") },
                                    trailingIcon = { Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp)) }
                                )
                            }
                        }
                    }
                },
                floatingActionButton = {
                    FloatingActionButton(
                        onClick = { openEditorForNew() },
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .testTag("add_note_fab")
                            .navigationBarsPadding()
                            .padding(bottom = 60.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "নতুন নোট যোগ করুন",
                            modifier = Modifier.size(28.dp)
                        )
                    }
                },
                bottomBar = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                    ) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(80.dp),
                            color = (if (isDarkTheme) Color(0xFF1A191E) else Color(0xFFF3EDF7)).copy(alpha = 0.85f),
                            tonalElevation = 8.dp,
                            border = BorderStroke(
                                1.dp,
                                (if (isDarkTheme) Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.06f))
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 24.dp),
                                horizontalArrangement = Arrangement.SpaceAround,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BottomNavItem(
                                    selected = selectedTab == 0,
                                    onClick = { selectedTab = 0 },
                                    label = "সকল নোট",
                                    icon = Icons.Default.Menu,
                                    isDarkTheme = isDarkTheme
                                )

                                BottomNavItem(
                                    selected = selectedTab == 1,
                                    onClick = { selectedTab = 1 },
                                    label = "পিনড নোট",
                                    icon = Icons.Default.PushPin,
                                    isDarkTheme = isDarkTheme
                                )
                            }
                        }
                    }
                }
            ) { paddingValues ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .padding(horizontal = 20.dp)
                ) {
                    // Search Bar
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { viewModel.updateSearchQuery(it) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp)
                            .testTag("search_bar_input"),
                        placeholder = { Text("নোট খুঁজুন...") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "খুঁজুন",
                                tint = if (isDarkTheme) Color.LightGray else Color(0xFF49454F)
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                                    Icon(
                                        imageVector = Icons.Default.Clear,
                                        contentDescription = "পরিষ্কার করুন",
                                        tint = if (isDarkTheme) Color.LightGray else Color(0xFF49454F)
                                    )
                                }
                            }
                        },
                        shape = RoundedCornerShape(24.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = (if (isDarkTheme) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.6f)),
                            unfocusedContainerColor = (if (isDarkTheme) Color.White.copy(alpha = 0.04f) else Color.White.copy(alpha = 0.4f)),
                            focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                            unfocusedBorderColor = (if (isDarkTheme) Color.White.copy(alpha = 0.1f) else Color.Black.copy(alpha = 0.08f))
                        ),
                        singleLine = true
                    )

                    if (notes.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(bottom = 20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = (if (isDarkTheme) Color.White.copy(alpha = 0.04f) else Color.White.copy(alpha = 0.35f))
                                ),
                                shape = RoundedCornerShape(32.dp),
                                border = BorderStroke(
                                    1.dp,
                                    (if (isDarkTheme) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.5f))
                                )
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(32.dp)
                                ) {
                                    Surface(
                                        modifier = Modifier
                                            .size(80.dp)
                                            .padding(bottom = 16.dp),
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Outlined.EditNote,
                                                contentDescription = null,
                                                modifier = Modifier.size(44.dp),
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                    Text(
                                        text = if (searchQuery.isNotEmpty()) "কোনো মিল পাওয়া যায়নি" else "কোনো নোট নেই!",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isDarkTheme) Color.White else Color(0xFF1C1B1F)
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = if (searchQuery.isNotEmpty()) "অন্য কোনো শব্দ দিয়ে চেষ্টা করুন" else "নতুন নোট লিখতে নিচের + বাটনে চাপ দিন",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = (if (isDarkTheme) Color.LightGray else Color(0xFF49454F)).copy(alpha = 0.8f),
                                        modifier = Modifier.align(Alignment.CenterHorizontally)
                                    )
                                }
                            }
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(columns),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentPadding = PaddingValues(top = 8.dp, bottom = 120.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            items(notes, key = { it.id }) { note ->
                                NoteCard(
                                    note = note,
                                    isDarkTheme = isDarkTheme,
                                    folders = allFolders,
                                    onCardClick = { openEditorForExisting(note) },
                                    onDeleteClick = { viewModel.deleteNote(note) },
                                    onPinClick = { viewModel.togglePin(note) },
                                    onToggleChecklistLine = { lineIndex ->
                                        val newContent = toggleLineChecked(note.content, lineIndex)
                                        viewModel.saveNote(
                                            title = note.title,
                                            content = newContent,
                                            colorHex = note.colorHex,
                                            isPinned = note.isPinned,
                                            id = note.id,
                                            folderId = note.folderId,
                                            mediaJson = note.mediaJson,
                                            isList = note.isList
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // --- Create Folder Dialog ---
        if (showCreateFolderDialog) {
            AlertDialog(
                onDismissRequest = { showCreateFolderDialog = false },
                title = { Text("নতুন ফোল্ডার তৈরি করুন") },
                text = {
                    OutlinedTextField(
                        value = newFolderNameInput,
                        onValueChange = { newFolderNameInput = it },
                        placeholder = { Text("ফোল্ডারের নাম...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (newFolderNameInput.isNotBlank()) {
                                viewModel.createFolder(newFolderNameInput)
                                newFolderNameInput = ""
                                showCreateFolderDialog = false
                            }
                        }
                    ) {
                        Text("তৈরি করুন")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showCreateFolderDialog = false }) {
                        Text("বাতিল")
                    }
                }
            )
        }

        // --- Note Editor Overlay ---
        AnimatedVisibility(
            visible = isEditorOpen,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (isDarkTheme) Color(0xFF0F0E13) else Color(0xFFFAF8FF)),
                color = if (isDarkTheme) Color(0xFF0F0E13) else Color(0xFFFAF8FF)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // Back blooms
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        if (isDarkTheme) {
                            drawCircle(
                                color = Color(0xFFE91E63).copy(alpha = 0.12f),
                                radius = size.width * 0.45f,
                                center = androidx.compose.ui.geometry.Offset(size.width * 0.85f, size.height * 0.25f)
                            )
                        } else {
                            drawCircle(
                                color = Color(0xFFEADDFF).copy(alpha = 0.5f),
                                radius = size.width * 0.55f,
                                center = androidx.compose.ui.geometry.Offset(size.width * 0.85f, size.height * 0.25f)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(16.dp)
                    ) {
                        // Editor Toolbar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { closeEditor() },
                                modifier = Modifier
                                    .testTag("cancel_note_button")
                                    .clip(CircleShape)
                                    .background(if (isDarkTheme) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.04f))
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ArrowBack,
                                    contentDescription = "পিছনে যান",
                                    tint = if (isDarkTheme) Color.LightGray else Color(0xFF49454F)
                                )
                            }

                            Text(
                                text = if (currentEditId == null) "নতুন নোট" else "সম্পাদনা করুন",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (isDarkTheme) Color.White else Color(0xFF1C1B1F)
                            )

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                IconButton(
                                    onClick = { notePinnedInput = !notePinnedInput },
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (isDarkTheme) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.04f))
                                ) {
                                    Icon(
                                        imageVector = if (notePinnedInput) Icons.Default.PushPin else Icons.Outlined.PushPin,
                                        contentDescription = "পিন করুন",
                                        tint = if (notePinnedInput) MaterialTheme.colorScheme.primary else (if (isDarkTheme) Color.LightGray else Color(0xFF49454F))
                                    )
                                }

                                Button(
                                    onClick = {
                                        viewModel.saveNote(
                                            title = noteTitleInput,
                                            content = noteContentInput,
                                            colorHex = noteColorInput,
                                            isPinned = notePinnedInput,
                                            id = currentEditId,
                                            folderId = noteFolderIdInput,
                                            mediaJson = serializeMediaList(noteAttachmentsList),
                                            isList = noteIsListInput
                                        )
                                        closeEditor()
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.testTag("save_note_button")
                                ) {
                                    Text("সেভ")
                                }
                            }
                        }

                        // Folder assignment dropdown / select
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "ফোল্ডার:",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                color = if (isDarkTheme) Color.LightGray else Color(0xFF49454F)
                            )

                            var showFolderSelectMenu by remember { mutableStateOf(false) }
                            val currentFolderObj = allFolders.find { it.id == noteFolderIdInput }

                            Box {
                                AssistChip(
                                    onClick = { showFolderSelectMenu = true },
                                    label = { Text(currentFolderObj?.name ?: "কোনো ফোল্ডার নেই") },
                                    leadingIcon = { Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null) }
                                )

                                DropdownMenu(
                                    expanded = showFolderSelectMenu,
                                    onDismissRequest = { showFolderSelectMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("কোনো ফোল্ডার নেই") },
                                        onClick = {
                                            noteFolderIdInput = null
                                            showFolderSelectMenu = false
                                        }
                                    )
                                    allFolders.forEach { folder ->
                                        DropdownMenuItem(
                                            text = { Text(folder.name) },
                                            onClick = {
                                                noteFolderIdInput = folder.id
                                                showFolderSelectMenu = false
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // Note Colors & Checklist Toggle
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                NoteColors.forEach { (hex, rawColor) ->
                                    val isSelected = noteColorInput == hex
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(rawColor)
                                            .border(
                                                width = if (isSelected) 2.5.dp else 1.dp,
                                                color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Gray.copy(alpha = 0.4f),
                                                shape = CircleShape
                                            )
                                            .clickable { noteColorInput = hex }
                                    )
                                }
                            }

                            // Interactive Checklist Toggle
                            AssistChip(
                                onClick = {
                                    noteIsListInput = !noteIsListInput
                                    if (noteIsListInput) {
                                        noteContentInput = convertTextToChecklist(noteContentInput)
                                    }
                                },
                                label = { Text(if (noteIsListInput) "চেকলিস্ট সক্রিয়" else "চেকলিস্ট অন করুন") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (noteIsListInput) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                colors = AssistChipDefaults.assistChipColors(
                                    leadingIconContentColor = if (noteIsListInput) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }

                        // --- Rich Text Format Toolbar ---
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = (if (isDarkTheme) Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.03f)),
                            border = BorderStroke(1.dp, (if (isDarkTheme) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f)))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(onClick = { noteContentInput += "**বোল্ড**" }) {
                                        Icon(Icons.Default.FormatBold, contentDescription = "বোল্ড")
                                    }
                                    IconButton(onClick = { noteContentInput += "*ইটালিক*" }) {
                                        Icon(Icons.Default.FormatItalic, contentDescription = "ইটালিক")
                                    }
                                    IconButton(onClick = { noteContentInput += "<u>আন্ডারলাইন</u>" }) {
                                        Icon(Icons.Default.FormatUnderlined, contentDescription = "আন্ডারলাইন")
                                    }
                                    IconButton(onClick = { noteContentInput += "\n• " }) {
                                        Icon(Icons.Default.FormatListBulleted, contentDescription = "বুলেট পয়েন্ট")
                                    }
                                }

                                // AI Auto-Format List Button
                                Button(
                                    onClick = {
                                        viewModel.cleanListWithAI(noteContentInput) { result ->
                                            noteContentInput = result
                                            noteIsListInput = true
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("AI তালিকা গোছান", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        // Editable Note Preview Card
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            colors = CardDefaults.cardColors(
                                containerColor = getNoteColor(noteColorInput, isDarkTheme)
                            ),
                            shape = RoundedCornerShape(24.dp),
                            border = BorderStroke(
                                1.dp,
                                if (isDarkTheme) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.6f)
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(16.dp)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                // Title Input
                                TextField(
                                    value = noteTitleInput,
                                    onValueChange = { noteTitleInput = it },
                                    placeholder = {
                                        Text(
                                            "শিরোনাম...",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = (if (isDarkTheme) Color.LightGray else Color.Gray).copy(alpha = 0.7f)
                                        )
                                    },
                                    textStyle = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = if (isDarkTheme) Color.White else Color.Black
                                    ),
                                    colors = TextFieldDefaults.colors(
                                        focusedContainerColor = Color.Transparent,
                                        unfocusedContainerColor = Color.Transparent,
                                        focusedIndicatorColor = Color.Transparent,
                                        unfocusedIndicatorColor = Color.Transparent,
                                        cursorColor = MaterialTheme.colorScheme.primary
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true
                                )

                                HorizontalDivider(
                                    color = (if (isDarkTheme) Color.White else Color.Black).copy(alpha = 0.1f),
                                    modifier = Modifier.padding(vertical = 8.dp)
                                )

                                // Text Content Area
                                TextField(
                                    value = noteContentInput,
                                    onValueChange = { noteContentInput = it },
                                    placeholder = {
                                        Text(
                                            "এখানে আপনার নোট লিখুন...",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = (if (isDarkTheme) Color.LightGray else Color.Gray).copy(alpha = 0.7f)
                                        )
                                    },
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        color = if (isDarkTheme) Color.White else Color.Black
                                    ),
                                    colors = TextFieldDefaults.colors(
                                        focusedContainerColor = Color.Transparent,
                                        unfocusedContainerColor = Color.Transparent,
                                        focusedIndicatorColor = Color.Transparent,
                                        unfocusedIndicatorColor = Color.Transparent,
                                        cursorColor = MaterialTheme.colorScheme.primary
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 120.dp)
                                )

                                // --- Attachments Previews Inside Editor ---
                                if (noteAttachmentsList.isNotEmpty()) {
                                    Text(
                                        text = "যুক্ত ফাইলসমূহ:",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = if (isDarkTheme) Color.LightGray else Color.DarkGray,
                                        modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)
                                    )

                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        noteAttachmentsList.forEach { attachment ->
                                            Card(
                                                modifier = Modifier.fillMaxWidth(),
                                                colors = CardDefaults.cardColors(
                                                    containerColor = (if (isDarkTheme) Color.Black.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.5f))
                                                ),
                                                shape = RoundedCornerShape(12.dp),
                                                border = BorderStroke(1.dp, Color.Gray.copy(alpha = 0.2f))
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        modifier = Modifier.weight(1f)
                                                    ) {
                                                        when (attachment.type) {
                                                            "image" -> {
                                                                Box(modifier = Modifier.size(50.dp)) {
                                                                    AsyncImage(
                                                                        model = attachment.uriOrPath,
                                                                        contentDescription = null,
                                                                        contentScale = ContentScale.Crop,
                                                                        modifier = Modifier
                                                                            .fillMaxSize()
                                                                            .clip(RoundedCornerShape(8.dp))
                                                                            .clickable {
                                                                                Toast
                                                                                    .makeText(context, "ছবি খোলা হচ্ছে...", Toast.LENGTH_SHORT)
                                                                                    .show()
                                                                            }
                                                                    )
                                                                }
                                                                Spacer(modifier = Modifier.width(8.dp))
                                                                Column {
                                                                    Text("ছবি ফাইল", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                                                    // Image vision shortcut action buttons
                                                                    Row(
                                                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                                        modifier = Modifier.padding(top = 4.dp)
                                                                    ) {
                                                                        Text(
                                                                            text = "AI বিশ্লেষণ:",
                                                                            fontSize = 10.sp,
                                                                            fontWeight = FontWeight.Bold,
                                                                            color = MaterialTheme.colorScheme.primary
                                                                        )
                                                                        Text(
                                                                            text = "তথ্য নিন",
                                                                            fontSize = 10.sp,
                                                                            fontWeight = FontWeight.Bold,
                                                                            color = Color.Blue,
                                                                            modifier = Modifier
                                                                                .clickable {
                                                                                    val bitmap = BitmapFactory.decodeFile(attachment.uriOrPath)
                                                                                    if (bitmap != null) {
                                                                                        viewModel.analyzeImageWithAI(bitmap, "extract") { res ->
                                                                                            noteContentInput += "\n\n--- AI রসিদ/মেনু তথ্য ---\n$res"
                                                                                        }
                                                                                    }
                                                                                }
                                                                                .padding(horizontal = 4.dp)
                                                                        )
                                                                        Text(
                                                                            text = "অনুবাদ",
                                                                            fontSize = 10.sp,
                                                                            fontWeight = FontWeight.Bold,
                                                                            color = Color.Blue,
                                                                            modifier = Modifier
                                                                                .clickable {
                                                                                    val bitmap = BitmapFactory.decodeFile(attachment.uriOrPath)
                                                                                    if (bitmap != null) {
                                                                                        viewModel.analyzeImageWithAI(bitmap, "translate") { res ->
                                                                                            noteContentInput += "\n\n--- AI ছবি অনুবাদ ---\n$res"
                                                                                        }
                                                                                    }
                                                                                }
                                                                                .padding(horizontal = 4.dp)
                                                                        )
                                                                        Text(
                                                                            text = "সংক্ষিপ্তসার",
                                                                            fontSize = 10.sp,
                                                                            fontWeight = FontWeight.Bold,
                                                                            color = Color.Blue,
                                                                            modifier = Modifier
                                                                                .clickable {
                                                                                    val bitmap = BitmapFactory.decodeFile(attachment.uriOrPath)
                                                                                    if (bitmap != null) {
                                                                                        viewModel.analyzeImageWithAI(bitmap, "summary") { res ->
                                                                                            noteContentInput += "\n\n--- AI ছবি সংক্ষিপ্তসার ---\n$res"
                                                                                        }
                                                                                    }
                                                                                }
                                                                                .padding(horizontal = 4.dp)
                                                                        )
                                                                    }
                                                                }
                                                            }
                                                            "audio" -> {
                                                                val isPlaying = playingAttachmentId == attachment.id
                                                                IconButton(
                                                                    onClick = {
                                                                        if (isPlaying) {
                                                                            stopAudioAttachment()
                                                                        } else {
                                                                            playAudioAttachment(attachment)
                                                                        }
                                                                    }
                                                                ) {
                                                                    Icon(
                                                                        imageVector = if (isPlaying) Icons.Default.StopCircle else Icons.Default.PlayCircle,
                                                                        contentDescription = null,
                                                                        tint = MaterialTheme.colorScheme.primary,
                                                                        modifier = Modifier.size(36.dp)
                                                                    )
                                                                }
                                                                Spacer(modifier = Modifier.width(8.dp))
                                                                Column {
                                                                    Text("ভয়েস রেকর্ড", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                                                    // Audio transcription option
                                                                    Text(
                                                                        text = "🎙️ AI ট্রান্সক্রাইব করুন",
                                                                        fontSize = 10.sp,
                                                                        fontWeight = FontWeight.Bold,
                                                                        color = Color(0xFF00796B),
                                                                        modifier = Modifier
                                                                            .clickable {
                                                                                try {
                                                                                    val fileBytes = File(attachment.uriOrPath).readBytes()
                                                                                    viewModel.transcribeAudioWithAI(fileBytes, "audio/3gpp") { trans ->
                                                                                        noteContentInput += "\n\n--- অডিও ট্রান্সক্রিপশন ---\n$trans"
                                                                                    }
                                                                                } catch (e: Exception) {
                                                                                    Toast.makeText(context, "ফাইল পড়তে সমস্যা হয়েছে", Toast.LENGTH_SHORT).show()
                                                                                }
                                                                            }
                                                                            .padding(top = 4.dp)
                                                                    )
                                                                }
                                                            }
                                                            "video" -> {
                                                                Icon(
                                                                    imageVector = Icons.Default.VideoFile,
                                                                    contentDescription = null,
                                                                    tint = MaterialTheme.colorScheme.secondary,
                                                                    modifier = Modifier.size(36.dp)
                                                                )
                                                                Spacer(modifier = Modifier.width(8.dp))
                                                                Column {
                                                                    Text("ভিডিও ক্লিপ", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                                                    Text(
                                                                        text = "ভিডিও প্লে করুন",
                                                                        fontSize = 10.sp,
                                                                        color = Color.Blue,
                                                                        modifier = Modifier.clickable {
                                                                            try {
                                                                                val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                                                                                    setDataAndType(Uri.parse(attachment.uriOrPath), "video/*")
                                                                                    addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                                                }
                                                                                context.startActivity(intent)
                                                                            } catch (e: Exception) {
                                                                                Toast.makeText(context, "ভিডিও প্লে করার মতো অ্যাপ পাওয়া যায়নি", Toast.LENGTH_SHORT).show()
                                                                            }
                                                                        }
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }

                                                    IconButton(
                                                        onClick = {
                                                            noteAttachmentsList = noteAttachmentsList.filter { it.id != attachment.id }
                                                        }
                                                    ) {
                                                        Icon(Icons.Default.Close, contentDescription = "মুছে ফেলুন", modifier = Modifier.size(18.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(24.dp))
                                Text(
                                    text = "${noteContentInput.length} অক্ষর",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = (if (isDarkTheme) Color.LightGray else Color.DarkGray).copy(alpha = 0.5f),
                                    modifier = Modifier.align(Alignment.End)
                                )
                            }
                        }

                        // --- Media Action Controls (Camera, Audio Recorder, Picker) ---
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp)
                        ) {
                            if (isRecordingAudio) {
                                // Live voice recording animation and duration card
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 8.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier
                                                    .size(12.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.Red)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "ভয়েস রেকর্ড হচ্ছে... (${audioTimerSeconds}s)",
                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp
                                            )
                                        }

                                        Button(
                                            onClick = { stopAudioRecording() },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color.Red, contentColor = Color.White),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                        ) {
                                            Text("বন্ধ করুন", fontSize = 12.sp)
                                        }
                                    }
                                }
                            }

                            // Horizontal attach options row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { takePictureLauncher.launch() },
                                    modifier = Modifier
                                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f), CircleShape)
                                        .size(44.dp)
                                ) {
                                    Icon(Icons.Default.PhotoCamera, contentDescription = "ক্যামেরা", tint = MaterialTheme.colorScheme.primary)
                                }

                                IconButton(
                                    onClick = { pickImageLauncher.launch("image/*") },
                                    modifier = Modifier
                                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f), CircleShape)
                                        .size(44.dp)
                                ) {
                                    Icon(Icons.Default.Photo, contentDescription = "গ্যালারি", tint = MaterialTheme.colorScheme.primary)
                                }

                                IconButton(
                                    onClick = { startAudioRecording() },
                                    modifier = Modifier
                                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f), CircleShape)
                                        .size(44.dp)
                                ) {
                                    Icon(Icons.Default.Mic, contentDescription = "ভয়েস রেকর্ড", tint = MaterialTheme.colorScheme.primary)
                                }

                                IconButton(
                                    onClick = { pickVideoLauncher.launch("video/*") },
                                    modifier = Modifier
                                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f), CircleShape)
                                        .size(44.dp)
                                ) {
                                    Icon(Icons.Default.VideoCall, contentDescription = "ভিডিও", tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }
        }

        // --- Global AI Loading Overlay ---
        if (aiLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.5f))
                    .clickable(enabled = false) {},
                contentAlignment = Alignment.Center
            ) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isDarkTheme) Color(0xFF1E1E24) else Color.White
                    ),
                    modifier = Modifier.padding(32.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = aiStatus,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = if (isDarkTheme) Color.White else Color.Black
                        )
                    }
                }
            }
        }
    }
}

// Bottom tab navigation item
@Composable
fun BottomNavItem(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isDarkTheme: Boolean
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(vertical = 8.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .width(64.dp)
                .height(32.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    if (selected) {
                        if (isDarkTheme) Color.White.copy(alpha = 0.12f) else Color(0xFFEADDFF)
                    } else {
                        Color.Transparent
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) {
                    if (isDarkTheme) Color.White else Color(0xFF21005D)
                } else {
                    if (isDarkTheme) Color.LightGray.copy(alpha = 0.6f) else Color(0xFF49454F)
                }
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) {
                if (isDarkTheme) Color.White else Color(0xFF1D192B)
            } else {
                if (isDarkTheme) Color.LightGray.copy(alpha = 0.6f) else Color(0xFF49454F)
            }
        )
    }
}

@Composable
fun NoteCard(
    note: Note,
    isDarkTheme: Boolean,
    folders: List<Folder>,
    onCardClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onPinClick: () -> Unit,
    onToggleChecklistLine: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val folderObj = remember(folders, note.folderId) { folders.find { it.id == note.folderId } }
    val mediaList = remember(note.mediaJson) { parseMediaJson(note.mediaJson) }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("note_item_card_${note.id}")
            .clickable { onCardClick() },
        colors = CardDefaults.cardColors(
            containerColor = getNoteColor(note.colorHex, isDarkTheme)
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (isDarkTheme) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.65f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        shape = RoundedCornerShape(24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (note.title.isNotBlank()) note.title else "শিরোনামহীন",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (isDarkTheme) Color.White else Color(0xFF1C1B1F)
                    )

                    if (folderObj != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 2.dp)
                        ) {
                            Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.size(11.dp), tint = Color.Gray)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(folderObj.name, fontSize = 10.sp, color = Color.Gray, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Row {
                    IconButton(
                        onClick = onPinClick,
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("pin_note_button_${note.id}")
                    ) {
                        Icon(
                            imageVector = if (note.isPinned) Icons.Default.PushPin else Icons.Outlined.PushPin,
                            contentDescription = if (note.isPinned) "পিন সরান" else "পিন করুন",
                            tint = if (note.isPinned) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                (if (isDarkTheme) Color.LightGray else Color(0xFF49454F)).copy(alpha = 0.5f)
                            },
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    IconButton(
                        onClick = onDeleteClick,
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("delete_note_button_${note.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "মুছে ফেলুন",
                            tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Body Display - support checklist layout or regular rich markdown formatted text
            if (note.isList) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val lines = note.content.lines()
                    lines.take(5).forEachIndexed { index, line ->
                        val trimmed = line.trim()
                        val isChecked = trimmed.startsWith("• [x] ") || trimmed.startsWith("[x] ")
                        val displayText = when {
                            trimmed.startsWith("• [ ] ") -> trimmed.substring(6)
                            trimmed.startsWith("• [x] ") -> trimmed.substring(6)
                            trimmed.startsWith("[ ] ") -> trimmed.substring(4)
                            trimmed.startsWith("[x] ") -> trimmed.substring(4)
                            trimmed.startsWith("• ") -> trimmed.substring(2)
                            else -> trimmed
                        }

                        if (trimmed.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onToggleChecklistLine(index) }
                            ) {
                                Icon(
                                    imageVector = if (isChecked) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                    contentDescription = null,
                                    tint = if (isChecked) MaterialTheme.colorScheme.primary else Color.Gray,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = parseMarkdown(displayText),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        textDecoration = if (isChecked) TextDecoration.LineThrough else TextDecoration.None,
                                        fontStyle = if (isChecked) FontStyle.Italic else FontStyle.Normal
                                    ),
                                    color = (if (isDarkTheme) Color.LightGray else Color(0xFF49454F)).copy(alpha = if (isChecked) 0.5f else 0.9f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    if (lines.size > 5) {
                        Text(
                            text = "... আরও ${lines.size - 5}টি কাজ",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                            modifier = Modifier.padding(start = 26.dp, top = 2.dp)
                        )
                    }
                }
            } else {
                Text(
                    text = parseMarkdown(if (note.content.isNotBlank()) note.content else "কোনো তথ্য লেখা হয়নি।"),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    color = (if (isDarkTheme) Color.LightGray else Color(0xFF49454F)).copy(alpha = 0.9f)
                )
            }

            // Attached Media Thumbnails list inside note card on home screen
            if (mediaList.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    mediaList.take(4).forEach { media ->
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black.copy(alpha = 0.1f)),
                            contentAlignment = Alignment.Center
                        ) {
                            when (media.type) {
                                "image" -> {
                                    AsyncImage(
                                        model = media.uriOrPath,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                "audio" -> {
                                    Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                }
                                "video" -> {
                                    Icon(Icons.Default.VideoCall, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.secondary)
                                }
                            }
                        }
                    }
                    if (mediaList.size > 4) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("+${mediaList.size - 4}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formatNoteDate(note.createdAt),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = (if (isDarkTheme) Color.LightGray else Color(0xFF79747E)).copy(alpha = 0.7f)
                )

                if (note.isPinned) {
                    Box(
                        modifier = Modifier
                            .background(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f),
                                shape = RoundedCornerShape(6.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "পিনড",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }
    }
}
