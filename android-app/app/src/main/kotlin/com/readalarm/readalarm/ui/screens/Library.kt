package com.readalarm.readalarm.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.AlarmAdd
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.LocalLibrary
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readalarm.readalarm.AppState
import com.readalarm.readalarm.data.logEvent
import com.readalarm.readalarm.model.BookInfo
import com.readalarm.readalarm.model.relativeDay
import com.readalarm.readalarm.services.BookExtractor
import com.readalarm.readalarm.services.BookImportException
import com.readalarm.readalarm.ui.AppCard
import com.readalarm.readalarm.ui.AppColors
import com.readalarm.readalarm.ui.BodyText
import com.readalarm.readalarm.ui.BookCover
import com.readalarm.readalarm.ui.Gap
import com.readalarm.readalarm.ui.IconBadge
import com.readalarm.readalarm.ui.LocalNav
import com.readalarm.readalarm.ui.LocalState
import com.readalarm.readalarm.ui.MutedText
import com.readalarm.readalarm.ui.NavyHeader
import com.readalarm.readalarm.ui.PrimaryButton
import com.readalarm.readalarm.ui.ProgressBar
import com.readalarm.readalarm.ui.Title
import com.readalarm.readalarm.ui.VGap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Library: books, progress, import, rename, delete. */
@Composable
fun LibraryScreen() {
    val state = LocalState.current
    val nav = LocalNav.current
    var importing by remember { mutableStateOf(false) }
    var actionFor by remember { mutableStateOf<BookInfo?>(null) }
    var renaming by remember { mutableStateOf<BookInfo?>(null) }
    var deleting by remember { mutableStateOf<BookInfo?>(null) }
    fun startImport() {
        if (!state.canAddBook) nav.paywall() else importing = true
    }

    Column(Modifier.fillMaxSize()) {
        NavyHeader("Library", trailing = {
            IconButton(onClick = ::startImport) { Icon(Icons.Rounded.AddCircle, "Add book", tint = AppColors.orange, modifier = Modifier.padding(2.dp)) }
        })
        if (state.books.isEmpty()) {
            Column(
                Modifier.weight(1f).fillMaxWidth().padding(32.dp),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                IconBadge(Icons.Rounded.LocalLibrary, 96.dp)
                VGap(20.dp)
                BodyText("Your library is empty. Add a PDF or EPUB to start.", center = true)
                VGap(20.dp)
                PrimaryButton("Add a book", onClick = ::startImport)
            }
        } else {
            LazyColumn(
                Modifier.weight(1f), contentPadding = PaddingValues(16.dp, 20.dp, 16.dp, 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(state.books, key = { it.id }) { book ->
                    BookRow(
                        book,
                        onClick = { actionFor = book },
                        onSetAlarm = { nav.editAlarm(book = book) },
                        onRename = { renaming = book },
                        onDelete = { deleting = book },
                    )
                }
                item {
                    if (!state.isPremium) {
                        MutedText("${state.books.size} of ${AppState.FREE_BOOK_LIMIT} free books used", Modifier.fillMaxWidth(), center = true)
                    }
                }
            }
        }
        AdBannerSlot()
    }

    if (importing) ImportSheet { importing = false }
    actionFor?.let { book -> BookActionSheet(book) { actionFor = null } }
    renaming?.let { book ->
        var title by remember { mutableStateOf(book.title) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Rename book") },
            text = { OutlinedTextField(title, { title = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    if (title.isNotBlank()) state.renameBook(book, title.trim())
                    renaming = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } },
        )
    }
    deleting?.let { book ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete book?") },
            text = { Text("\"${book.title}\", your progress and any alarms for it will be removed.") },
            confirmButton = {
                TextButton(onClick = {
                    state.deleteBook(book)
                    deleting = null
                }) { Text("Delete", color = AppColors.orangeDark) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun BookRow(book: BookInfo, onClick: () -> Unit, onSetAlarm: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit) {
    val pct = (book.progress * 100).toInt()
    var menu by remember { mutableStateOf(false) }
    AppCard(padding = 14.dp, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BookCover(book, 52.dp)
            Gap(14.dp)
            Column(Modifier.weight(1f)) {
                Text(book.title, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = AppColors.textPrimary)
                VGap(2.dp)
                Text("${book.author}  •  ${book.format}", fontSize = 13.sp, color = AppColors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                VGap(8.dp)
                ProgressBar(book.progress)
                VGap(4.dp)
                MutedText(if (book.lastReadAt == null) "$pct%  •  Not started" else "$pct%  •  ${relativeDay(book.lastReadAt)}")
            }
            Column {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Book options", tint = AppColors.textMuted) }
                DropdownMenu(menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Set an alarm") }, onClick = { menu = false; onSetAlarm() })
                    DropdownMenuItem(text = { Text("Rename") }, onClick = { menu = false; onRename() })
                    DropdownMenuItem(text = { Text("Delete") }, onClick = { menu = false; onDelete() })
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BookActionSheet(book: BookInfo, onClose: () -> Unit) {
    val nav = LocalNav.current
    val started = book.position > 0 && !book.isFinished
    val where = listOfNotNull("${(book.progress * 100).toInt()}% read", book.chapter.ifEmpty { null }).joinToString("  •  ")
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = AppColors.cream) {
        Column(Modifier.padding(24.dp, 0.dp, 24.dp, 24.dp).navigationBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BookCover(book, 48.dp)
                Gap(14.dp)
                Column(Modifier.weight(1f)) {
                    Text(book.title, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = AppColors.textPrimary)
                    MutedText(where, size = 13)
                }
            }
            VGap(20.dp)
            PrimaryButton(if (started) "Continue reading" else "Start reading", icon = Icons.Rounded.PlayArrow) {
                onClose()
                nav.read(book)
            }
            VGap(12.dp)
            OrangeOutlinedButton("Set an alarm", Icons.Rounded.AlarmAdd) {
                onClose()
                nav.editAlarm(book = book)
            }
            TextButton(onClick = onClose, Modifier.fillMaxWidth()) { Text("Cancel", color = AppColors.textSecondary) }
        }
    }
}

@Composable
fun OrangeOutlinedButton(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick, Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.4.dp, AppColors.orange),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = AppColors.orange),
    ) {
        if (icon != null) {
            Icon(icon, null)
            Gap(8.dp)
        }
        Text(label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    }
}

private enum class Stage { PICK, EXTRACTING, DONE, FAILED }

private const val MAX_BYTES = 100L * 1024 * 1024

/** Import: pick a PDF or EPUB, extract its text in the background, add it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportSheet(onClose: () -> Unit) {
    val state = LocalState.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var stage by remember { mutableStateOf(Stage.PICK) }
    var progress by remember { mutableFloatStateOf(0f) }
    var book by remember { mutableStateOf<BookInfo?>(null) }
    var error by remember { mutableStateOf("") }

    fun extract(uri: Uri) {
        stage = Stage.EXTRACTING
        progress = 0f
        scope.launch {
            try {
                val (name, extracted, format) = withContext(Dispatchers.IO) {
                    val resolver = context.contentResolver
                    var name = "Book"
                    var size = -1L
                    resolver.query(uri, null, null, null, null)?.use { c ->
                        if (c.moveToFirst()) {
                            c.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { name = c.getString(it) ?: name }
                            c.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 && !c.isNull(it) }?.let { size = c.getLong(it) }
                        }
                    }
                    if (size > MAX_BYTES) throw BookImportException("This file is over 100 MB. Choose a smaller one.")
                    val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw BookImportException("This file couldn't be opened.")
                    // By content: the picker's type and the name can be wrong.
                    val format = when {
                        bytes.size > 4 && String(bytes, 0, 4, Charsets.ISO_8859_1) == "%PDF" -> "PDF"
                        bytes.size > 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte() -> "EPUB"
                        name.endsWith(".pdf", true) -> "PDF"
                        else -> throw BookImportException("Choose a PDF or EPUB file.")
                    }
                    val result = BookExtractor.extract(context, bytes, format) { p -> scope.launch { progress = p } }
                    Triple(name, result, format)
                }
                val id = withContext(Dispatchers.IO) { state.saveExtracted(extracted) }
                book = state.addExtractedBook(id, name, format, extracted)
                stage = Stage.DONE
            } catch (e: BookImportException) {
                error = e.message.orEmpty()
                stage = Stage.FAILED
                logEvent("Import failed: $error")
            } catch (e: Throwable) {
                error = "Something went wrong reading this file. (${e.javaClass.simpleName})"
                stage = Stage.FAILED
                logEvent("ERROR import failed: ${e.javaClass.simpleName} ${e.message}")
            }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) extract(uri) }

    ModalBottomSheet(
        onDismissRequest = { if (stage != Stage.EXTRACTING) onClose() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { stage != Stage.EXTRACTING }),
        containerColor = AppColors.cream,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(24.dp, 0.dp, 24.dp, 24.dp).navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (stage) {
                Stage.PICK -> {
                    Title("Add a book", size = 22)
                    VGap(8.dp)
                    BodyText("PDF or EPUB, up to 100 MB. Scanned PDFs without text can't be read aloud.", center = true, size = 14)
                    VGap(20.dp)
                    PrimaryButton("Choose PDF", icon = Icons.Rounded.PictureAsPdf) { picker.launch(arrayOf("application/pdf")) }
                    VGap(12.dp)
                    OrangeOutlinedButton("Choose EPUB", Icons.Rounded.MenuBook) {
                        picker.launch(arrayOf("application/epub+zip", "application/octet-stream", "application/zip"))
                    }
                    TextButton(onClick = onClose) { Text("Cancel", color = AppColors.textSecondary) }
                }
                Stage.EXTRACTING -> {
                    IconBadge(Icons.Rounded.AutoStories, 88.dp)
                    VGap(16.dp)
                    Title("Preparing your book", size = 20)
                    VGap(8.dp)
                    BodyText("Extracting text  ${(progress.coerceIn(0f, 1f) * 100).toInt()}%", size = 14)
                    VGap(16.dp)
                    ProgressBar(progress, height = 8.dp)
                    VGap(16.dp)
                }
                Stage.DONE -> {
                    val b = book!!
                    IconBadge(Icons.Rounded.Check, 88.dp)
                    VGap(16.dp)
                    Title("Ready to read", size = 20)
                    VGap(6.dp)
                    Text(b.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = AppColors.textPrimary)
                    MutedText("${b.author}  •  ${b.sentenceCount} sentences", size = 13)
                    VGap(20.dp)
                    PrimaryButton("Done", onClick = onClose)
                }
                Stage.FAILED -> {
                    IconBadge(Icons.Rounded.ErrorOutline, 88.dp)
                    VGap(16.dp)
                    Title("Can't read this file", size = 20)
                    VGap(8.dp)
                    BodyText(error, center = true, size = 14)
                    VGap(20.dp)
                    PrimaryButton("Choose another file") { stage = Stage.PICK }
                    TextButton(onClick = onClose) { Text("Cancel", color = AppColors.textSecondary) }
                }
            }
        }
    }
}
