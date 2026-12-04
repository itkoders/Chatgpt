package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.documents.DocumentImportExportEngine
import com.example.domain.model.AssessmentTest
import com.example.domain.model.OmrBlankSheetConfig
import com.example.domain.model.QuestionType
import com.example.domain.model.StudentRecord
import com.example.domain.model.TestAttempt
import com.example.domain.model.TestQuestion
import com.example.ui.components.CleanCard
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.HelperTipBanner
import com.example.ui.components.StatusPill
import com.example.ui.components.shareFileWithProvider
import com.example.ui.theme.ErrorContainer
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.OnPrimaryContainerBlue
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TestsScreen(
    data: SessionData,
    lastAttempt: TestAttempt?,
    onClearLastAttempt: () -> Unit,
    onCreateTest: (String, String, String, Int, List<TestQuestion>) -> Unit,
    onImportFromFile: (Uri, String, (List<TestQuestion>) -> Unit) -> Unit,
    onStartOnlineTest: (AssessmentTest, StudentRecord) -> Unit,
    onOpenOmrScanner: (AssessmentTest) -> Unit,
    onPrintOmrPdf: suspend (AssessmentTest) -> Result<File>,
    onPrintOmrKeyPdf: suspend (AssessmentTest) -> Result<File> = { Result.failure(IllegalStateException("Mavjud emas")) },
    onPrintCustomBlankPdf: suspend (OmrBlankSheetConfig) -> Result<File> = { Result.failure(IllegalStateException("Mavjud emas")) },
    onDuplicateTest: (AssessmentTest) -> Unit = {},
    onDeleteTest: (String) -> Unit = {},
    onShowMessage: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showCreateDialog by remember { mutableStateOf(false) }
    var showCustomBlankDialog by remember { mutableStateOf(false) }
    var selectStudentTest by remember { mutableStateOf<AssessmentTest?>(null) }
    var printingTestId by remember { mutableStateOf<String?>(null) }
    var selectedGroupFilter by remember { mutableStateOf<String?>(null) }
    var attemptsDialogTest by remember { mutableStateOf<AssessmentTest?>(null) }
    var reviewAttemptPair by remember { mutableStateOf<Pair<AssessmentTest, TestAttempt>?>(null) }
    var deleteConfirmTest by remember { mutableStateOf<AssessmentTest?>(null) }

    val canManageTests = data.isAdmin || data.myTeacherRecord?.canManageTests != false

    val filteredTests = remember(data.tests, selectedGroupFilter) {
        if (selectedGroupFilter == null) data.tests
        else data.tests.filter { it.groupId == selectedGroupFilter || it.groupId.isBlank() }
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            if (canManageTests) {
                FloatingActionButton(
                    onClick = { showCreateDialog = true },
                    containerColor = PrimaryBlue,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("add_test_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Yangi test")
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 88.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (lastAttempt != null) {
                item {
                    CleanCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Oxirgi topshirilgan test natijasi", style = MaterialTheme.typography.titleMedium, color = adaptiveSuccessColor())
                            TextButton(onClick = onClearLastAttempt) { Text("Yopish") }
                        }
                        Text("${lastAttempt.testTitle} (${lastAttempt.modeEnum().labelUz})", style = MaterialTheme.typography.labelLarge)
                        Text(
                            text = "To'g'ri: ${lastAttempt.correctCount} | Xato: ${lastAttempt.wrongCount} | Foiz: ${String.format(Locale.US, "%.1f%%", lastAttempt.percentage)}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "Rasch Theta: ${String.format(Locale.US, "%.2f", lastAttempt.raschTheta)} (SE: ${String.format(Locale.US, "%.2f", lastAttempt.raschSe)})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (lastAttempt.wrongQuestions.isNotEmpty()) {
                            Text(
                                text = "Xato qilingan savollar: ${lastAttempt.wrongQuestions.joinToString(", ")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            item {
                HelperTipBanner(
                    title = "Yopiq/Ochiq testlar va OMR Blanka studiyasi",
                    body = "• Testlar \"Yopiq (A–D/A–E)\" va \"Ochiq (yozma javob)\" savollarni qo'llab-quvvatlaydi.\n" +
                        "• Istalgan savol soni uchun bo'sh OMR javob varaqasini (Blanka PDF) alohida yaratib chop eting."
                )
            }

            item {
                CleanCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Mustaqil OMR Blanka Yaratuvchi",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Savol matni kiritmasdan 10–60 yopiq + 0–15 ochiq savolli A4 PDF blanka yarating.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = { showCustomBlankDialog = true },
                            modifier = Modifier.testTag("open_custom_blank_generator_button")
                        ) {
                            Icon(Icons.Default.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Blanka PDF", maxLines = 1)
                        }
                    }
                }
            }

            if (data.groups.isNotEmpty()) {
                item {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = selectedGroupFilter == null,
                            onClick = { selectedGroupFilter = null },
                            label = { Text("Barcha testlar") }
                        )
                        data.groups.forEach { g ->
                            FilterChip(
                                selected = selectedGroupFilter == g.id,
                                onClick = { selectedGroupFilter = g.id },
                                label = { Text(g.name) }
                            )
                        }
                    }
                }
            }

            if (filteredTests.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "Testlar hali yaratilmagan",
                        subtitle = "Qo'lda yarating yoki Excel (.xlsx/.csv) / Word (.docx) faylidan yuklang."
                    )
                }
            } else {
                items(filteredTests, key = { it.id }) { test ->
                    val attemptsCount = data.attempts.count { it.testId == test.id }
                    val groupLabel = data.groups.firstOrNull { it.id == test.groupId }?.name ?: "Barcha guruhlar"
                    CleanCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(test.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                val closedCnt = test.closedQuestions().size
                                val openCnt = test.openQuestions().size
                                Text(
                                    text = "${test.subject} • $groupLabel • $closedCnt yopiq / $openCnt ochiq • ${test.durationMinutes} daq",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                StatusPill(
                                    text = "$attemptsCount topshiriq",
                                    containerColor = PrimaryContainerBlue,
                                    contentColor = PrimaryBlue
                                )
                                if (canManageTests) {
                                    IconButton(
                                        onClick = { deleteConfirmTest = test },
                                        modifier = Modifier.testTag("delete_test_button_${test.id}")
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Testni o'chirish",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                        if (test.anchorCalibrated) {
                            Spacer(Modifier.height(6.dp))
                            StatusPill(
                                text = "Anchor kalibrlangan (umumiy Rasch shkalasi)",
                                containerColor = SuccessContainer,
                                contentColor = SuccessGreen
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { selectStudentTest = test },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("start_online_${test.id}")
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Onlayn", maxLines = 1)
                            }
                            OutlinedButton(
                                enabled = printingTestId == null,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                onClick = {
                                    printingTestId = test.id
                                    scope.launch {
                                        val res = onPrintOmrPdf(test)
                                        printingTestId = null
                                        res.onSuccess { pdf ->
                                            val shared = shareFileWithProvider(context, pdf, "application/pdf")
                                            if (!shared) {
                                                onShowMessage("OMR varaqasi yaratildi (${pdf.name}), ulashish ilovasi topilmadi.")
                                            }
                                        }.onFailure { err ->
                                            onShowMessage(err.localizedMessage ?: "PDF yaratishda xatolik.")
                                        }
                                    }
                                }
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (printingTestId == test.id) "Yaratilmoqda..." else "Varaqa PDF", maxLines = 1)
                            }
                            OutlinedButton(
                                enabled = printingTestId == null,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                onClick = {
                                    printingTestId = "${test.id}_key"
                                    scope.launch {
                                        val res = onPrintOmrKeyPdf(test)
                                        printingTestId = null
                                        res.onSuccess { pdf ->
                                            val shared = shareFileWithProvider(context, pdf, "application/pdf")
                                            if (!shared) {
                                                onShowMessage("EvalBee kalit varaqasi yaratildi (${pdf.name}).")
                                            }
                                        }.onFailure { err ->
                                            onShowMessage(err.localizedMessage ?: "PDF yaratishda xatolik.")
                                        }
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Kalit PDF", maxLines = 1)
                            }
                            OutlinedButton(
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                onClick = { onOpenOmrScanner(test) }
                            ) {
                                Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("OMR skaner", maxLines = 1)
                            }
                            if (attemptsCount > 0) {
                                OutlinedButton(
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                    onClick = { attemptsDialogTest = test }
                                ) {
                                    Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Natijalar ($attemptsCount)", maxLines = 1)
                                }
                            }
                            if (canManageTests) {
                                OutlinedButton(
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                    onClick = { onDuplicateTest(test) }
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Nusxa olish", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCustomBlankDialog) {
        CustomOmrBlankGeneratorDialog(
            centerName = data.center.name,
            initialSubject = data.groups.firstOrNull()?.subject ?: "Matematika",
            onDismiss = { showCustomBlankDialog = false },
            onGeneratePdf = onPrintCustomBlankPdf,
            onShowMessage = onShowMessage
        )
    }

    if (showCreateDialog) {
        CreateTestDialog(
            data = data,
            onDismiss = { showCreateDialog = false },
            onImportFromFile = onImportFromFile,
            onShowMessage = onShowMessage,
            onSave = { title, subj, groupId, dur, questions ->
                onCreateTest(title, subj, groupId, dur, questions)
                showCreateDialog = false
            }
        )
    }

    deleteConfirmTest?.let { t ->
        AlertDialog(
            onDismissRequest = { deleteConfirmTest = null },
            title = { Text("Testni o'chirish") },
            text = { Text("\"${t.title}\" testini o'chirishni tasdiqlaysizmi?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteTest(t.id)
                        deleteConfirmTest = null
                    },
                    modifier = Modifier.testTag("confirm_delete_test_button")
                ) {
                    Text("O'chirish", color = ErrorRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmTest = null }) { Text("Bekor qilish") }
            }
        )
    }

    attemptsDialogTest?.let { targetTest ->
        val testAttempts = data.attempts.filter { it.testId == targetTest.id }
            .sortedByDescending { it.submittedAtEpoch }
        val qStats = remember(targetTest.id, data.attempts) {
            MainViewModel.computeQuestionAccuracyStats(targetTest, data.attempts)
        }
        AlertDialog(
            onDismissRequest = { attemptsDialogTest = null },
            title = { Text("${targetTest.title} — Natijalar") },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (qStats.isNotEmpty() && testAttempts.isNotEmpty()) {
                        Text(
                            text = "Savollar bo'yicha aniqlik xaritasi",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        qStats.forEach { stat ->
                            val isHard = stat.accuracyPercent < 50.0
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${stat.questionIndex}-savol (To'g'ri: ${stat.correctOption})",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "${String.format(Locale.US, "%.0f%%", stat.accuracyPercent)} (${stat.correctCount}/${stat.attemptCount})",
                                            style = MaterialTheme.typography.bodySmall.merge(TabularNumberStyle),
                                            color = if (isHard) ErrorRed else adaptiveSuccessColor()
                                        )
                                    }
                                    if (isHard) {
                                        StatusPill(
                                            text = "Qiyin",
                                            containerColor = ErrorContainer,
                                            contentColor = ErrorRed
                                        )
                                    }
                                }
                            }
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    }
                    if (testAttempts.isEmpty()) {
                        Text("Topshiriqlar hali yo'q.")
                    } else {
                        Text(
                            text = "Topshirgan o'quvchilar (${testAttempts.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        testAttempts.forEach { att ->
                            val stName = data.students.firstOrNull { it.id == att.studentId }?.fullName ?: "O'quvchi"
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        attemptsDialogTest = null
                                        reviewAttemptPair = targetTest to att
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(stName, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = "${att.modeEnum().labelUz} • ${att.correctCount}/${att.correctCount + att.wrongCount} • θ=${String.format(Locale.US, "%.2f", att.raschTheta)}",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                    StatusPill(
                                        text = String.format(Locale.US, "%.1f%%", att.percentage),
                                        containerColor = if (att.percentage >= 70.0) SuccessContainer else WarningContainer,
                                        contentColor = if (att.percentage >= 70.0) SuccessGreen else WarningAmber
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { attemptsDialogTest = null }) { Text("Yopish") }
            }
        )
    }

    reviewAttemptPair?.let { (test, attempt) ->
        PortalTestResultReviewDialog(
            test = test,
            attempt = attempt,
            onDismiss = { reviewAttemptPair = null }
        )
    }

    selectStudentTest?.let { chosenTest ->
        if (data.students.isEmpty()) {
            AlertDialog(
                onDismissRequest = { selectStudentTest = null },
                title = { Text("O'quvchi kerak") },
                text = { Text("Test topshirish uchun avval O'quvchilar bo'limidan o'quvchi qo'shing.") },
                confirmButton = { TextButton(onClick = { selectStudentTest = null }) { Text("Yopish") } }
            )
        } else {
            StudentPickerForTestDialog(
                test = chosenTest,
                students = data.students,
                onDismiss = { selectStudentTest = null },
                onStart = { student ->
                    selectStudentTest = null
                    onStartOnlineTest(chosenTest, student)
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StudentPickerForTestDialog(
    test: AssessmentTest,
    students: List<StudentRecord>,
    onDismiss: () -> Unit,
    onStart: (StudentRecord) -> Unit
) {
    var selected by remember { mutableStateOf(students.first()) }
    var open by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Test topshiruvchi o'quvchi") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${test.title} (${test.durationMinutes} daqiqa)", style = MaterialTheme.typography.bodyMedium)
                ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = !open }) {
                    OutlinedTextField(
                        value = selected.fullName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("O'quvchini tanlang") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = open) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        students.forEach { st ->
                            DropdownMenuItem(
                                text = { Text("${st.fullName} (${st.groupName})") },
                                onClick = { selected = st; open = false }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onStart(selected) }) { Text("Boshlash") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Bekor qilish") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun CreateTestDialog(
    data: SessionData,
    onDismiss: () -> Unit,
    onImportFromFile: (Uri, String, (List<TestQuestion>) -> Unit) -> Unit,
    onShowMessage: (String) -> Unit,
    onSave: (String, String, String, Int, List<TestQuestion>) -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    var title by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("") }
    var durationStr by remember { mutableStateOf("30") }
    var selectedGroupId by remember { mutableStateOf(data.groups.firstOrNull()?.id.orEmpty()) }
    var groupMenuOpen by remember { mutableStateOf(false) }
    var questions by remember { mutableStateOf(listOf<TestQuestion>()) }

    // Builder mode: 0 = Detailed Q (Yopiq & Ochiq), 1 = EvalBee Fast OMR Key Builder
    var builderTab by remember { mutableIntStateOf(0) }

    // Detailed builder state
    var qType by remember { mutableStateOf(QuestionType.YOPIQ) }
    var includeOptionE by remember { mutableStateOf(false) }
    var qText by remember { mutableStateOf("") }
    var optA by remember { mutableStateOf("") }
    var optB by remember { mutableStateOf("") }
    var optC by remember { mutableStateOf("") }
    var optD by remember { mutableStateOf("") }
    var optE by remember { mutableStateOf("") }
    var correct by remember { mutableStateOf("A") }
    var openExpectedAnswer by remember { mutableStateOf("") }
    var anchorId by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    // EvalBee Fast Key state
    var fastClosedCount by remember { mutableIntStateOf(20) }
    var fastOptionCount by remember { mutableIntStateOf(4) }
    var fastOpenCount by remember { mutableIntStateOf(0) }
    val fastClosedKeys = remember { mutableStateMapOf<Int, String>() }
    val fastOpenKeys = remember { mutableStateMapOf<Int, String>() }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri) ?: uri.toString()
            onImportFromFile(uri, mime) { imported ->
                questions = questions + imported.mapIndexed { idx, q ->
                    q.copy(index = (questions.size + idx + 1).toLong())
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Yangi test yaratish (Yopiq + Ochiq)") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; validationError = null },
                    label = { Text("Test nomi *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = subject,
                        onValueChange = { subject = it },
                        label = { Text("Fan") },
                        singleLine = true,
                        modifier = Modifier.weight(1.3f)
                    )
                    OutlinedTextField(
                        value = durationStr,
                        onValueChange = { durationStr = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Daqiqa") },
                        singleLine = true,
                        modifier = Modifier.weight(0.8f)
                    )
                }

                if (data.groups.isNotEmpty()) {
                    val selectedGrpLabel = data.groups.firstOrNull { it.id == selectedGroupId }?.name ?: "Barcha guruhlar (Markaz bo'ylab)"
                    ExposedDropdownMenuBox(expanded = groupMenuOpen, onExpandedChange = { groupMenuOpen = !groupMenuOpen }) {
                        OutlinedTextField(
                            value = selectedGrpLabel,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Guruhga biriktirish") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = groupMenuOpen) },
                            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true).fillMaxWidth()
                        )
                        ExposedDropdownMenu(expanded = groupMenuOpen, onDismissRequest = { groupMenuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Barcha guruhlar (Markaz bo'ylab)") },
                                onClick = { selectedGroupId = ""; groupMenuOpen = false }
                            )
                            data.groups.forEach { grp ->
                                DropdownMenuItem(
                                    text = { Text("${grp.name} (${grp.subject})") },
                                    onClick = {
                                        selectedGroupId = grp.id
                                        if (subject.isBlank()) subject = grp.subject
                                        groupMenuOpen = false
                                    }
                                )
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = builderTab == 0,
                        onClick = { builderTab = 0 },
                        label = { Text("Savol tuzish (Yopiq/Ochiq)") },
                        modifier = Modifier.testTag("test_tab_detailed")
                    )
                    FilterChip(
                        selected = builderTab == 1,
                        onClick = { builderTab = 1 },
                        label = { Text("EvalBee Tezkor Kalit") },
                        modifier = Modifier.testTag("test_tab_evalbee_fast")
                    )
                }

                if (builderTab == 0) {
                    OutlinedButton(
                        onClick = {
                            filePicker.launch(
                                arrayOf(
                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                    "text/csv",
                                    "text/plain"
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.UploadFile, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Excel (.xlsx/.csv) yoki Word (.docx) import")
                    }

                    TextButton(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(DocumentImportExportEngine.sampleTestTemplateCsv()))
                            onShowMessage("CSV namuna shabloni buferga nusxalandi.")
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Namuna CSV shablonini nusxalash")
                    }

                    if (questions.isNotEmpty()) {
                        Text(
                            "Qo'shilgan savollar (${questions.size} ta):",
                            style = MaterialTheme.typography.labelLarge,
                            color = PrimaryBlue
                        )
                        questions.forEachIndexed { idx, q ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${idx + 1}. [${q.typeEnum().shortBadgeUz}] ${q.text.take(28)} → ${q.correctOption}",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = {
                                        questions = questions.filterIndexed { i, _ -> i != idx }
                                            .mapIndexed { i, item -> item.copy(index = (i + 1).toLong()) }
                                    }
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "O'chirish", modifier = Modifier.size(16.dp), tint = ErrorRed)
                                }
                            }
                        }
                    }

                    HorizontalDivider()
                    Text(
                        "Savol qo'shish (Jami: ${questions.size} ta)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        QuestionType.entries.forEach { qt ->
                            FilterChip(
                                selected = qType == qt,
                                onClick = { qType = qt; validationError = null },
                                label = { Text(qt.labelUz) },
                                modifier = Modifier.testTag("create_q_type_${qt.name}")
                            )
                        }
                    }

                    OutlinedTextField(
                        value = qText,
                        onValueChange = { qText = it },
                        label = { Text("Savol matni *") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (qType == QuestionType.YOPIQ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(value = optA, onValueChange = { optA = it }, label = { Text("A") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = optB, onValueChange = { optB = it }, label = { Text("B") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(value = optC, onValueChange = { optC = it }, label = { Text("C") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = optD, onValueChange = { optD = it }, label = { Text("D") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("5-variant (E) qo'shish", style = MaterialTheme.typography.bodySmall)
                            Switch(
                                checked = includeOptionE,
                                onCheckedChange = {
                                    includeOptionE = it
                                    if (!it && correct == "E") correct = "A"
                                }
                            )
                        }
                        if (includeOptionE) {
                            OutlinedTextField(
                                value = optE,
                                onValueChange = { optE = it },
                                label = { Text("E variant") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        val optKeys = if (includeOptionE) listOf("A", "B", "C", "D", "E") else listOf("A", "B", "C", "D")
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            optKeys.forEach { opt ->
                                FilterChip(
                                    selected = correct == opt,
                                    onClick = { correct = opt },
                                    label = { Text(opt) }
                                )
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = openExpectedAnswer,
                            onValueChange = { openExpectedAnswer = it },
                            label = { Text("To'g'ri yozma javob * (bir nechta bo'lsa ; bilan)") },
                            placeholder = { Text("Masalan: 42; 42.0") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("create_open_expected_input")
                        )
                    }

                    OutlinedTextField(
                        value = anchorId,
                        onValueChange = { anchorId = it },
                        label = { Text("Anchor ID (ixtiyoriy, Rasch kalibrlash)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            if (qText.isBlank()) {
                                validationError = "Avval savol matnini kiriting."
                            } else if (qType == QuestionType.OCHIQ && openExpectedAnswer.isBlank()) {
                                validationError = "Ochiq savol uchun to'g'ri yozma javobni kiriting."
                            } else {
                                val nextIdx = (questions.size + 1).toLong()
                                val createdQ = if (qType == QuestionType.OCHIQ) {
                                    TestQuestion(
                                        index = nextIdx,
                                        text = qText.trim(),
                                        correctOption = openExpectedAnswer.trim(),
                                        anchorId = anchorId.trim(),
                                        type = QuestionType.OCHIQ.name
                                    )
                                } else {
                                    TestQuestion(
                                        index = nextIdx,
                                        text = qText.trim(),
                                        optionA = optA.ifBlank { "A" },
                                        optionB = optB.ifBlank { "B" },
                                        optionC = optC.ifBlank { "C" },
                                        optionD = optD.ifBlank { "D" },
                                        optionE = if (includeOptionE) optE.ifBlank { "E" } else "",
                                        correctOption = correct,
                                        anchorId = anchorId.trim(),
                                        type = QuestionType.YOPIQ.name
                                    )
                                }
                                questions = questions + createdQ
                                qText = ""; optA = ""; optB = ""; optC = ""; optD = ""; optE = ""
                                openExpectedAnswer = ""; anchorId = ""; validationError = null
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("add_question_to_test_button")
                    ) {
                        Text("Savolni ro'yxatga qo'shish")
                    }
                } else {
                    // EvalBee Fast Key Builder
                    Text(
                        text = "Matnsiz tezkor OMR kaliti: Yopiq (${fastClosedCount} ta) + Ochiq (${fastOpenCount} ta)",
                        style = MaterialTheme.typography.labelLarge,
                        color = PrimaryBlue
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(10, 15, 20, 30, 40, 50).forEach { cnt ->
                            FilterChip(
                                selected = fastClosedCount == cnt,
                                onClick = { fastClosedCount = cnt },
                                label = { Text("$cnt yopiq") }
                            )
                        }
                        listOf(4, 5).forEach { oCnt ->
                            FilterChip(
                                selected = fastOptionCount == oCnt,
                                onClick = { fastOptionCount = oCnt },
                                label = { Text(if (oCnt == 4) "A–D" else "A–E") }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Ochiq savollar: $fastOpenCount ta", style = MaterialTheme.typography.labelLarge)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { if (fastOpenCount > 0) fastOpenCount-- }) {
                                Icon(Icons.Default.Remove, contentDescription = "Kamaytirish")
                            }
                            Text("$fastOpenCount", fontWeight = FontWeight.Bold)
                            IconButton(onClick = { if (fastOpenCount < 15) fastOpenCount++ }) {
                                Icon(Icons.Default.Add, contentDescription = "Qo'shish")
                            }
                        }
                    }
                    EvalBeeBubbleKeyEditor(
                        questionCount = fastClosedCount,
                        optionCount = fastOptionCount,
                        selectedKeys = fastClosedKeys,
                        onKeyChanged = { qIdx, opt -> fastClosedKeys[qIdx] = opt },
                        onBulkApply = { parsed ->
                            parsed.forEachIndexed { idx, opt -> fastClosedKeys[idx + 1] = opt }
                        }
                    )
                    (1..fastOpenCount).forEach { openIdx ->
                        val qNum = fastClosedCount + openIdx
                        OutlinedTextField(
                            value = fastOpenKeys[openIdx].orEmpty(),
                            onValueChange = { fastOpenKeys[openIdx] = it },
                            label = { Text("$qNum-savol (Ochiq) javobi") },
                            placeholder = { Text("Masalan: 42 yoki TO'G'RI") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = ErrorRed
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val finalQuestions = if (builderTab == 1) {
                    val closedQs = (1..fastClosedCount).map { qIdx ->
                        TestQuestion(
                            index = qIdx.toLong(),
                            text = "$qIdx-savol (OMR)",
                            optionA = "A",
                            optionB = "B",
                            optionC = "C",
                            optionD = "D",
                            optionE = if (fastOptionCount == 5) "E" else "",
                            correctOption = fastClosedKeys[qIdx] ?: "A",
                            type = QuestionType.YOPIQ.name
                        )
                    }
                    val openQs = (1..fastOpenCount).map { oIdx ->
                        val qNum = fastClosedCount + oIdx
                        TestQuestion(
                            index = qNum.toLong(),
                            text = "$qNum-savol (Ochiq yozma)",
                            correctOption = fastOpenKeys[oIdx]?.trim().orEmpty().ifBlank { "TO'G'RI" },
                            type = QuestionType.OCHIQ.name
                        )
                    }
                    closedQs + openQs
                } else if (qText.isNotBlank()) {
                    val nextIdx = (questions.size + 1).toLong()
                    val pendingQ = if (qType == QuestionType.OCHIQ) {
                        TestQuestion(
                            index = nextIdx,
                            text = qText.trim(),
                            correctOption = openExpectedAnswer.trim().ifBlank { "TO'G'RI" },
                            anchorId = anchorId.trim(),
                            type = QuestionType.OCHIQ.name
                        )
                    } else {
                        TestQuestion(
                            index = nextIdx,
                            text = qText.trim(),
                            optionA = optA.ifBlank { "A" },
                            optionB = optB.ifBlank { "B" },
                            optionC = optC.ifBlank { "C" },
                            optionD = optD.ifBlank { "D" },
                            optionE = if (includeOptionE) optE.ifBlank { "E" } else "",
                            correctOption = correct,
                            anchorId = anchorId.trim(),
                            type = QuestionType.YOPIQ.name
                        )
                    }
                    questions + pendingQ
                } else {
                    questions
                }
                when {
                    title.isBlank() -> validationError = "Test nomini kiriting."
                    finalQuestions.isEmpty() -> validationError = "Kamida 1 ta savol qo'shing yoki fayldan import qiling."
                    else -> onSave(title, subject, selectedGroupId, durationStr.toIntOrNull() ?: 30, finalQuestions)
                }
            }) { Text("Testni saqlash") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Bekor qilish") } }
    )
}

@Composable
fun OnlineTestRunnerScreen(
    test: AssessmentTest,
    student: StudentRecord,
    onSubmit: (attemptKey: String, answers: List<String>) -> Unit
) {
    val questions = remember(test) { test.questions.sortedBy { it.index } }
    val attemptKey = remember(test.id, student.id) { MainViewModel.newAttemptKey() }
    val selectedAnswers = remember(test.id, student.id) { mutableStateMapOf<Int, String>() }
    var remainingSeconds by remember(test.id) { mutableIntStateOf(test.durationMinutes.toInt().coerceAtLeast(1) * 60) }
    var submitted by remember { mutableStateOf(false) }

    LaunchedEffect(test.id, submitted) {
        while (remainingSeconds > 0 && !submitted) {
            delay(1000L)
            remainingSeconds--
        }
        if (remainingSeconds <= 0 && !submitted) {
            submitted = true
            val ans = questions.indices.map { idx -> selectedAnswers[idx].orEmpty() }
            onSubmit(attemptKey, ans)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(
            color = PrimaryContainerBlue,
            contentColor = OnPrimaryContainerBlue,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(test.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("O'quvchi: ${student.fullName} • Avto-saqlash faol", style = MaterialTheme.typography.bodySmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Timer, contentDescription = null, tint = PrimaryBlue)
                    Spacer(Modifier.width(4.dp))
                    val mins = remainingSeconds / 60
                    val secs = remainingSeconds % 60
                    Text(
                        text = String.format(Locale.US, "%02d:%02d", mins, secs),
                        style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle),
                        fontWeight = FontWeight.Bold,
                        color = if (remainingSeconds < 60) ErrorRed else PrimaryBlue
                    )
                }
            }
        }
        LinearProgressIndicator(
            progress = {
                if (questions.isEmpty()) 0f else selectedAnswers.count { !it.value.isBlank() }.toFloat() / questions.size.toFloat()
            },
            modifier = Modifier.fillMaxWidth()
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(questions) { idx, q ->
                CleanCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${q.index}. ${q.text.ifBlank { "${q.index}-savol" }}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(6.dp))
                        StatusPill(
                            text = q.typeEnum().shortBadgeUz,
                            containerColor = if (q.typeEnum() == QuestionType.OCHIQ) WarningContainer else PrimaryContainerBlue,
                            contentColor = if (q.typeEnum() == QuestionType.OCHIQ) WarningAmber else PrimaryBlue
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    if (q.typeEnum() == QuestionType.OCHIQ) {
                        OutlinedTextField(
                            value = selectedAnswers[idx].orEmpty(),
                            onValueChange = { selectedAnswers[idx] = it },
                            label = { Text("Yozma javobingizni kiriting") },
                            placeholder = { Text("Masalan: 42") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("online_open_answer_$idx")
                        )
                    } else {
                        val opts = q.availableOptions()
                        opts.forEach { (key, label) ->
                            val isSelected = selectedAnswers[idx] == key
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .selectable(
                                        selected = isSelected,
                                        onClick = { selectedAnswers[idx] = key },
                                        role = Role.RadioButton
                                    )
                                    .padding(horizontal = 4.dp, vertical = 6.dp)
                            ) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = null
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("$key) $label", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }

        Surface(shadowElevation = 6.dp, modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = {
                    if (!submitted) {
                        submitted = true
                        val ans = questions.indices.map { idx -> selectedAnswers[idx].orEmpty() }
                        onSubmit(attemptKey, ans)
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = PrimaryBlue,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .height(50.dp)
                    .testTag("submit_online_test_button")
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Testni yakunlash va tekshirish")
            }
        }
    }
}
