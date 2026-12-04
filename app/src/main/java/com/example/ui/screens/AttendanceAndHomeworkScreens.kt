package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.AttendanceRecord
import com.example.domain.model.AttendanceStatus
import com.example.domain.model.HomeworkRecord
import com.example.domain.model.HomeworkStatus
import com.example.domain.model.StudentRecord
import com.example.ui.components.CleanCard
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.components.sharePlainTextSafely
import com.example.ui.theme.ErrorContainer
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryContainerBlue
import com.example.ui.theme.SuccessContainer
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningContainer
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.SessionData
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AttendanceScreen(
    data: SessionData,
    onMarkAttendance: (StudentRecord, String, AttendanceStatus, String, AttendanceRecord?) -> Unit,
    onMarkAllPresent: (List<StudentRecord>, String) -> Unit = { _, _ -> },
    onOpenJournal: () -> Unit = {},
    onShowMessage: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    var selectedDate by remember { mutableStateOf(MainViewModel.todayDate()) }
    var selectedGroupFilter by remember { mutableStateOf<String?>(null) }
    var onlyAbsentFilter by remember { mutableStateOf(false) }

    val baseStudents = remember(data.students, selectedGroupFilter) {
        if (selectedGroupFilter == null) data.students
        else data.students.filter { it.groupId == selectedGroupFilter }
    }
    val dateAttendanceByStudent = remember(data.attendance, selectedDate) {
        data.attendance.filter { it.date == selectedDate }.associateBy { it.studentId }
    }
    val students = remember(baseStudents, dateAttendanceByStudent, onlyAbsentFilter) {
        if (!onlyAbsentFilter) baseStudents
        else baseStudents.filter { dateAttendanceByStudent[it.id]?.statusEnum() == AttendanceStatus.KELMADI }
    }
    val monthKey = selectedDate.take(7)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            CleanCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Kunlik davomat nazorati", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedButton(
                        onClick = onOpenJournal,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("att_open_journal_button")
                    ) {
                        Icon(Icons.Default.TableView, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Jurnal", maxLines = 1)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(onClick = { selectedDate = MainViewModel.shiftDateString(selectedDate, -1) }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Oldingi kun")
                    }
                    OutlinedTextField(
                        value = selectedDate,
                        onValueChange = { selectedDate = it },
                        label = { Text("Sana (YYYY-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { selectedDate = MainViewModel.shiftDateString(selectedDate, 1) }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Keyingi kun")
                    }
                }
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = selectedDate == MainViewModel.shiftDateString(MainViewModel.todayDate(), -1),
                        onClick = { selectedDate = MainViewModel.shiftDateString(MainViewModel.todayDate(), -1) },
                        label = { Text("Kecha") }
                    )
                    FilterChip(
                        selected = selectedDate == MainViewModel.todayDate(),
                        onClick = { selectedDate = MainViewModel.todayDate() },
                        label = { Text("Bugun") }
                    )
                    FilterChip(
                        selected = selectedDate == MainViewModel.shiftDateString(MainViewModel.todayDate(), 1),
                        onClick = { selectedDate = MainViewModel.shiftDateString(MainViewModel.todayDate(), 1) },
                        label = { Text("Ertaga") }
                    )
                }
                if (data.groups.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = selectedGroupFilter == null,
                            onClick = { selectedGroupFilter = null },
                            label = { Text("Barcha guruhlar") }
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
                if (students.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { onMarkAllPresent(students, selectedDate) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SuccessGreen,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("att_mark_all_present_button")
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Barchasini 'Keldi' deb belgilash (${students.size} nafar)")
                    }
                }
            }
        }

        // Live Today Counters + Monthly Summary
        item {
            val todayKeldi = baseStudents.count { dateAttendanceByStudent[it.id]?.statusEnum() == AttendanceStatus.KELDI }
            val todayKech = baseStudents.count { dateAttendanceByStudent[it.id]?.statusEnum() == AttendanceStatus.KECHIKDI }
            val todayKelmadi = baseStudents.count { dateAttendanceByStudent[it.id]?.statusEnum() == AttendanceStatus.KELMADI }
            val todaySababli = baseStudents.count { dateAttendanceByStudent[it.id]?.statusEnum() == AttendanceStatus.SABABLI }
            val todayUnmarked = baseStudents.count { dateAttendanceByStudent[it.id] == null }

            val monthAtt = data.attendance.filter { it.monthKey == monthKey }
            val keldi = monthAtt.count { it.statusEnum() == AttendanceStatus.KELDI }
            val kechikdi = monthAtt.count { it.statusEnum() == AttendanceStatus.KECHIKDI }
            val kelmadi = monthAtt.count { it.statusEnum() == AttendanceStatus.KELMADI }
            val sababli = monthAtt.count { it.statusEnum() == AttendanceStatus.SABABLI }
            CleanCard(modifier = Modifier.fillMaxWidth()) {
                Text("Tanlangan kun ($selectedDate) jonli hisoblagichi", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StatusPill("Keldi: $todayKeldi", SuccessContainer, SuccessGreen)
                    StatusPill("Kechikdi: $todayKech", WarningContainer, WarningAmber)
                    StatusPill("Kelmadi: $todayKelmadi", ErrorContainer, ErrorRed)
                    StatusPill("Sababli: $todaySababli", PrimaryContainerBlue, PrimaryBlue)
                    if (todayUnmarked > 0) {
                        StatusPill("Belgilanmagan: $todayUnmarked", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(8.dp))
                FilterChip(
                    selected = onlyAbsentFilter,
                    onClick = { onlyAbsentFilter = !onlyAbsentFilter },
                    label = { Text("Faqat kelmaganlar ($todayKelmadi)") },
                    modifier = Modifier.testTag("att_only_absent_filter")
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Oylik ($monthKey): Keldi $keldi • Kechikdi $kechikdi • Kelmadi $kelmadi • Sababli $sababli",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (students.isEmpty()) {
            item {
                EmptyStateCard(
                    title = if (onlyAbsentFilter) "Kelmagan o'quvchilar yo'q" else "O'quvchilar mavjud emas",
                    subtitle = if (onlyAbsentFilter) "$selectedDate sanasida kelmaganlar aniqlanmadi." else "Avval O'quvchilar bo'limidan o'quvchi qo'shing."
                )
            }
        } else {
            items(students, key = { it.id }) { stu ->
                val existingToday = dateAttendanceByStudent[stu.id]
                val analytics = data.studentAnalytics.firstOrNull { it.student.id == stu.id }

                val statusAccent by animateColorAsState(
                    targetValue = when (existingToday?.statusEnum()) {
                        AttendanceStatus.KELDI -> SuccessGreen
                        AttendanceStatus.KECHIKDI -> WarningAmber
                        AttendanceStatus.KELMADI -> ErrorRed
                        AttendanceStatus.SABABLI -> PrimaryBlue
                        null -> MaterialTheme.colorScheme.primary
                    },
                    animationSpec = tween(220),
                    label = "att_accent"
                )

                CleanCard(modifier = Modifier.fillMaxWidth(), accentGlow = statusAccent) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stu.fullName, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${stu.groupName} • Oylik: ${String.format(Locale.US, "%.0f%%", analytics?.attendancePercent ?: 100.0)} (Qoldirdi: ${analytics?.absentCount ?: 0}, Kech: ${analytics?.lateCount ?: 0})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (existingToday != null) {
                            val (bg, fg) = when (existingToday.statusEnum()) {
                                AttendanceStatus.KELDI -> SuccessContainer to SuccessGreen
                                AttendanceStatus.KECHIKDI -> WarningContainer to WarningAmber
                                AttendanceStatus.KELMADI -> ErrorContainer to ErrorRed
                                AttendanceStatus.SABABLI -> PrimaryContainerBlue to PrimaryBlue
                            }
                            StatusPill(existingToday.statusEnum().shortUz, bg, fg)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AttendanceStatus.entries.forEach { status ->
                            FilterChip(
                                selected = existingToday?.statusEnum() == status,
                                onClick = {
                                    onMarkAttendance(stu, selectedDate, status, "", existingToday)
                                },
                                label = { Text(status.labelUz) },
                                modifier = Modifier.testTag("att_${stu.id}_${status.name}")
                            )
                        }
                    }
                    if (existingToday?.statusEnum() == AttendanceStatus.KELMADI) {
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = {
                                val smsText = MainViewModel.buildAbsentSmsText(data.center.name, stu.fullName, selectedDate)
                                val ok = sharePlainTextSafely(
                                    context = context,
                                    subject = "Davomat xabari — ${stu.fullName}",
                                    chooserTitle = "Ota-onaga yuborish",
                                    text = smsText
                                )
                                if (!ok) {
                                    clipboardManager.setText(AnnotatedString(smsText))
                                    onShowMessage("SMS matni nusxalandi.")
                                }
                            },
                            modifier = Modifier.testTag("att_absent_sms_${stu.id}")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Ota-onaga SMS/Xabar")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeworkScreen(
    data: SessionData,
    onSaveHomework: (StudentRecord, String, String, String, HomeworkStatus, Int, String, String?) -> Unit,
    onOpenJournal: () -> Unit = {}
) {
    var showDialog by remember { mutableStateOf(false) }
    var editingHomework by remember { mutableStateOf<HomeworkRecord?>(null) }
    var selectedGroupFilter by remember { mutableStateOf<String?>(null) }

    val displayedHomework = remember(data.homework, selectedGroupFilter) {
        if (selectedGroupFilter == null) data.homework
        else data.homework.filter { it.groupId == selectedGroupFilter }
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingHomework = null
                    showDialog = true
                },
                containerColor = PrimaryBlue,
                contentColor = Color.White,
                modifier = Modifier.testTag("add_homework_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Vazifa berish/baholash")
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
            item {
                CleanCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Uy vazifalari va tayyorgarlik", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        OutlinedButton(
                            onClick = onOpenJournal,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("hw_open_journal_button")
                        ) {
                            Icon(Icons.Default.TableView, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Jurnal", maxLines = 1)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Tayyorgarlik 0–100 ball oralig'ida baholanadi. Mavjud yozuvni tahrirlash uchun kartochka ustiga bosing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (data.groups.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = selectedGroupFilter == null,
                                onClick = { selectedGroupFilter = null },
                                label = { Text("Barchasi") }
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
            }

            if (displayedHomework.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "Vazifalar hali biriktirilmagan",
                        subtitle = "O'quvchiga vazifa biriktirish va baholash uchun + tugmasini bosing."
                    )
                }
            } else {
                items(displayedHomework, key = { it.id }) { hw ->
                    val studentName = data.students.firstOrNull { it.id == hw.studentId }?.fullName ?: "O'quvchi"
                    val (bg, fg) = when (hw.statusEnum()) {
                        HomeworkStatus.BAJARILDI -> SuccessContainer to SuccessGreen
                        HomeworkStatus.QISMAN -> WarningContainer to WarningAmber
                        HomeworkStatus.BAJARILMADI -> ErrorContainer to ErrorRed
                    }
                    CleanCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            editingHomework = hw
                            showDialog = true
                        }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(hw.title, style = MaterialTheme.typography.titleMedium)
                                Text("$studentName • ${hw.assignedDate}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                StatusPill(hw.statusEnum().labelUz, bg, fg)
                                Icon(Icons.Default.Edit, contentDescription = "Tahrirlash", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (hw.content.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(hw.content, style = MaterialTheme.typography.bodySmall)
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Tayyorgarlik: ${hw.readinessScore}/100 ball", style = MaterialTheme.typography.labelMedium)
                            if (hw.teacherComment.isNotBlank()) {
                                Text("Izoh: ${hw.teacherComment}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDialog && data.students.isNotEmpty()) {
        HomeworkAssignDialog(
            students = data.students,
            existing = editingHomework,
            onDismiss = {
                showDialog = false
                editingHomework = null
            },
            onSave = { stu, date, title, content, status, score, comment, existingId ->
                onSaveHomework(stu, date, title, content, status, score, comment, existingId)
                showDialog = false
                editingHomework = null
            }
        )
    } else if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text("O'quvchi yo'q") },
            text = { Text("Avval kamida bitta o'quvchi qo'shing.") },
            confirmButton = { TextButton(onClick = { showDialog = false }) { Text("Yopish") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun HomeworkAssignDialog(
    students: List<StudentRecord>,
    existing: HomeworkRecord?,
    onDismiss: () -> Unit,
    onSave: (StudentRecord, String, String, String, HomeworkStatus, Int, String, String?) -> Unit
) {
    var selectedStudent by remember(existing?.id) {
        mutableStateOf(
            students.firstOrNull { it.id == existing?.studentId } ?: students.first()
        )
    }
    var studentMenuOpen by remember { mutableStateOf(false) }
    var assignedDate by remember(existing?.id) { mutableStateOf(existing?.assignedDate ?: MainViewModel.todayDate()) }
    var title by remember(existing?.id) { mutableStateOf(existing?.title.orEmpty()) }
    var content by remember(existing?.id) { mutableStateOf(existing?.content.orEmpty()) }
    var status by remember(existing?.id) { mutableStateOf(existing?.statusEnum() ?: HomeworkStatus.BAJARILDI) }
    var scoreFloat by remember(existing?.id) { mutableFloatStateOf((existing?.readinessScore ?: 90L).toFloat()) }
    var comment by remember(existing?.id) { mutableStateOf(existing?.teacherComment.orEmpty()) }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Vazifa biriktirish va baholash" else "Vazifani tahrirlash") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ExposedDropdownMenuBox(
                    expanded = studentMenuOpen,
                    onExpandedChange = { if (existing == null) studentMenuOpen = !studentMenuOpen }
                ) {
                    OutlinedTextField(
                        value = selectedStudent.fullName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("O'quvchi") },
                        trailingIcon = {
                            if (existing == null) {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = studentMenuOpen)
                            }
                        },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = existing == null).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = studentMenuOpen, onDismissRequest = { studentMenuOpen = false }) {
                        students.forEach { st ->
                            DropdownMenuItem(
                                text = { Text("${st.fullName} (${st.groupName})") },
                                onClick = { selectedStudent = st; studentMenuOpen = false }
                            )
                        }
                    }
                }
                OutlinedTextField(value = assignedDate, onValueChange = { assignedDate = it }, label = { Text("Berilgan sana") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = title, onValueChange = { title = it; validationError = null }, label = { Text("Vazifa mavzusi *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("Vazifa mazmuni") }, modifier = Modifier.fillMaxWidth())

                Text("Holati:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HomeworkStatus.entries.forEach { st ->
                        FilterChip(
                            selected = status == st,
                            onClick = {
                                status = st
                                scoreFloat = when (st) {
                                    HomeworkStatus.BAJARILDI -> 90f
                                    HomeworkStatus.QISMAN -> 55f
                                    HomeworkStatus.BAJARILMADI -> 10f
                                }
                            },
                            label = { Text(st.labelUz) }
                        )
                    }
                }
                Text("Tayyorgarlik bahosi: ${scoreFloat.toInt()} / 100 ball", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = scoreFloat,
                    onValueChange = { scoreFloat = it },
                    valueRange = 0f..100f
                )
                OutlinedTextField(value = comment, onValueChange = { comment = it }, label = { Text("O'qituvchi izohi") }, modifier = Modifier.fillMaxWidth())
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
                if (title.isBlank()) {
                    validationError = "Iltimos, vazifa mavzusini kiriting."
                } else {
                    onSave(selectedStudent, assignedDate, title, content, status, scoreFloat.toInt(), comment, existing?.id)
                }
            }) { Text("Saqlash") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Bekor qilish") } }
    )
}
