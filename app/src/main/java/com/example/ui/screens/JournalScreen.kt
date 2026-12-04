package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.AttendanceRecord
import com.example.domain.model.AttendanceStatus
import com.example.domain.model.HomeworkRecord
import com.example.domain.model.StudentRecord
import com.example.ui.components.CleanCard
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.HelperTipBanner
import com.example.ui.components.StatusPill
import com.example.ui.components.shareFileWithProvider
import com.example.ui.theme.ErrorContainer
import com.example.ui.theme.ErrorRed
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
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private val FROZEN_COL_WIDTH = 148.dp
private val DATE_COL_WIDTH = 72.dp
private val CELL_HEIGHT = 56.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JournalScreen(
    data: SessionData,
    onSaveJournalCell: (
        student: StudentRecord,
        date: String,
        attendanceStatus: AttendanceStatus,
        attendanceNote: String,
        existingAttendance: AttendanceRecord?,
        gradeScore: Int?,
        homeworkTitle: String,
        teacherComment: String,
        existingHomework: HomeworkRecord?
    ) -> Unit,
    onMarkGroupAllPresent: (List<StudentRecord>, String) -> Unit,
    onBatchGradeGroup: (List<StudentRecord>, String, String, Int, String) -> Unit,
    onExportJournal: suspend (asExcel: Boolean, groupName: String, monthKey: String, students: List<StudentRecord>) -> Result<File>,
    onOpenStudentDetail: (String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedGroupId by remember { mutableStateOf<String?>(null) }
    var selectedMonth by remember { mutableStateOf(MainViewModel.currentMonthKey()) }
    var activeDate by remember { mutableStateOf(MainViewModel.todayDate()) }
    var searchQuery by remember { mutableStateOf("") }
    var customAddedDates by remember { mutableStateOf(setOf<String>()) }

    var editingCell by remember { mutableStateOf<Pair<StudentRecord, String>?>(null) }
    var showDatePickerDialog by remember { mutableStateOf(false) }
    var showBatchGradeDialog by remember { mutableStateOf(false) }
    var exportingType by remember { mutableStateOf<String?>(null) }

    val selectedGroupName = remember(data.groups, selectedGroupId) {
        data.groups.firstOrNull { it.id == selectedGroupId }?.name ?: "Barcha guruhlar"
    }

    val filteredStudents = remember(data.students, selectedGroupId, searchQuery) {
        data.students.filter { st ->
            (selectedGroupId == null || st.groupId == selectedGroupId) &&
                (searchQuery.isBlank() || st.fullName.contains(searchQuery, ignoreCase = true) ||
                    st.groupName.contains(searchQuery, ignoreCase = true))
        }
    }
    val filteredIds = remember(filteredStudents) { filteredStudents.map { it.id }.toSet() }
    val analyticsById = remember(data.studentAnalytics) { data.studentAnalytics.associateBy { it.student.id } }

    val monthDates = remember(data.attendance, data.homework, customAddedDates, selectedMonth, activeDate, filteredIds) {
        val set = linkedSetOf<String>()
        data.attendance
            .filter { (filteredIds.isEmpty() || it.studentId in filteredIds) && it.date.startsWith(selectedMonth) }
            .forEach { set.add(it.date) }
        data.homework
            .filter { (filteredIds.isEmpty() || it.studentId in filteredIds) && it.assignedDate.startsWith(selectedMonth) }
            .forEach { set.add(it.assignedDate) }
        customAddedDates.filter { it.startsWith(selectedMonth) }.forEach { set.add(it) }
        if (activeDate.startsWith(selectedMonth)) {
            set.add(activeDate)
        } else {
            val today = MainViewModel.todayDate()
            if (today.startsWith(selectedMonth)) {
                set.add(today)
            } else if (set.isEmpty()) {
                set.add("$selectedMonth-01")
            }
        }
        set.sorted()
    }

    val effectiveActiveDate = remember(activeDate, monthDates, selectedMonth) {
        when {
            activeDate in monthDates -> activeDate
            activeDate.startsWith(selectedMonth) -> activeDate
            else -> monthDates.lastOrNull() ?: "$selectedMonth-01"
        }
    }

    val attLookup = remember(data.attendance, selectedMonth) {
        data.attendance
            .filter { it.date.startsWith(selectedMonth) }
            .associateBy { "${it.studentId}|${it.date}" }
    }
    val hwLookup = remember(data.homework, selectedMonth) {
        data.homework
            .filter { it.assignedDate.startsWith(selectedMonth) }
            .groupBy { "${it.studentId}|${it.assignedDate}" }
            .mapValues { (_, list) -> list.maxByOrNull { it.updatedAtEpoch } }
    }

    val hScroll = rememberScrollState()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("journal_screen_list"),
        contentPadding = PaddingValues(14.dp, 12.dp, 14.dp, 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Controls Card (Month stepper, Group filter, Search, Batch Actions, Export)
        item {
            CleanCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Elektron Jurnal",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "$selectedGroupName • ${filteredStudents.size} o'quvchi",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                val nextMonth = MainViewModel.shiftMonthString(selectedMonth, -1)
                                selectedMonth = nextMonth
                                activeDate = "$nextMonth-01"
                            },
                            modifier = Modifier.testTag("journal_prev_month")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Oldingi oy")
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = PrimaryContainerBlue
                        ) {
                            Text(
                                text = selectedMonth,
                                style = MaterialTheme.typography.labelLarge.merge(TabularNumberStyle),
                                color = PrimaryBlue,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                val nextMonth = MainViewModel.shiftMonthString(selectedMonth, 1)
                                selectedMonth = nextMonth
                                activeDate = if (nextMonth == MainViewModel.currentMonthKey()) {
                                    MainViewModel.todayDate()
                                } else {
                                    "$nextMonth-01"
                                }
                            },
                            modifier = Modifier.testTag("journal_next_month")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Keyingi oy")
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Jurnaldan o'quvchi qidirish...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (data.groups.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = selectedGroupId == null,
                            onClick = { selectedGroupId = null },
                            label = { Text("Barcha guruhlar") }
                        )
                        data.groups.forEach { grp ->
                            FilterChip(
                                selected = selectedGroupId == grp.id,
                                onClick = { selectedGroupId = grp.id },
                                label = { Text(grp.name) }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Active date banner + Add date button
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Tanlangan sana: $effectiveActiveDate",
                                style = MaterialTheme.typography.labelLarge.merge(TabularNumberStyle),
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Sana sarlavhasiga bosib kun tanlang yoki yangi sana qo'shing",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = { showDatePickerDialog = true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("journal_add_date_button")
                        ) {
                            Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Sana +", maxLines = 1)
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Quick Batch & Export Actions
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        enabled = filteredStudents.isNotEmpty(),
                        onClick = {
                            onMarkGroupAllPresent(filteredStudents, effectiveActiveDate)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SuccessGreen,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("journal_mark_all_present")
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Hammaga Keldi", maxLines = 1)
                    }
                    OutlinedButton(
                        enabled = filteredStudents.isNotEmpty(),
                        onClick = { showBatchGradeDialog = true },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("journal_batch_grade")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Guruhga baho", maxLines = 1)
                    }
                    OutlinedButton(
                        enabled = filteredStudents.isNotEmpty() && exportingType == null,
                        onClick = {
                            exportingType = "xlsx"
                            scope.launch {
                                val res = onExportJournal(true, selectedGroupName, selectedMonth, filteredStudents)
                                exportingType = null
                                res.onSuccess { file ->
                                    val ok = shareFileWithProvider(
                                        context,
                                        file,
                                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                                    )
                                    if (!ok) onShowMessage("Excel yaratildi (${file.name}), ulashish ilovasi topilmadi.")
                                }.onFailure { err ->
                                    onShowMessage(err.localizedMessage ?: "Excel yaratishda xatolik.")
                                }
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("journal_export_xlsx")
                    ) {
                        if (exportingType == "xlsx") {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.TableView, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(5.dp))
                        Text("Excel", maxLines = 1)
                    }
                    OutlinedButton(
                        enabled = filteredStudents.isNotEmpty() && exportingType == null,
                        onClick = {
                            exportingType = "pdf"
                            scope.launch {
                                val res = onExportJournal(false, selectedGroupName, selectedMonth, filteredStudents)
                                exportingType = null
                                res.onSuccess { file ->
                                    val ok = shareFileWithProvider(context, file, "application/pdf")
                                    if (!ok) onShowMessage("PDF yaratildi (${file.name}), ulashish ilovasi topilmadi.")
                                }.onFailure { err ->
                                    onShowMessage(err.localizedMessage ?: "PDF yaratishda xatolik.")
                                }
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("journal_export_pdf")
                    ) {
                        if (exportingType == "pdf") {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(5.dp))
                        Text("PDF", maxLines = 1)
                    }
                }
            }
        }

        // 2. Legend + Helpful Guide
        item {
            HelperTipBanner(
                title = "Excel jurnal qanday ishlaydi?",
                body = "• Chap ustundagi o'quvchilar ro'yxati qotirilgan — sanalarni chap/o'ngga bemalol suring.\n" +
                    "• Istalgan katakchaga bosing — davomat (Keldi/Kechikdi/Kelmadi/Sababli) va 0–100 ballni 1 oynada qo'yasiz.\n" +
                    "• Ranglar: 85–100 yashil, 70–84 ko'k, 50–69 sariq, <50 qizil. K=Keldi, Kch=Kechikdi, Y=Kelmadi, S=Sababli."
            )
        }

        // 3. Excel Matrix Sheet
        if (filteredStudents.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "Jurnal uchun o'quvchilar topilmadi",
                    subtitle = "Avval guruhga o'quvchi qo'shing yoki qidiruv filtrini tozalang."
                )
            }
        } else {
            item {
                CleanCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                                shape = RoundedCornerShape(14.dp)
                            )
                    ) {
                        // Header Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(PrimaryContainerBlue.copy(alpha = 0.72f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(FROZEN_COL_WIDTH)
                                    .height(48.dp)
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    text = "#  O'quvchi",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = PrimaryBlue,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(48.dp)
                                    .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                            )
                            Row(modifier = Modifier.horizontalScroll(hScroll)) {
                                monthDates.forEach { dateStr ->
                                    val isSelectedDate = dateStr == effectiveActiveDate
                                    Box(
                                        modifier = Modifier
                                            .width(DATE_COL_WIDTH)
                                            .height(48.dp)
                                            .background(
                                                if (isSelectedDate) PrimaryBlue.copy(alpha = 0.16f)
                                                else Color.Transparent
                                            )
                                            .clickable { activeDate = dateStr }
                                            .padding(horizontal = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = dateStr.takeLast(5),
                                                style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle),
                                                color = if (isSelectedDate) PrimaryBlue else MaterialTheme.colorScheme.onSurface,
                                                fontWeight = if (isSelectedDate) FontWeight.Bold else FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                            Text(
                                                text = shortUzWeekday(dateStr),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .width(1.dp)
                                            .height(48.dp)
                                            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                                    )
                                }
                                // Final Sticky-end Summary Header
                                Box(
                                    modifier = Modifier
                                        .width(86.dp)
                                        .height(48.dp)
                                        .padding(horizontal = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "O'rtacha",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = PrimaryBlue,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))

                        // Student Rows
                        filteredStudents.forEachIndexed { idx, stu ->
                            val rowBg = if (idx % 2 == 0) {
                                MaterialTheme.colorScheme.surface
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)
                            }
                            val stuAnalytics = analyticsById[stu.id]
                            val monthScores = monthDates.mapNotNull { d ->
                                hwLookup["${stu.id}|$d"]?.readinessScore
                            }
                            val stuMonthAvg = if (monthScores.isNotEmpty()) {
                                String.format(Locale.US, "%.0f", monthScores.average())
                            } else "—"

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(rowBg),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Frozen Student Cell
                                Column(
                                    modifier = Modifier
                                        .width(FROZEN_COL_WIDTH)
                                        .height(CELL_HEIGHT)
                                        .clickable { onOpenStudentDetail(stu.id) }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = "${idx + 1}. ${stu.fullName}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "O'rt: $stuMonthAvg • Dav: ${String.format(Locale.US, "%.0f%%", stuAnalytics?.attendancePercent ?: 100.0)}",
                                        style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .height(CELL_HEIGHT)
                                        .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                                )

                                // Horizontally Scrolling Date Cells
                                Row(modifier = Modifier.horizontalScroll(hScroll)) {
                                    monthDates.forEach { d ->
                                        val att = attLookup["${stu.id}|$d"]
                                        val hw = hwLookup["${stu.id}|$d"]
                                        val style = resolveJournalCellVisual(att, hw)
                                        Box(
                                            modifier = Modifier
                                                .width(DATE_COL_WIDTH)
                                                .height(CELL_HEIGHT)
                                                .background(style.bgColor)
                                                .clickable { editingCell = stu to d }
                                                .testTag("journal_cell_${stu.id}_$d")
                                                .padding(4.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center
                                            ) {
                                                if (style.attBadge.isNotBlank()) {
                                                    Text(
                                                        text = style.attBadge,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = style.attColor,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                                Text(
                                                    text = style.scoreLabel,
                                                    style = MaterialTheme.typography.labelLarge.merge(TabularNumberStyle),
                                                    color = style.scoreColor,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .width(1.dp)
                                                .height(CELL_HEIGHT)
                                                .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                                        )
                                    }

                                    // Row Average Cell
                                    Box(
                                        modifier = Modifier
                                            .width(86.dp)
                                            .height(CELL_HEIGHT)
                                            .padding(horizontal = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        StatusPill(
                                            text = if (stuMonthAvg == "—") "—" else "$stuMonthAvg b",
                                            containerColor = PrimaryContainerBlue,
                                            contentColor = PrimaryBlue
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
                        }

                        // Footer Column Averages Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(FROZEN_COL_WIDTH)
                                    .height(44.dp)
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    text = "Kun o'rtachasi",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(44.dp)
                                    .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                            )
                            Row(modifier = Modifier.horizontalScroll(hScroll)) {
                                monthDates.forEach { d ->
                                    val dayScores = filteredStudents.mapNotNull { st ->
                                        hwLookup["${st.id}|$d"]?.readinessScore
                                    }
                                    val presentToday = filteredStudents.count { st ->
                                        val s = attLookup["${st.id}|$d"]?.statusEnum()
                                        s == AttendanceStatus.KELDI || s == AttendanceStatus.KECHIKDI
                                    }
                                    val avgTxt = if (dayScores.isNotEmpty()) "${dayScores.average().toInt()}b" else "—"
                                    Box(
                                        modifier = Modifier
                                            .width(DATE_COL_WIDTH)
                                            .height(44.dp)
                                            .padding(2.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = avgTxt,
                                                style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "${presentToday}K",
                                                style = MaterialTheme.typography.labelSmall.merge(TabularNumberStyle),
                                                color = adaptiveSuccessColor()
                                            )
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .width(1.dp)
                                            .height(44.dp)
                                            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .width(86.dp)
                                        .height(44.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${filteredStudents.size} nafar",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Cell Editor Dialog
    editingCell?.let { (student, dateStr) ->
        val exAtt = attLookup["${student.id}|$dateStr"]
        val exHw = hwLookup["${student.id}|$dateStr"]
        JournalCellEditorDialog(
            student = student,
            date = dateStr,
            existingAttendance = exAtt,
            existingHomework = exHw,
            onDismiss = { editingCell = null },
            onSave = { status, note, score, title, comment ->
                onSaveJournalCell(
                    student,
                    dateStr,
                    status,
                    note,
                    exAtt,
                    score,
                    title,
                    comment,
                    exHw
                )
                editingCell = null
            }
        )
    }

    // Add / Pick Day of Month Dialog
    if (showDatePickerDialog) {
        JournalDayPickerDialog(
            monthKey = selectedMonth,
            existingDates = monthDates.toSet(),
            onDismiss = { showDatePickerDialog = false },
            onSelectDate = { picked ->
                customAddedDates = customAddedDates + picked
                activeDate = picked
                showDatePickerDialog = false
            }
        )
    }

    // Batch Grade / Homework Dialog
    if (showBatchGradeDialog) {
        JournalBatchGradeDialog(
            groupName = selectedGroupName,
            date = effectiveActiveDate,
            studentCount = filteredStudents.size,
            onDismiss = { showBatchGradeDialog = false },
            onConfirm = { title, score, comment ->
                onBatchGradeGroup(filteredStudents, effectiveActiveDate, title, score, comment)
                showBatchGradeDialog = false
            }
        )
    }
}

private data class JournalCellVisual(
    val attBadge: String,
    val attColor: Color,
    val scoreLabel: String,
    val scoreColor: Color,
    val bgColor: Color
)

@Composable
private fun resolveJournalCellVisual(
    att: AttendanceRecord?,
    hw: HomeworkRecord?
): JournalCellVisual {
    val attEnum = att?.statusEnum()
    val attBadge = when (attEnum) {
        AttendanceStatus.KELDI -> "K"
        AttendanceStatus.KECHIKDI -> "Kch"
        AttendanceStatus.KELMADI -> "Y"
        AttendanceStatus.SABABLI -> "S"
        null -> if (hw == null) "·" else ""
    }
    val attColor = when (attEnum) {
        AttendanceStatus.KELDI -> SuccessGreen
        AttendanceStatus.KECHIKDI -> WarningAmber
        AttendanceStatus.KELMADI -> ErrorRed
        AttendanceStatus.SABABLI -> PrimaryBlue
        null -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val score = hw?.readinessScore?.toInt()
    val scoreLabel = score?.toString() ?: "—"
    val scoreColor = when {
        score == null -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
        score >= 85 -> SuccessGreen
        score >= 70 -> PrimaryBlue
        score >= 50 -> WarningAmber
        else -> ErrorRed
    }

    val bgColor = when {
        score != null && score >= 85 -> SuccessContainer.copy(alpha = 0.55f)
        score != null && score >= 70 -> PrimaryContainerBlue.copy(alpha = 0.55f)
        score != null && score >= 50 -> WarningContainer.copy(alpha = 0.55f)
        score != null -> ErrorContainer.copy(alpha = 0.55f)
        attEnum == AttendanceStatus.KELDI -> SuccessContainer.copy(alpha = 0.30f)
        attEnum == AttendanceStatus.KECHIKDI -> WarningContainer.copy(alpha = 0.30f)
        attEnum == AttendanceStatus.KELMADI -> ErrorContainer.copy(alpha = 0.32f)
        attEnum == AttendanceStatus.SABABLI -> PrimaryContainerBlue.copy(alpha = 0.30f)
        else -> Color.Transparent
    }
    return JournalCellVisual(attBadge, attColor, scoreLabel, scoreColor, bgColor)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun JournalCellEditorDialog(
    student: StudentRecord,
    date: String,
    existingAttendance: AttendanceRecord?,
    existingHomework: HomeworkRecord?,
    onDismiss: () -> Unit,
    onSave: (AttendanceStatus, String, Int?, String, String) -> Unit
) {
    var status by remember { mutableStateOf(existingAttendance?.statusEnum() ?: AttendanceStatus.KELDI) }
    var attNote by remember { mutableStateOf(existingAttendance?.note.orEmpty()) }
    var includeGrade by remember { mutableStateOf(existingHomework != null) }
    var scoreFloat by remember { mutableFloatStateOf((existingHomework?.readinessScore ?: 90L).toFloat()) }
    var hwTitle by remember { mutableStateOf(existingHomework?.title ?: "Dars faoliyati") }
    var hwComment by remember { mutableStateOf(existingHomework?.teacherComment.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(student.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Jurnal sanasi: $date", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("1. Davomat holati:", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AttendanceStatus.entries.forEach { st ->
                        FilterChip(
                            selected = status == st,
                            onClick = { status = st },
                            label = { Text(st.shortUz) }
                        )
                    }
                }
                OutlinedTextField(
                    value = attNote,
                    onValueChange = { attNote = it },
                    label = { Text("Davomat izohi (ixtiyoriy)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("2. Tezkor baho (0–100 ball):", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = !includeGrade,
                        onClick = { includeGrade = false },
                        label = { Text("Bahosiz") }
                    )
                    listOf(100, 90, 85, 80, 70, 60, 40, 0).forEach { preset ->
                        FilterChip(
                            selected = includeGrade && scoreFloat.toInt() == preset,
                            onClick = {
                                includeGrade = true
                                scoreFloat = preset.toFloat()
                            },
                            label = { Text("$preset") }
                        )
                    }
                }

                if (includeGrade) {
                    Text(
                        text = "Tanlangan ball: ${scoreFloat.toInt()} / 100",
                        style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle),
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Slider(
                        value = scoreFloat,
                        onValueChange = { scoreFloat = it },
                        valueRange = 0f..100f
                    )
                    OutlinedTextField(
                        value = hwTitle,
                        onValueChange = { hwTitle = it },
                        label = { Text("Mavzu / Vazifa nomi") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = hwComment,
                        onValueChange = { hwComment = it },
                        label = { Text("Ustoz izohi") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        status,
                        attNote,
                        if (includeGrade) scoreFloat.toInt() else null,
                        if (includeGrade) hwTitle else "",
                        if (includeGrade) hwComment else ""
                    )
                },
                modifier = Modifier.testTag("journal_cell_save_button")
            ) {
                Text("Saqlash")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Bekor qilish") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun JournalDayPickerDialog(
    monthKey: String,
    existingDates: Set<String>,
    onDismiss: () -> Unit,
    onSelectDate: (String) -> Unit
) {
    val maxDay = remember(monthKey) {
        val parts = monthKey.split("-")
        val y = parts.getOrNull(0)?.toIntOrNull() ?: 2026
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 1
        Calendar.getInstance().apply { set(y, (m - 1).coerceIn(0, 11), 1) }
            .getActualMaximum(Calendar.DAY_OF_MONTH)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sana tanlash ($monthKey)") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = "Jurnalga qo'shish yoki faollashtirish uchun kunni tanlang:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (day in 1..maxDay) {
                        val fullDate = "$monthKey-${String.format(Locale.US, "%02d", day)}"
                        val alreadyInSheet = fullDate in existingDates
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (alreadyInSheet) PrimaryContainerBlue else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                1.dp,
                                if (alreadyInSheet) PrimaryBlue else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                            ),
                            modifier = Modifier
                                .size(width = 44.dp, height = 40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectDate(fullDate) }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = day.toString(),
                                    style = MaterialTheme.typography.labelLarge.merge(TabularNumberStyle),
                                    color = if (alreadyInSheet) PrimaryBlue else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = if (alreadyInSheet) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Yopish") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun JournalBatchGradeDialog(
    groupName: String,
    date: String,
    studentCount: Int,
    onDismiss: () -> Unit,
    onConfirm: (title: String, score: Int, comment: String) -> Unit
) {
    var title by remember { mutableStateOf("Dars faoliyati ($date)") }
    var scoreFloat by remember { mutableFloatStateOf(85f) }
    var comment by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Guruhga ommaviy baho qo'yish") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "$groupName ($studentCount nafar o'quvchi) • Sana: $date",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Dars / Vazifa mavzusi") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(100, 90, 85, 80, 70, 60).forEach { preset ->
                        FilterChip(
                            selected = scoreFloat.toInt() == preset,
                            onClick = { scoreFloat = preset.toFloat() },
                            label = { Text("$preset") }
                        )
                    }
                }
                Text("Baho: ${scoreFloat.toInt()} / 100", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = scoreFloat,
                    onValueChange = { scoreFloat = it },
                    valueRange = 0f..100f
                )
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    label = { Text("Umumiy izoh (ixtiyoriy)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(title, scoreFloat.toInt(), comment) }) {
                Text("Barchaga qo'yish")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Bekor qilish") }
        }
    )
}

private fun shortUzWeekday(yyyyMmDd: String): String {
    return try {
        val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(yyyyMmDd) ?: return ""
        val cal = Calendar.getInstance().apply { time = parsed }
        when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> "Du"
            Calendar.TUESDAY -> "Se"
            Calendar.WEDNESDAY -> "Ch"
            Calendar.THURSDAY -> "Pa"
            Calendar.FRIDAY -> "Ju"
            Calendar.SATURDAY -> "Sh"
            Calendar.SUNDAY -> "Ya"
            else -> ""
        }
    } catch (_: Exception) {
        ""
    }
}
