package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.domain.model.AssessmentTest
import com.example.domain.model.OmrBlankSheetConfig
import com.example.domain.model.OmrScanResult
import com.example.domain.model.QuestionType
import com.example.domain.model.StudentRecord
import com.example.domain.model.TestQuestion
import com.example.domain.omr.OmrProcessor
import com.example.ui.components.CleanCard
import com.example.ui.components.HelperTipBanner
import com.example.ui.components.StatusPill
import com.example.ui.components.shareFileWithProvider
import com.example.ui.components.sharePlainTextSafely
import com.example.ui.theme.ErrorContainer
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.FrostCyanGlow
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryContainerBlue
import com.example.ui.theme.SuccessContainer
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.TabularNumberStyle
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningContainer
import com.example.ui.theme.adaptiveSuccessColor
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.SessionData
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

private enum class OmrWorkMode(val labelUz: String) {
    EXISTING_TEST("Mavjud test"),
    EVALBEE_QUICK("EvalBee Tezkor Kalit")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OmrScannerScreen(
    data: SessionData,
    initialTestId: String?,
    scanResult: OmrScanResult?,
    scannedBitmap: Bitmap?,
    onScanBitmap: (Bitmap, Int, Int, Boolean) -> Unit,
    onClearScan: () -> Unit,
    onConfirmSubmit: (attemptKey: String, test: AssessmentTest, student: StudentRecord, answers: List<String>, uncertain: List<Int>) -> Unit,
    onCreateQuickTestAndSubmit: (
        title: String,
        subject: String,
        groupId: String,
        questions: List<TestQuestion>,
        student: StudentRecord,
        attemptKey: String,
        answers: List<String>,
        uncertain: List<Int>
    ) -> Unit,
    onGenerateCustomBlankPdf: suspend (OmrBlankSheetConfig) -> Result<File>,
    onShowMessage: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var workMode by remember(data.tests, initialTestId) {
        mutableStateOf(
            if (initialTestId != null || data.tests.isNotEmpty()) OmrWorkMode.EXISTING_TEST
            else OmrWorkMode.EVALBEE_QUICK
        )
    }

    var selectedTest by remember(data.tests, initialTestId) {
        mutableStateOf(data.tests.firstOrNull { it.id == initialTestId } ?: data.tests.firstOrNull())
    }
    var selectedStudent by remember(data.students) { mutableStateOf(data.students.firstOrNull()) }
    var testMenuOpen by remember { mutableStateOf(false) }
    var studentMenuOpen by remember { mutableStateOf(false) }

    // EvalBee Quick Key state (standalone mode without pre-typed question stems)
    var quickTitle by remember { mutableStateOf("Tezkor OMR Nazorat") }
    var quickSubject by remember { mutableStateOf(data.groups.firstOrNull()?.subject ?: "Matematika") }
    var quickClosedCount by remember { mutableIntStateOf(20) }
    var quickOptionCount by remember { mutableIntStateOf(4) }
    var quickOpenCount by remember { mutableIntStateOf(0) }
    val quickClosedKeys = remember { mutableStateMapOf<Int, String>() }
    val quickOpenKeys = remember { mutableStateMapOf<Int, String>() }
    var quickKeyEditorExpanded by remember { mutableStateOf(true) }

    // Editable key overrides even for existing tests (EvalBee live answer-key tweaks!)
    val existingKeyOverrides = remember(selectedTest?.id) {
        mutableStateMapOf<Int, String>().apply {
            selectedTest?.closedQuestions()?.forEachIndexed { idx, q ->
                put(idx + 1, q.correctOption.trim().uppercase().ifBlank { "A" })
            }
        }
    }
    var showExistingKeyEditor by remember { mutableStateOf(false) }

    // Custom blank PDF generator dialog
    var showBlankGeneratorDialog by remember { mutableStateOf(false) }

    // Effective OMR configuration based on active mode
    val effectiveClosedQuestions = remember(workMode, selectedTest, quickClosedCount, existingKeyOverrides.toMap(), quickClosedKeys.toMap()) {
        if (workMode == OmrWorkMode.EXISTING_TEST) {
            val test = selectedTest
            if (test == null) emptyList()
            else {
                val closed = test.closedQuestions()
                if (closed.isNotEmpty()) {
                    closed.mapIndexed { idx, q ->
                        val overrideKey = existingKeyOverrides[idx + 1]
                        if (overrideKey != null) q.copy(correctOption = overrideKey) else q
                    }
                } else {
                    (1..test.questionCount.toInt().coerceIn(1, 60)).map { qNum ->
                        TestQuestion(
                            index = qNum.toLong(),
                            text = "$qNum-savol",
                            correctOption = existingKeyOverrides[qNum] ?: "A",
                            type = QuestionType.YOPIQ.name
                        )
                    }
                }
            }
        } else {
            (1..quickClosedCount.coerceIn(1, 60)).map { qNum ->
                TestQuestion(
                    index = qNum.toLong(),
                    text = "$qNum-savol (OMR)",
                    optionA = "A",
                    optionB = "B",
                    optionC = "C",
                    optionD = "D",
                    optionE = if (quickOptionCount == 5) "E" else "",
                    correctOption = quickClosedKeys[qNum] ?: "A",
                    type = QuestionType.YOPIQ.name
                )
            }
        }
    }

    val effectiveOpenQuestions = remember(workMode, selectedTest, quickClosedCount, quickOpenCount, quickOpenKeys.toMap()) {
        if (workMode == OmrWorkMode.EXISTING_TEST) {
            selectedTest?.openQuestions().orEmpty()
        } else {
            (1..quickOpenCount.coerceIn(0, 15)).map { idx ->
                val globalIndex = quickClosedCount + idx
                val expected = quickOpenKeys[idx]?.trim().orEmpty().ifBlank { "TO'G'RI" }
                TestQuestion(
                    index = globalIndex.toLong(),
                    text = "$globalIndex-savol (Ochiq yozma)",
                    correctOption = expected,
                    type = QuestionType.OCHIQ.name
                )
            }
        }
    }

    val effectiveClosedCount = effectiveClosedQuestions.size.coerceIn(1, 60)
    val effectiveOptionCount = if (workMode == OmrWorkMode.EXISTING_TEST) {
        selectedTest?.maxOptionCount() ?: 4
    } else {
        quickOptionCount.coerceIn(4, 5)
    }
    val effectiveHasOpen = effectiveOpenQuestions.isNotEmpty()

    var showCamera by remember { mutableStateOf(false) }
    var showAnnotatedImage by remember { mutableStateOf(true) }
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (granted) {
            showCamera = true
        } else {
            onShowMessage("Kamera ruxsati berilmadi. Galereyadan rasm tanlashingiz mumkin.")
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val bmp = decodeBitmapFromUri(context, uri)
            if (bmp != null) {
                onScanBitmap(bmp, effectiveClosedCount, effectiveOptionCount, effectiveHasOpen)
            } else {
                onShowMessage("Tanlangan rasmni ochib bo'lmadi.")
            }
        }
    }

    // Teacher editable corrections for Yopiq bubbles
    val editedClosedAnswers = remember(scanResult) {
        mutableStateMapOf<Int, String>().apply {
            scanResult?.detections?.forEach { d ->
                if (!d.detectedOption.isNullOrBlank()) put(d.questionIndex, d.detectedOption)
            }
        }
    }

    // Teacher evaluation map for Ochiq questions (stores typed student answer or "TO'G'RI"/"XATO")
    val editedOpenAnswers = remember(scanResult, workMode, selectedTest?.id, quickOpenCount) {
        mutableStateMapOf<Int, String>()
    }

    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            HelperTipBanner(
                title = "EvalBee uslubidagi OMR Skaner va Blanka studiyasi",
                body = "• Tayyor testsiz ham \"EvalBee Tezkor Kalit\" orqali doirachalarni belgilab, varaqani soniyalarda tekshiring.\n" +
                    "• \"Blanka PDF\" tugmasi bilan Yopiq (A–D/A–E) va Ochiq savolli varaqani o'zingiz yarating."
            )
        }

        // Mode & Blanka Studio Header Card
        item {
            CleanCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "EvalBee OMR Skaneri",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedButton(
                        onClick = { showBlankGeneratorDialog = true },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("omr_open_blank_generator_btn")
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Blanka yaratish", maxLines = 1)
                    }
                }
                Spacer(Modifier.height(10.dp))

                // Mode Switcher
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OmrWorkMode.entries.forEach { mode ->
                        FilterChip(
                            selected = workMode == mode,
                            onClick = {
                                workMode = mode
                                onClearScan()
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (mode == OmrWorkMode.EVALBEE_QUICK) Icons.Default.Key else Icons.Default.GridView,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(mode.labelUz) },
                            modifier = Modifier.testTag("omr_mode_${mode.name}")
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                if (data.students.isEmpty()) {
                    Text(
                        text = "Natijani saqlash uchun avval O'quvchilar bo'limidan kamida 1 ta o'quvchi qo'shing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    if (workMode == OmrWorkMode.EXISTING_TEST) {
                        if (data.tests.isEmpty()) {
                            Text(
                                text = "Hali saqlangan test yo'q. \"EvalBee Tezkor Kalit\" rejimiga o'tib, to'g'ridan-to'g'ri kalit belgilashingiz mumkin.",
                                style = MaterialTheme.typography.bodySmall,
                                color = WarningAmber
                            )
                        } else {
                            ExposedDropdownMenuBox(
                                expanded = testMenuOpen,
                                onExpandedChange = { testMenuOpen = !testMenuOpen }
                            ) {
                                OutlinedTextField(
                                    value = selectedTest?.title ?: "Test tanlang",
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("Test") },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = testMenuOpen) },
                                    modifier = Modifier
                                        .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true)
                                        .fillMaxWidth()
                                )
                                ExposedDropdownMenu(
                                    expanded = testMenuOpen,
                                    onDismissRequest = { testMenuOpen = false }
                                ) {
                                    data.tests.forEach { t ->
                                        val closedSz = t.closedQuestions().size
                                        val openSz = t.openQuestions().size
                                        DropdownMenuItem(
                                            text = { Text("${t.title} (${closedSz} yopiq, ${openSz} ochiq)") },
                                            onClick = {
                                                selectedTest = t
                                                testMenuOpen = false
                                                onClearScan()
                                            }
                                        )
                                    }
                                }
                            }
                            if (selectedTest != null) {
                                Spacer(Modifier.height(6.dp))
                                TextButton(
                                    onClick = { showExistingKeyEditor = !showExistingKeyEditor },
                                    modifier = Modifier.testTag("toggle_existing_evalbee_key_btn")
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        if (showExistingKeyEditor) "EvalBee kalit panjarasini yashirish"
                                        else "EvalBee javoblar kalitini ko'rish / belgilash"
                                    )
                                }
                                if (showExistingKeyEditor) {
                                    EvalBeeBubbleKeyEditor(
                                        questionCount = effectiveClosedCount,
                                        optionCount = effectiveOptionCount,
                                        selectedKeys = existingKeyOverrides,
                                        onKeyChanged = { qIdx, opt -> existingKeyOverrides[qIdx] = opt },
                                        onBulkApply = { parsed ->
                                            parsed.forEachIndexed { idx, opt -> existingKeyOverrides[idx + 1] = opt }
                                        }
                                    )
                                }
                            }
                        }
                    } else {
                        // EvalBee Quick Key Configuration
                        OutlinedTextField(
                            value = quickTitle,
                            onValueChange = { quickTitle = it },
                            label = { Text("Tezkor nazorat nomi") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = quickSubject,
                                onValueChange = { quickSubject = it },
                                label = { Text("Fan") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Yopiq savollar soni: $quickClosedCount ta",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(10, 15, 20, 30, 40, 50).forEach { cnt ->
                                FilterChip(
                                    selected = quickClosedCount == cnt,
                                    onClick = { quickClosedCount = cnt; onClearScan() },
                                    label = { Text("$cnt") }
                                )
                            }
                            listOf(4, 5).forEach { optCnt ->
                                FilterChip(
                                    selected = quickOptionCount == optCnt,
                                    onClick = { quickOptionCount = optCnt; onClearScan() },
                                    label = { Text(if (optCnt == 4) "A–D" else "A–E") }
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Ochiq savollar (yozma): $quickOpenCount ta",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { if (quickOpenCount > 0) quickOpenCount-- },
                                    modifier = Modifier.testTag("quick_open_minus")
                                ) {
                                    Icon(Icons.Default.Remove, contentDescription = "Kamaytirish")
                                }
                                Text(
                                    text = "$quickOpenCount",
                                    style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle),
                                    fontWeight = FontWeight.Bold
                                )
                                IconButton(
                                    onClick = { if (quickOpenCount < 15) quickOpenCount++ },
                                    modifier = Modifier.testTag("quick_open_plus")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = "Qo'shish")
                                }
                            }
                        }
                        TextButton(
                            onClick = { quickKeyEditorExpanded = !quickKeyEditorExpanded },
                            modifier = Modifier.testTag("toggle_quick_evalbee_key_btn")
                        ) {
                            Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (quickKeyEditorExpanded) "EvalBee kalit panjarasini yopish"
                                else "EvalBee javob kalitini belgilash ($quickClosedCount ta)"
                            )
                        }
                        if (quickKeyEditorExpanded) {
                            EvalBeeBubbleKeyEditor(
                                questionCount = quickClosedCount,
                                optionCount = quickOptionCount,
                                selectedKeys = quickClosedKeys,
                                onKeyChanged = { qIdx, opt -> quickClosedKeys[qIdx] = opt },
                                onBulkApply = { parsed ->
                                    parsed.forEachIndexed { idx, opt -> quickClosedKeys[idx + 1] = opt }
                                }
                            )
                            if (quickOpenCount > 0) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = "Ochiq savollar to'g'ri javobi (ixtiyoriy — bo'sh qolsa qo'lda tekshiriladi):",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.height(4.dp))
                                (1..quickOpenCount).forEach { openIdx ->
                                    val qNum = quickClosedCount + openIdx
                                    OutlinedTextField(
                                        value = quickOpenKeys[openIdx].orEmpty(),
                                        onValueChange = { quickOpenKeys[openIdx] = it },
                                        label = { Text("$qNum-savol (Ochiq) javobi") },
                                        placeholder = { Text("Masalan: 42 yoki bo'sh") },
                                        singleLine = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    ExposedDropdownMenuBox(
                        expanded = studentMenuOpen,
                        onExpandedChange = { studentMenuOpen = !studentMenuOpen }
                    ) {
                        OutlinedTextField(
                            value = selectedStudent?.fullName ?: "O'quvchi tanlang",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("O'quvchi") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = studentMenuOpen) },
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true)
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = studentMenuOpen,
                            onDismissRequest = { studentMenuOpen = false }
                        ) {
                            data.students.forEach { st ->
                                DropdownMenuItem(
                                    text = { Text("${st.fullName} (${st.groupName})") },
                                    onClick = { selectedStudent = st; studentMenuOpen = false }
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (hasCameraPermission) showCamera = !showCamera
                                else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            },
                            modifier = Modifier.testTag("omr_camera_button")
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (showCamera) "Kamerani yopish" else "Kamera", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.testTag("omr_gallery_button")
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Galereya", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                val demoAnswers = (1..effectiveClosedCount).map { qIdx ->
                                    val expected = effectiveClosedQuestions.getOrNull(qIdx - 1)?.correctOption ?: "A"
                                    val opts = OmrProcessor.optionsForCount(effectiveOptionCount)
                                    when {
                                        qIdx % 9 == 0 -> "" // Intentional blank for teacher confirm
                                        qIdx % 5 == 0 -> opts[(opts.indexOf(expected).coerceAtLeast(0) + 1) % opts.size] // Intentional wrong
                                        else -> expected
                                    }
                                }
                                val sampleBmp = OmrProcessor.generateSampleFilledBitmap(
                                    questionCount = effectiveClosedCount,
                                    optionCount = effectiveOptionCount,
                                    selectedAnswers = demoAnswers,
                                    hasOpenSection = effectiveHasOpen
                                )
                                onScanBitmap(sampleBmp, effectiveClosedCount, effectiveOptionCount, effectiveHasOpen)
                            },
                            modifier = Modifier.testTag("omr_demo_scan_button")
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Namuna sinash", maxLines = 1)
                        }
                    }
                }
            }
        }

        // CameraX Live Preview with 4 Corner Fiducial Frame
        if (showCamera && hasCameraPermission) {
            item {
                CleanCard(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(290.dp)
                            .clip(RoundedCornerShape(14.dp))
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                val previewView = PreviewView(ctx).apply {
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                }
                                val providerFuture = ProcessCameraProvider.getInstance(ctx)
                                providerFuture.addListener({
                                    val provider = providerFuture.get()
                                    val preview = Preview.Builder().build().also {
                                        it.surfaceProvider = previewView.surfaceProvider
                                    }
                                    val capture = ImageCapture.Builder()
                                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                                        .build()
                                    imageCapture = capture
                                    try {
                                        provider.unbindAll()
                                        provider.bindToLifecycle(
                                            lifecycleOwner,
                                            CameraSelector.DEFAULT_BACK_CAMERA,
                                            preview,
                                            capture
                                        )
                                    } catch (_: Exception) {}
                                }, ContextCompat.getMainExecutor(ctx))
                                previewView
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val pad = 22.dp.toPx()
                            val bracket = 26.dp.toPx()
                            val strokeW = 3.5.dp.toPx()
                            val glowColor = FrostCyanGlow
                            drawLine(glowColor, Offset(pad, pad), Offset(pad + bracket, pad), strokeW, StrokeCap.Round)
                            drawLine(glowColor, Offset(pad, pad), Offset(pad, pad + bracket), strokeW, StrokeCap.Round)
                            drawLine(glowColor, Offset(size.width - pad, pad), Offset(size.width - pad - bracket, pad), strokeW, StrokeCap.Round)
                            drawLine(glowColor, Offset(size.width - pad, pad), Offset(size.width - pad, pad + bracket), strokeW, StrokeCap.Round)
                            drawLine(glowColor, Offset(pad, size.height - pad), Offset(pad + bracket, size.height - pad), strokeW, StrokeCap.Round)
                            drawLine(glowColor, Offset(pad, size.height - pad), Offset(pad, size.height - pad - bracket), strokeW, StrokeCap.Round)
                            drawLine(glowColor, Offset(size.width - pad, size.height - pad), Offset(size.width - pad - bracket, size.height - pad), strokeW, StrokeCap.Round)
                            drawLine(glowColor, Offset(size.width - pad, size.height - pad), Offset(size.width - pad, size.height - pad - bracket), strokeW, StrokeCap.Round)
                        }
                        Surface(
                            color = Color.Black.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 10.dp)
                        ) {
                            Text(
                                text = "4 ta qora burchak belgisini ramkaga moslang",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        enabled = imageCapture != null,
                        onClick = {
                            val capture = imageCapture
                            if (capture == null) {
                                onShowMessage("Kamera hali tayyor emas, biroz kuting.")
                                return@Button
                            }
                            capture.takePicture(
                                ContextCompat.getMainExecutor(context),
                                object : ImageCapture.OnImageCapturedCallback() {
                                    override fun onCaptureSuccess(image: ImageProxy) {
                                        val bmp = image.toBitmap()
                                        image.close()
                                        showCamera = false
                                        onScanBitmap(bmp, effectiveClosedCount, effectiveOptionCount, effectiveHasOpen)
                                    }

                                    override fun onError(exception: ImageCaptureException) {
                                        onShowMessage("Kamera suratga ola olmadi: ${exception.localizedMessage}")
                                    }
                                }
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Varaqani suratga olish va EvalBee tekshiruvi")
                    }
                }
            }
        }

        // EvalBee Visual Grading Results & Bubble Grid
        if (scanResult != null && selectedStudent != null) {
            val student = selectedStudent!!
            val optionLabels = OmrProcessor.optionsForCount(effectiveOptionCount)

            val closedCorrectCount = (1..effectiveClosedCount).count { qIdx ->
                val expected = effectiveClosedQuestions.getOrNull(qIdx - 1)?.correctOption?.trim()?.uppercase().orEmpty()
                val given = editedClosedAnswers[qIdx]?.trim()?.uppercase().orEmpty()
                given.isNotEmpty() && given == expected
            }
            val closedBlankOrUncertainCount = (1..effectiveClosedCount).count { qIdx ->
                editedClosedAnswers[qIdx].isNullOrBlank()
            }
            val closedWrongCount = (effectiveClosedCount - closedCorrectCount - closedBlankOrUncertainCount).coerceAtLeast(0)

            val openCorrectCount = effectiveOpenQuestions.indices.count { oIdx ->
                val q = effectiveOpenQuestions[oIdx]
                val given = editedOpenAnswers[oIdx].orEmpty()
                q.isAnswerCorrect(given)
            }
            val totalItems = effectiveClosedCount + effectiveOpenQuestions.size
            val totalCorrect = closedCorrectCount + openCorrectCount
            val totalPct = if (totalItems > 0) (totalCorrect.toDouble() / totalItems.toDouble()) * 100.0 else 0.0

            // Live EvalBee Summary Bar
            item {
                CleanCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "EvalBee Tahlil Natijasi",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "${student.fullName} • $totalCorrect / $totalItems (${String.format(Locale.US, "%.1f%%", totalPct)})",
                                style = MaterialTheme.typography.bodyMedium.merge(TabularNumberStyle),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (scannedBitmap != null) {
                            IconButton(
                                onClick = { showAnnotatedImage = !showAnnotatedImage },
                                modifier = Modifier.testTag("toggle_annotated_omr_image")
                            ) {
                                Icon(
                                    imageVector = if (showAnnotatedImage) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    contentDescription = "Rasm ustidagi belgilarni ko'rsatish"
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatusPill("To'g'ri: $totalCorrect ✅", SuccessContainer, SuccessGreen)
                        StatusPill("Xato: $closedWrongCount ❌", ErrorContainer, ErrorRed)
                        if (closedBlankOrUncertainCount > 0) {
                            StatusPill("Bo'sh: $closedBlankOrUncertainCount ⚠️", WarningContainer, WarningAmber)
                        }
                        if (effectiveOpenQuestions.isNotEmpty()) {
                            StatusPill("Ochiq: $openCorrectCount/${effectiveOpenQuestions.size} ✍️", PrimaryContainerBlue, PrimaryBlue)
                        }
                    }

                    // EvalBee Annotated Sheet Bitmap + Color-Coded Canvas Overlay
                    if (scannedBitmap != null && showAnnotatedImage) {
                        Spacer(Modifier.height(10.dp))
                        val imgRatio = (scannedBitmap.width.toFloat() / scannedBitmap.height.coerceAtLeast(1).toFloat())
                            .coerceIn(0.55f, 1.4f)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(imgRatio)
                                .clip(RoundedCornerShape(14.dp))
                                .border(1.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                        ) {
                            Image(
                                bitmap = scannedBitmap.asImageBitmap(),
                                contentDescription = "EvalBee belgilangan OMR varaqasi",
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier.fillMaxSize()
                            )
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val sb = scanResult.sheetBounds
                                drawRect(
                                    color = FrostCyanGlow.copy(alpha = 0.75f),
                                    topLeft = Offset(sb.left * size.width, sb.top * size.height),
                                    size = Size(sb.width * size.width, sb.height * size.height),
                                    style = Stroke(width = 2.dp.toPx())
                                )
                                scanResult.detections.forEach { d ->
                                    val expected = effectiveClosedQuestions.getOrNull(d.questionIndex - 1)?.correctOption?.trim()?.uppercase().orEmpty()
                                    val chosen = editedClosedAnswers[d.questionIndex]?.trim()?.uppercase().orEmpty()
                                    val cy = d.rowNormalizedY * size.height
                                    val r = (d.radiusNormalized * size.width).coerceAtLeast(6.dp.toPx())

                                    // Always mark the true Answer Key bubble with a crisp emerald/blue ring when wrong or blank
                                    val expectedX = d.optionNormalizedXs[expected]?.times(size.width)
                                    if (expectedX != null) {
                                        if (chosen == expected) {
                                            drawCircle(
                                                color = Color(0xFF16A34A).copy(alpha = 0.34f),
                                                radius = r * 1.25f,
                                                center = Offset(expectedX, cy)
                                            )
                                            drawCircle(
                                                color = Color(0xFF16A34A),
                                                radius = r * 1.25f,
                                                center = Offset(expectedX, cy),
                                                style = Stroke(width = 2.4.dp.toPx())
                                            )
                                        } else {
                                            drawCircle(
                                                color = Color(0xFF2563EB),
                                                radius = r * 1.2f,
                                                center = Offset(expectedX, cy),
                                                style = Stroke(width = 2.2.dp.toPx())
                                            )
                                        }
                                    }

                                    // Draw student's wrong or uncertain mark
                                    val chosenX = d.optionNormalizedXs[chosen]?.times(size.width)
                                    if (chosenX != null && chosen != expected) {
                                        val ringColor = if (d.uncertain) Color(0xFFD97706) else Color(0xFFDC2626)
                                        drawCircle(
                                            color = ringColor.copy(alpha = 0.30f),
                                            radius = r * 1.25f,
                                            center = Offset(chosenX, cy)
                                        )
                                        drawCircle(
                                            color = ringColor,
                                            radius = r * 1.25f,
                                            center = Offset(chosenX, cy),
                                            style = Stroke(width = 2.4.dp.toPx())
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Yashil = To'g'ri  •  Qizil = Xato  •  Ko'k halqa = To'g'ri kalit",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Interactive EvalBee Color-Coded Answer Verification List
            items(scanResult.detections, key = { it.questionIndex }) { d ->
                val expectedKey = effectiveClosedQuestions.getOrNull(d.questionIndex - 1)?.correctOption?.trim()?.uppercase().orEmpty()
                val currentChosen = editedClosedAnswers[d.questionIndex]?.trim()?.uppercase().orEmpty()
                val isCorrect = currentChosen.isNotEmpty() && currentChosen == expectedKey
                val isBlank = currentChosen.isEmpty()

                val cardContainer = when {
                    isCorrect -> SuccessContainer.copy(alpha = 0.25f)
                    isBlank || d.uncertain -> WarningContainer.copy(alpha = 0.35f)
                    else -> ErrorContainer.copy(alpha = 0.25f)
                }
                val cardBorder = when {
                    isCorrect -> SuccessGreen.copy(alpha = 0.6f)
                    isBlank || d.uncertain -> WarningAmber
                    else -> ErrorRed.copy(alpha = 0.65f)
                }

                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = cardContainer),
                    border = BorderStroke(1.dp, cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.width(84.dp)) {
                            Text(
                                text = "${d.questionIndex}-savol",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = when {
                                    isCorrect -> "To'g'ri ✅"
                                    isBlank -> "Kalit: $expectedKey ⚠️"
                                    else -> "Kalit: $expectedKey ❌"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = when {
                                    isCorrect -> adaptiveSuccessColor()
                                    isBlank -> WarningAmber
                                    else -> ErrorRed
                                }
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            optionLabels.forEach { opt ->
                                val isChosenOpt = currentChosen == opt
                                val isKeyOpt = expectedKey == opt
                                val bubbleBg = when {
                                    isChosenOpt && isKeyOpt -> SuccessGreen
                                    isChosenOpt && !isKeyOpt -> ErrorRed
                                    else -> MaterialTheme.colorScheme.surface
                                }
                                val bubbleTxt = when {
                                    isChosenOpt -> Color.White
                                    isKeyOpt -> SuccessGreen
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                                val borderColor = when {
                                    isKeyOpt -> SuccessGreen
                                    isChosenOpt -> ErrorRed
                                    else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                                }

                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(bubbleBg)
                                        .border(if (isKeyOpt) 2.dp else 1.dp, borderColor, CircleShape)
                                        .clickable {
                                            if (editedClosedAnswers[d.questionIndex] == opt) {
                                                editedClosedAnswers.remove(d.questionIndex)
                                            } else {
                                                editedClosedAnswers[d.questionIndex] = opt
                                            }
                                        }
                                        .testTag("evalbee_scan_bubble_${d.questionIndex}_$opt")
                                ) {
                                    Text(
                                        text = opt,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = bubbleTxt
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Ochiq (Open Written) Questions Grading Card
            if (effectiveOpenQuestions.isNotEmpty()) {
                item {
                    CleanCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "2-bo'lim: Ochiq (yozma) savollar tekshiruvi (${effectiveOpenQuestions.size} ta)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Qog'oz varaqaning pastki katagidagi yozma javobni tekshiring va belgilang:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        effectiveOpenQuestions.forEachIndexed { oIdx, q ->
                            val currentVal = editedOpenAnswers[oIdx].orEmpty()
                            val isRight = q.isAnswerCorrect(currentVal)
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isRight) SuccessContainer.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${q.index}-savol • Kalit: ${q.correctOption}",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            FilterChip(
                                                selected = isRight,
                                                onClick = { editedOpenAnswers[oIdx] = q.correctOption.split(';', '|').first().trim().ifBlank { "TO'G'RI" } },
                                                leadingIcon = { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                                label = { Text("To'g'ri") },
                                                modifier = Modifier.testTag("omr_open_right_$oIdx")
                                            )
                                            FilterChip(
                                                selected = currentVal.equals("XATO", ignoreCase = true),
                                                onClick = { editedOpenAnswers[oIdx] = "XATO" },
                                                leadingIcon = { Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                                label = { Text("Xato") },
                                                modifier = Modifier.testTag("omr_open_wrong_$oIdx")
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    OutlinedTextField(
                                        value = currentVal,
                                        onValueChange = { editedOpenAnswers[oIdx] = it },
                                        label = { Text("Yozilgan javob (ixtiyoriy)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Share EvalBee Summary + Save Attempt Buttons
            item {
                val combinedAnswers = buildList {
                    for (qIdx in 1..effectiveClosedCount) {
                        add(editedClosedAnswers[qIdx].orEmpty())
                    }
                    for (oIdx in effectiveOpenQuestions.indices) {
                        add(editedOpenAnswers[oIdx].orEmpty())
                    }
                }
                val uncertainIndices = scanResult.detections.filter { it.uncertain }.map { it.questionIndex }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val titleForShare = if (workMode == OmrWorkMode.EXISTING_TEST) {
                                selectedTest?.title ?: "OMR Test"
                            } else {
                                quickTitle.ifBlank { "Tezkor OMR Test" }
                            }
                            val reportText = buildString {
                                appendLine("📝 EVALBEE OMR NATIJA")
                                appendLine("O'quvchi: ${student.fullName}")
                                appendLine("Test: $titleForShare")
                                appendLine("Natija: $totalCorrect / $totalItems (${String.format(Locale.US, "%.1f%%", totalPct)})")
                                appendLine("✅ To'g'ri: $totalCorrect | ❌ Xato: $closedWrongCount | ⚠️ Bo'sh: $closedBlankOrUncertainCount")
                                appendLine()
                                effectiveClosedQuestions.forEachIndexed { idx, q ->
                                    val ans = editedClosedAnswers[idx + 1]?.ifBlank { "-" } ?: "-"
                                    val ok = ans == q.correctOption.trim().uppercase()
                                    append("${idx + 1}:$ans${if (ok) "✅" else "❌(${q.correctOption})"}  ")
                                    if ((idx + 1) % 5 == 0) appendLine()
                                }
                            }
                            sharePlainTextSafely(
                                context = context,
                                subject = "EvalBee OMR Natija",
                                chooserTitle = "EvalBee OMR natijasini ulashish",
                                text = reportText
                            )
                        },
                        modifier = Modifier.height(50.dp).testTag("evalbee_share_summary_btn")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Ulashish", maxLines = 1)
                    }

                    Button(
                        onClick = {
                            val attemptKey = MainViewModel.newAttemptKey()
                            if (workMode == OmrWorkMode.EXISTING_TEST) {
                                val existingTest = selectedTest
                                if (existingTest == null) {
                                    onShowMessage("Avval testni tanlang yoki Tezkor Kalit rejimiga o'ting.")
                                    return@Button
                                }
                                onConfirmSubmit(attemptKey, existingTest, student, combinedAnswers, uncertainIndices)
                                onClearScan()
                            } else {
                                val allQuickQuestions = (effectiveClosedQuestions + effectiveOpenQuestions)
                                    .mapIndexed { idx, q -> q.copy(index = (idx + 1).toLong()) }
                                onCreateQuickTestAndSubmit(
                                    quickTitle.ifBlank { "Tezkor OMR (${effectiveClosedCount}+${effectiveOpenQuestions.size})" },
                                    quickSubject.ifBlank { "Umumiy" },
                                    student.groupId,
                                    allQuickQuestions,
                                    student,
                                    attemptKey,
                                    combinedAnswers,
                                    uncertainIndices
                                )
                                onClearScan()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PrimaryBlue,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("omr_confirm_save_button")
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Tasdiqlash va saqlash", maxLines = 1)
                    }
                }
            }
        }
    }

    if (showBlankGeneratorDialog) {
        val currentKeyList = if (workMode == OmrWorkMode.EVALBEE_QUICK) {
            (1..effectiveClosedCount).map { quickClosedKeys[it] ?: "A" }
        } else {
            effectiveClosedQuestions.map { it.correctOption.trim().uppercase().ifBlank { "A" } }
        }
        CustomOmrBlankGeneratorDialog(
            centerName = data.center.name,
            initialTitle = if (workMode == OmrWorkMode.EXISTING_TEST) {
                selectedTest?.title ?: "OMR Javob Varaqasi"
            } else {
                quickTitle
            },
            initialSubject = if (workMode == OmrWorkMode.EXISTING_TEST) {
                selectedTest?.subject ?: "Umumiy"
            } else {
                quickSubject
            },
            initialClosedCount = effectiveClosedCount,
            initialOptionCount = effectiveOptionCount,
            initialOpenCount = effectiveOpenQuestions.size,
            initialAnswerKey = currentKeyList,
            onDismiss = { showBlankGeneratorDialog = false },
            onGeneratePdf = onGenerateCustomBlankPdf,
            onShowMessage = onShowMessage
        )
    }
}

/**
 * EvalBee-style Interactive Bubble Answer Key Grid (A-D / A-E) + Fast Text Parser ("ABCDA...").
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EvalBeeBubbleKeyEditor(
    questionCount: Int,
    optionCount: Int,
    selectedKeys: Map<Int, String>,
    onKeyChanged: (Int, String) -> Unit,
    onBulkApply: (List<String>) -> Unit
) {
    val optionLabels = remember(optionCount) { OmrProcessor.optionsForCount(optionCount) }
    var pasteText by remember { mutableStateOf("") }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = pasteText,
                    onValueChange = { pasteText = it },
                    label = { Text("Tez kiritish (masalan: ABCDA...)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val parsed = OmrProcessor.parseAnswerKeyString(pasteText, questionCount, optionCount)
                        onBulkApply(parsed)
                        pasteText = ""
                    },
                    modifier = Modifier.height(50.dp).testTag("evalbee_bulk_key_apply")
                ) {
                    Text("Qo'llash", maxLines = 1)
                }
            }

            HorizontalDivider()

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (qIdx in 1..questionCount.coerceIn(1, 60)) {
                    val activeOpt = selectedKeys[qIdx]?.trim()?.uppercase() ?: "A"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = String.format(Locale.US, "%2d.", qIdx),
                            style = MaterialTheme.typography.labelLarge.merge(TabularNumberStyle),
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(34.dp)
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            optionLabels.forEach { opt ->
                                val isSelected = activeOpt == opt
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) SuccessGreen else MaterialTheme.colorScheme.surface)
                                        .border(
                                            width = if (isSelected) 2.dp else 1.dp,
                                            color = if (isSelected) SuccessGreen else MaterialTheme.colorScheme.outline,
                                            shape = CircleShape
                                        )
                                        .clickable { onKeyChanged(qIdx, opt) }
                                        .testTag("evalbee_key_${qIdx}_$opt")
                                ) {
                                    Text(
                                        text = opt,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface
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

/**
 * Standalone Custom A4 OMR Blanka Generator Dialog with Live Miniature Layout Preview.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomOmrBlankGeneratorDialog(
    centerName: String,
    initialTitle: String = "OMR Javob Varaqasi",
    initialSubject: String = "Matematika",
    initialClosedCount: Int = 30,
    initialOptionCount: Int = 4,
    initialOpenCount: Int = 5,
    initialAnswerKey: List<String> = emptyList(),
    onDismiss: () -> Unit,
    onGeneratePdf: suspend (OmrBlankSheetConfig) -> Result<File>,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var title by remember { mutableStateOf(initialTitle) }
    var subject by remember { mutableStateOf(initialSubject) }
    var closedCount by remember { mutableIntStateOf(initialClosedCount.coerceIn(5, 60)) }
    var optionCount by remember { mutableIntStateOf(initialOptionCount.coerceIn(4, 5)) }
    var openCount by remember { mutableIntStateOf(initialOpenCount.coerceIn(0, 15)) }
    var variantLabel by remember { mutableStateOf("") }
    var includeCodeGrid by remember { mutableStateOf(true) }
    var exportAsMasterKey by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.DocumentScanner, contentDescription = null, tint = PrimaryBlue)
                Spacer(Modifier.width(8.dp))
                Text("OMR Blanka Varaqasi Yaratish", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 470.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Imtihon / Blanka sarlavhasi") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = { Text("Fan") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Yopiq savollar soni: $closedCount ta",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(10, 20, 30, 40, 50, 60).forEach { cnt ->
                        FilterChip(
                            selected = closedCount == cnt,
                            onClick = { closedCount = cnt },
                            label = { Text("$cnt") }
                        )
                    }
                }

                Text(
                    text = "Variant harflari",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = optionCount == 4,
                        onClick = { optionCount = 4 },
                        label = { Text("4 ta (A–D)") }
                    )
                    FilterChip(
                        selected = optionCount == 5,
                        onClick = { optionCount = 5 },
                        label = { Text("5 ta (A–E)") }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Ochiq savollar (yozma): $openCount ta",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { if (openCount > 0) openCount-- }) {
                            Icon(Icons.Default.Remove, contentDescription = "Kamaytirish")
                        }
                        Text("$openCount", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        IconButton(onClick = { if (openCount < 15) openCount++ }) {
                            Icon(Icons.Default.Add, contentDescription = "Qo'shish")
                        }
                    }
                }

                Text("Variant belgisi (ixtiyoriy)", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("" to "Bo'sh", "A" to "A", "B" to "B", "C" to "C", "D" to "D").forEach { (code, lbl) ->
                        FilterChip(
                            selected = variantLabel == code,
                            onClick = { variantLabel = code },
                            label = { Text(lbl) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("O'quvchi ID kod kataklari", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = includeCodeGrid, onCheckedChange = { includeCodeGrid = it })
                }

                if (initialAnswerKey.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("EvalBee Kalit varaqasi (bo'yalgan)", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = exportAsMasterKey, onCheckedChange = { exportAsMasterKey = it })
                    }
                }

                // Miniature Live A4 OMR Blanka Preview Canvas
                Text("Varaqa ko'rinishi (A4 andoza):", style = MaterialTheme.typography.labelMedium, color = PrimaryBlue)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White)
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                        .padding(8.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        val mk = 6.dp.toPx()
                        drawRect(Color.Black, Offset(0f, 0f), Size(mk, mk))
                        drawRect(Color.Black, Offset(w - mk, 0f), Size(mk, mk))
                        drawRect(Color.Black, Offset(0f, h - mk), Size(mk, mk))
                        drawRect(Color.Black, Offset(w - mk, h - mk), Size(mk, mk))

                        // Header bar
                        drawRect(Color(0xFF1565C0), Offset(w * 0.08f, h * 0.12f), Size(w * 0.84f, 2.dp.toPx()))

                        val twoCols = closedCount > 20
                        val rowsPerCol = if (twoCols) (closedCount + 1) / 2 else closedCount
                        val previewRows = rowsPerCol.coerceAtMost(12)
                        val gridTop = h * 0.22f
                        val gridH = if (openCount > 0) h * 0.50f else h * 0.70f
                        val stepY = gridH / previewRows.coerceAtLeast(1)

                        for (c in 0 until (if (twoCols) 2 else 1)) {
                            val startX = if (!twoCols) w * 0.28f else if (c == 0) w * 0.15f else w * 0.57f
                            val spanX = if (!twoCols) w * 0.44f else w * 0.30f
                            for (r in 0 until previewRows) {
                                val cy = gridTop + (r + 0.5f) * stepY
                                for (o in 0 until optionCount) {
                                    val cx = startX + (o + 0.5f) * (spanX / optionCount)
                                    val shouldFill = exportAsMasterKey && (o == ((r + c) % optionCount))
                                    if (shouldFill) {
                                        drawCircle(Color(0xFF0F172A), radius = 2.4.dp.toPx(), center = Offset(cx, cy))
                                    } else {
                                        drawCircle(
                                            color = Color(0xFF334155),
                                            radius = 2.4.dp.toPx(),
                                            center = Offset(cx, cy),
                                            style = Stroke(width = 0.8.dp.toPx())
                                        )
                                    }
                                }
                            }
                        }

                        if (openCount > 0) {
                            val openTop = h * 0.76f
                            val boxes = openCount.coerceAtMost(4)
                            val bw = (w * 0.82f) / boxes
                            for (i in 0 until boxes) {
                                drawRect(
                                    color = Color(0xFF64748B),
                                    topLeft = Offset(w * 0.09f + i * bw + 2f, openTop),
                                    size = Size(bw - 4f, h * 0.15f),
                                    style = Stroke(width = 1.dp.toPx())
                                )
                            }
                        }
                    }
                    Text(
                        text = "$closedCount yopiq (${OmrProcessor.optionsForCount(optionCount).joinToString("/")}) + $openCount ochiq",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF1565C0),
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 2.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isExporting && title.isNotBlank(),
                onClick = {
                    isExporting = true
                    val config = OmrBlankSheetConfig(
                        title = title.trim(),
                        centerName = centerName.ifBlank { "Ta'lim Nazorati Markazi" },
                        subject = subject.trim().ifBlank { "Umumiy" },
                        variantLabel = variantLabel,
                        closedQuestionCount = closedCount,
                        optionCount = optionCount,
                        openQuestionCount = openCount,
                        includeVariantGrid = true,
                        includeStudentCodeGrid = includeCodeGrid,
                        answerKeyPreview = if (exportAsMasterKey) initialAnswerKey else emptyList()
                    )
                    scope.launch {
                        val res = onGeneratePdf(config)
                        isExporting = false
                        res.onSuccess { file ->
                            val shared = shareFileWithProvider(context, file, "application/pdf")
                            if (!shared) {
                                onShowMessage("OMR blanka yaratildi (${file.name}), ulashish ilovasi topilmadi.")
                            }
                            onDismiss()
                        }.onFailure { err ->
                            onShowMessage(err.localizedMessage ?: "PDF yaratishda xatolik.")
                        }
                    }
                },
                modifier = Modifier.testTag("export_custom_omr_blank_confirm_btn")
            ) {
                Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isExporting) "Yaratilmoqda..." else "PDF yaratish")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Bekor qilish") }
        }
    )
}

private fun decodeBitmapFromUri(context: Context, uri: Uri): Bitmap? {
    return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                decoder.isMutableRequired = true
            }
        } else {
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
        }
    } catch (_: Exception) {
        null
    }
}
