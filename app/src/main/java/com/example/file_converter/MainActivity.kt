package com.example.file_converter

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.text.StaticLayout
import android.text.TextPaint
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import androidx.core.graphics.createBitmap

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Color(0xFFBB86FC),
                background = Color(0xFF121212),
                surfaceVariant = Color(0xFF1E1E1E)
            )) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    ConverterScreen()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConverterScreen() {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var selectedUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var fileDisplayText by remember { mutableStateOf("Файлы не выбраны") }
    var mimeType by remember { mutableStateOf("") }
    var isConverting by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }

    var availableFormats by remember { mutableStateOf(listOf<String>()) }
    var selectedFormat by remember { mutableStateOf("") }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            selectedUris = uris
            mimeType = context.contentResolver.getType(uris[0]) ?: ""

            fileDisplayText = if (uris.size == 1) {
                getFileName(context, uris[0]) ?: "Неизвестный файл"
            } else {
                "Выбрано файлов: ${uris.size}"
            }

            availableFormats = when {
                uris.size > 1 -> {
                    val allImages = uris.all { context.contentResolver.getType(it)?.startsWith("image/") == true }
                    if (allImages) listOf("PDF (Объединить)") else emptyList()
                }
                uris.size == 1 -> {
                    when {
                        mimeType == "application/pdf" -> listOf("PNG", "JPEG")
                        mimeType == "text/plain" -> listOf("PDF")
                        mimeType.startsWith("image/") -> listOf("PDF", "PNG", "JPEG", "WEBP")
                        else -> emptyList()
                    }
                }
                else -> emptyList()
            }

            if (availableFormats.isNotEmpty()) {
                selectedFormat = availableFormats[0]
            } else {
                Toast.makeText(context, "Комбинация файлов не поддерживается", Toast.LENGTH_LONG).show()
                selectedUris = emptyList()
                fileDisplayText = "Файлы не выбраны"
            }
        }
    }

    val gradientBrush = Brush.verticalGradient(
        colors = listOf(Color(0xFF2C2C2C), Color(0xFF121212))
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(gradientBrush)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {

        Text(
            text = "File Converter",
            fontSize = 36.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(bottom = 40.dp)
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = fileDisplayText,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                    textAlign = TextAlign.Start,
                    color = Color.White,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(20.dp))
                Button(
                    onClick = { launcher.launch("*/*") },
                    modifier = Modifier.align(Alignment.Start),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text("Выбрать файл(ы)", color = Color.Black, fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        AnimatedVisibility(
            visible = selectedUris.isNotEmpty() && availableFormats.isNotEmpty(),
            enter = expandVertically(),
            exit = shrinkVertically()
        ) {
            @Suppress("DEPRECATION")
            ExposedDropdownMenuBox(
                expanded = expanded,
                onExpandedChange = { expanded = !expanded }
            ) {
                OutlinedTextField(
                    value = selectedFormat,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Сконвертировать в:") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                    colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                    modifier = Modifier
                        .menuAnchor()
                        .fillMaxWidth()
                )
                ExposedDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    availableFormats.forEach { format ->
                        DropdownMenuItem(
                            text = { Text(format) },
                            onClick = {
                                selectedFormat = format
                                expanded = false
                            }
                        )
                    }
                }
            }
        }

        if (selectedUris.isNotEmpty() && availableFormats.isEmpty()) {
            Text(
                text = "Формат пока не поддерживается",
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 16.dp),
                textAlign = TextAlign.Center
            )
        }

        Spacer(modifier = Modifier.height(40.dp))

        if (isConverting) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.height(16.dp))
            Text("Идет обработка...", color = Color.Gray)
        } else {
            AnimatedVisibility(visible = selectedUris.isNotEmpty() && availableFormats.isNotEmpty()) {
                Button(
                    onClick = {
                        isConverting = true
                        coroutineScope.launch {
                            val success = processConversion(context, selectedUris, mimeType, selectedFormat)
                            isConverting = false
                            if (success) {
                                Toast.makeText(context, "Файл сохранен в Загрузки!", Toast.LENGTH_LONG).show()
                            } else {
                                Toast.makeText(context, "Ошибка конвертации", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text("КОНВЕРТИРОВАТЬ", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Color.Black)
                }
            }
        }
    }
}

fun getFileName(context: Context, uri: Uri): String? {
    var result: String? = null
    if (uri.scheme == "content") {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index != -1) result = cursor.getString(index)
            }
        }
    }
    return result ?: uri.lastPathSegment
}

suspend fun processConversion(context: Context, uris: List<Uri>, mimeType: String, targetFormat: String): Boolean {
    return when {
        uris.size > 1 && targetFormat.contains("PDF") -> convertMultipleImagesToPdf(context, uris)
        uris.size == 1 -> {
            when {
                mimeType.startsWith("image/") && targetFormat == "PDF" -> convertMultipleImagesToPdf(context, uris)
                mimeType == "application/pdf" && (targetFormat == "PNG" || targetFormat == "JPEG") -> convertPdfToImage(context, uris[0], targetFormat)
                mimeType.startsWith("image/") -> convertStaticImage(context, uris[0], targetFormat)
                mimeType == "text/plain" && targetFormat == "PDF" -> convertTextToPdf(context, uris[0])
                else -> false
            }
        }
        else -> false
    }
}

suspend fun convertTextToPdf(context: Context, uri: Uri): Boolean {
    return withContext(Dispatchers.IO) {
        try {
            delay(500)
            val inputStream = context.contentResolver.openInputStream(uri)
            val textContent = inputStream?.bufferedReader()?.use { it.readText() } ?: return@withContext false

            val pdfDocument = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = pdfDocument.startPage(pageInfo)

            val textPaint = TextPaint().apply {
                color = android.graphics.Color.BLACK
                textSize = 14f
            }

            val staticLayout = StaticLayout.Builder.obtain(textContent, 0, textContent.length, textPaint, 515)
                .setAlignment(android.text.Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(1f, 1f)
                .setIncludePad(false)
                .build()

            page.canvas.translate(40f, 40f)
            staticLayout.draw(page.canvas)
            pdfDocument.finishPage(page)

            saveFileToDownloads(context, "pdf", "application/pdf") { outputStream ->
                pdfDocument.writeTo(outputStream)
                pdfDocument.close()
            }
        } catch (_: Exception) {
            false
        }
    }
}

suspend fun convertMultipleImagesToPdf(context: Context, uris: List<Uri>): Boolean {
    return withContext(Dispatchers.IO) {
        try {
            delay(500)
            val pdfDocument = PdfDocument()

            for ((index, uri) in uris.withIndex()) {
                val inputStream = context.contentResolver.openInputStream(uri)
                val bitmap = BitmapFactory.decodeStream(inputStream)
                inputStream?.close()

                if (bitmap != null) {
                    val pageInfo = PdfDocument.PageInfo.Builder(bitmap.width, bitmap.height, index + 1).create()
                    val page = pdfDocument.startPage(pageInfo)

                    page.canvas.drawBitmap(bitmap, 0f, 0f, null)
                    pdfDocument.finishPage(page)
                }
            }

            saveFileToDownloads(context, "pdf", "application/pdf") { outputStream ->
                pdfDocument.writeTo(outputStream)
                pdfDocument.close()
            }
        } catch (_: Exception) {
            false
        }
    }
}

suspend fun convertPdfToImage(context: Context, uri: Uri, targetFormat: String): Boolean {
    return withContext(Dispatchers.IO) {
        try {
            delay(500)
            val fileDescriptor: ParcelFileDescriptor = context.contentResolver.openFileDescriptor(uri, "r") ?: return@withContext false
            val pdfRenderer = PdfRenderer(fileDescriptor)

            val page = pdfRenderer.openPage(0)
            val bitmap = createBitmap(page.width * 2, page.height * 2)
            bitmap.eraseColor(android.graphics.Color.WHITE)

            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

            page.close()
            pdfRenderer.close()
            fileDescriptor.close()

            val compressFormat = if (targetFormat == "PNG") Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG

            saveFileToDownloads(context, targetFormat.lowercase(), "image/${targetFormat.lowercase()}") { outputStream ->
                bitmap.compress(compressFormat, 100, outputStream)
            }
        } catch (_: Exception) {
            false
        }
    }
}

suspend fun convertStaticImage(context: Context, uri: Uri, targetFormat: String): Boolean {
    return withContext(Dispatchers.IO) {
        try {
            delay(500)
            val inputStream = context.contentResolver.openInputStream(uri)
            val bitmap = BitmapFactory.decodeStream(inputStream)
            inputStream?.close() ?: return@withContext false

            val compressFormat = when (targetFormat) {
                "PNG" -> Bitmap.CompressFormat.PNG
                "WEBP" -> Bitmap.CompressFormat.WEBP
                else -> Bitmap.CompressFormat.JPEG
            }

            saveFileToDownloads(context, targetFormat.lowercase(), "image/${targetFormat.lowercase()}") { outputStream ->
                bitmap.compress(compressFormat, 90, outputStream)
            }
        } catch (_: Exception) {
            false
        }
    }
}

fun saveFileToDownloads(context: Context, extension: String, mimeType: String, writeAction: (FileOutputStream) -> Unit): Boolean {
    return try {
        val finalFileName = "converted_${System.currentTimeMillis()}.$extension"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val contentValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, finalFileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val uri = context.contentResolver.insert(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                contentValues
            ) ?: return false
            context.contentResolver.openOutputStream(uri)
                ?.use { writeAction(it as FileOutputStream) }
        } else {
            val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            val file = File(dir, finalFileName)
            FileOutputStream(file).use { writeAction(it) }
        }
        true
    } catch (_: Exception) {
        false
    }
}