package com.ias.omrscanner.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ias.omrscanner.omr.ManagedPdfReport
import com.ias.omrscanner.ui.OmrViewModel
import com.ias.omrscanner.ui.theme.OutcomeWrong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfReportsScreen(
    viewModel: OmrViewModel,
    onBack: () -> Unit
) {
    val reports by viewModel.pdfReports.collectAsState()
    var query by remember { mutableStateOf("") }
    var viewingReport by remember { mutableStateOf<ManagedPdfReport?>(null) }
    var deleteConfirm by remember { mutableStateOf<ManagedPdfReport?>(null) }
    var deleteAllConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.refreshPdfReports()
    }

    val filtered = remember(reports, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) reports else reports.filter { it.fileName.lowercase().contains(q) }
    }
    val totalBytes = remember(reports) { reports.sumOf { it.sizeBytes } }
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("PDF Reports", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "${reports.size} file${if (reports.size == 1) "" else "s"} · ${formatBytes(totalBytes)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.refreshPdfReports() }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh list", tint = MaterialTheme.colorScheme.primary)
                    }
                    if (reports.isNotEmpty()) {
                        IconButton(onClick = { deleteAllConfirm = true }) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = "Delete all PDFs", tint = OutcomeWrong)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            if (reports.isNotEmpty()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search PDF filename…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            if (filtered.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PictureAsPdf,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = if (reports.isEmpty()) "No PDF reports yet" else "No matching PDFs",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (reports.isEmpty()) {
                            "Download a PDF report from any Result or History item and manage it right here."
                        } else {
                            "Try clearing your search filter."
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { it.fileName }) { report ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                                .clickable { viewingReport = report }
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PictureAsPdf,
                                        contentDescription = null,
                                        tint = OutcomeWrong,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = report.fileName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = "${formatBytes(report.sizeBytes)} · ${dateFmt.format(Date(report.createdAtMillis))}" +
                                                if (report.inDownloads) " · Downloads" else " · App Storage",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 2.dp),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = { viewingReport = report },
                                        modifier = Modifier.size(38.dp)
                                    ) {
                                        Icon(Icons.Rounded.Visibility, contentDescription = "View PDF", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                                    }
                                    IconButton(
                                        onClick = { viewModel.openPdfExternally(report) },
                                        modifier = Modifier.size(38.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open externally", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                                    }
                                    IconButton(
                                        onClick = { viewModel.sharePdfReport(report) },
                                        modifier = Modifier.size(38.dp)
                                    ) {
                                        Icon(Icons.Rounded.Share, contentDescription = "Share PDF", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                                    }
                                    IconButton(
                                        onClick = { deleteConfirm = report },
                                        modifier = Modifier.size(38.dp)
                                    ) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete PDF", tint = OutcomeWrong, modifier = Modifier.size(19.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    viewingReport?.let { report ->
        InAppPdfViewerDialog(
            report = report,
            onDismiss = { viewingReport = null },
            onShare = { viewModel.sharePdfReport(report) },
            onOpenExternal = { viewModel.openPdfExternally(report) }
        )
    }

    deleteConfirm?.let { report ->
        AlertDialog(
            onDismissRequest = { deleteConfirm = null },
            title = { Text("Delete PDF report?") },
            text = { Text("Permanently remove \"${report.fileName}\" from this device${if (report.inDownloads) " (including Downloads)" else ""}?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deletePdfReport(report)
                        deleteConfirm = null
                    }
                ) {
                    Text("Delete", color = OutcomeWrong)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirm = null }) { Text("Cancel") }
            }
        )
    }

    if (deleteAllConfirm) {
        AlertDialog(
            onDismissRequest = { deleteAllConfirm = false },
            title = { Text("Delete all ${reports.size} PDFs?") },
            text = { Text("This permanently deletes all saved ScanMate PDF reports from Downloads and app storage.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteAllPdfReports()
                        deleteAllConfirm = false
                    }
                ) {
                    Text("Delete All", color = OutcomeWrong)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteAllConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InAppPdfViewerDialog(
    report: ManagedPdfReport,
    onDismiss: () -> Unit,
    onShare: () -> Unit,
    onOpenExternal: () -> Unit
) {
    val context = LocalContext.current
    var pages by remember(report.fileName) { mutableStateOf<List<Bitmap>>(emptyList()) }
    var errorMsg by remember(report.fileName) { mutableStateOf<String?>(null) }
    var loading by remember(report.fileName) { mutableStateOf(true) }

    LaunchedEffect(report.fileName) {
        loading = true
        errorMsg = null
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                val pfd: ParcelFileDescriptor = when {
                    report.internalFile?.exists() == true ->
                        ParcelFileDescriptor.open(report.internalFile, ParcelFileDescriptor.MODE_READ_ONLY)
                    report.mediaStoreUri != null ->
                        context.contentResolver.openFileDescriptor(report.mediaStoreUri, "r")
                            ?: error("Cannot open PDF file")
                    else -> error("File not found")
                }
                pfd.use { descriptor ->
                    PdfRenderer(descriptor).use { renderer ->
                        val out = ArrayList<Bitmap>(renderer.pageCount)
                        for (i in 0 until renderer.pageCount) {
                            renderer.openPage(i).use { page ->
                                val scale = 2.0f
                                val bmp = Bitmap.createBitmap(
                                    (page.width * scale).toInt().coerceAtLeast(1),
                                    (page.height * scale).toInt().coerceAtLeast(1),
                                    Bitmap.Config.ARGB_8888
                                )
                                Canvas(bmp).drawColor(AndroidColor.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                out.add(bmp)
                            }
                        }
                        out
                    }
                }
            }
        }
        loaded.onSuccess { pages = it }
            .onFailure { errorMsg = it.message ?: "Unable to render PDF." }
        loading = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = report.fileName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close viewer")
                        }
                    },
                    actions = {
                        IconButton(onClick = onOpenExternal) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open externally")
                        }
                        IconButton(onClick = onShare) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share PDF")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
                )
            }
        ) { pad ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(pad)
                    .background(Color(0xFF1E293B)),
                contentAlignment = Alignment.Center
            ) {
                when {
                    loading -> CircularProgressIndicator(color = Color.White)
                    errorMsg != null -> Text(errorMsg ?: "Error", color = Color.White, modifier = Modifier.padding(24.dp))
                    else -> {
                        var zoom by remember { mutableFloatStateOf(1f) }
                        var pan by remember { mutableStateOf(Offset.Zero) }
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) {
                                    detectTransformGestures { _, drag, scaleChange, _ ->
                                        val next = (zoom * scaleChange).coerceIn(1f, 3.5f)
                                        zoom = next
                                        pan = if (next == 1f) Offset.Zero else pan + drag
                                    }
                                }
                                .graphicsLayer(scaleX = zoom, scaleY = zoom, translationX = pan.x, translationY = pan.y),
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(pages.size) { idx ->
                                val bmp = pages[idx]
                                val aspect = bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat()
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    shadowElevation = 4.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "PDF page ${idx + 1}",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(aspect)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val kb = bytes / 1024.0
    return if (kb < 1024.0) {
        String.format(Locale.US, "%.0f KB", kb)
    } else {
        String.format(Locale.US, "%.2f MB", kb / 1024.0)
    }
}
