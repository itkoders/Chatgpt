package com.example.ui.screens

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material3.IconButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.model.PaymentType
import com.example.domain.model.ReportKind
import com.example.domain.model.StudentAnalytics
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import com.example.ui.components.CleanCard
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.components.formatSoum
import com.example.ui.components.shareFileWithProvider
import com.example.ui.components.sharePlainTextSafely
import com.example.ui.theme.ErrorContainer
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.PrimaryBlue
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PaymentsScreen(
    data: SessionData,
    onRecordPayment: (StudentAnalytics, String, Double, PaymentType, String) -> Unit,
    onTriggerDebtReminders: () -> Unit,
    onShowMessage: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    var selectedMonth by remember { mutableStateOf(MainViewModel.currentMonthKey()) }
    var showOnlyDebtors by remember { mutableStateOf(false) }
    var paymentTarget by remember { mutableStateOf<StudentAnalytics?>(null) }
    var showPayDialog by remember { mutableStateOf(false) }

    val totalDue = data.studentAnalytics.sumOf { it.currentMonthDue }
    val totalPaid = data.studentAnalytics.sumOf { it.currentMonthPaid }
    val totalDebt = data.studentAnalytics.sumOf { it.currentMonthDebt }

    val displayed = remember(data.studentAnalytics, showOnlyDebtors) {
        if (showOnlyDebtors) data.studentAnalytics.filter { it.currentMonthDebt > 0.0 }
        else data.studentAnalytics
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            if (data.studentAnalytics.isNotEmpty()) {
                FloatingActionButton(
                    onClick = {
                        paymentTarget = data.studentAnalytics.first()
                        showPayDialog = true
                    },
                    containerColor = PrimaryBlue,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("add_payment_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "To'lov qo'shish")
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 88.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                CleanCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Oylik to'lovlar hisoboti ($selectedMonth)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(onClick = { selectedMonth = MainViewModel.shiftMonthString(selectedMonth, -1) }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Oldingi oy")
                        }
                        OutlinedTextField(
                            value = selectedMonth,
                            onValueChange = { selectedMonth = it },
                            label = { Text("Hisobot oyi (YYYY-MM)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { selectedMonth = MainViewModel.shiftMonthString(selectedMonth, 1) }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Keyingi oy")
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("Reja", style = MaterialTheme.typography.labelSmall)
                            Text(formatSoum(totalDue), style = MaterialTheme.typography.labelLarge.merge(TabularNumberStyle))
                        }
                        Column {
                            Text("To'landi", style = MaterialTheme.typography.labelSmall)
                            Text(formatSoum(totalPaid), style = MaterialTheme.typography.labelLarge.merge(TabularNumberStyle), color = adaptiveSuccessColor())
                        }
                        Column {
                            Text("Qarzdorlik", style = MaterialTheme.typography.labelSmall)
                            Text(formatSoum(totalDebt), style = MaterialTheme.typography.labelLarge.merge(TabularNumberStyle), color = MaterialTheme.colorScheme.error)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = !showOnlyDebtors,
                            onClick = { showOnlyDebtors = false },
                            label = { Text("Barchasi (${data.studentAnalytics.size})") }
                        )
                        FilterChip(
                            selected = showOnlyDebtors,
                            onClick = { showOnlyDebtors = true },
                            label = { Text("Qarzdorlar (${data.studentAnalytics.count { it.currentMonthDebt > 0 }})") }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onTriggerDebtReminders,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.NotificationsActive, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Qarzdorlarga eslatma yuborish")
                    }
                }
            }

            if (displayed.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "To'lov yozuvlari topilmadi",
                        subtitle = "O'quvchilar qo'shilganda oylik hisob-kitob avtomatik ko'rsatiladi."
                    )
                }
            } else {
                items(displayed, key = { it.student.id }) { item ->
                    val hasDebt = item.currentMonthDebt > 0.0
                    CleanCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            paymentTarget = item
                            showPayDialog = true
                        }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.student.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "Belgilangan: ${formatSoum(item.currentMonthDue)} (Chegirma: ${item.student.discountPercent.toInt()}%)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusPill(
                                text = if (hasDebt) "Qarz: ${formatSoum(item.currentMonthDebt)}" else "To'langan",
                                containerColor = if (hasDebt) ErrorContainer else SuccessContainer,
                                contentColor = if (hasDebt) ErrorRed else SuccessGreen
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "To'langan: ${formatSoum(item.currentMonthPaid)} • Qolgan qarzdorlik = Belgilangan − To'langan",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (hasDebt) {
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = {
                                    onRecordPayment(
                                        item,
                                        selectedMonth,
                                        item.currentMonthDebt,
                                        PaymentType.TOLIQ,
                                        "Tezkor to'liq to'lov"
                                    )
                                },
                                modifier = Modifier.fillMaxWidth().testTag("quick_settle_debt_${item.student.id}")
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("1 bosishda to'liq to'lash (${formatSoum(item.currentMonthDebt)})")
                            }
                        }
                    }
                }
            }

            if (data.payments.isNotEmpty()) {
                item {
                    Text("Oxirgi to'lovlar tarixi", style = MaterialTheme.typography.titleMedium)
                }
                items(data.payments.take(15), key = { it.id }) { p ->
                    CleanCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(p.studentName, style = MaterialTheme.typography.titleSmall)
                                Text("${p.paymentDate} (${p.monthKey}) • ${p.typeEnum().labelUz}", style = MaterialTheme.typography.bodySmall)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(formatSoum(p.paidAmount), style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle), color = adaptiveSuccessColor(), fontWeight = FontWeight.Bold)
                                IconButton(
                                    onClick = {
                                        val receipt = MainViewModel.buildPaymentReceiptText(data.center.name, p)
                                        val ok = sharePlainTextSafely(
                                            context = context,
                                            subject = "To'lov kvitansiyasi — ${p.studentName}",
                                            chooserTitle = "Kvitansiyani ulashish",
                                            text = receipt
                                        )
                                        if (!ok) {
                                            clipboardManager.setText(AnnotatedString(receipt))
                                            onShowMessage("Kvitansiya matni buferga nusxalandi.")
                                        }
                                    }
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = "Kvitansiyani ulashish", tint = PrimaryBlue, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPayDialog && paymentTarget != null) {
        RecordPaymentDialog(
            allStudents = data.studentAnalytics,
            initialTarget = paymentTarget!!,
            monthKey = selectedMonth,
            onDismiss = { showPayDialog = false },
            onConfirm = { target, amount, type, note ->
                onRecordPayment(target, selectedMonth, amount, type, note)
                showPayDialog = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun RecordPaymentDialog(
    allStudents: List<StudentAnalytics>,
    initialTarget: StudentAnalytics,
    monthKey: String,
    onDismiss: () -> Unit,
    onConfirm: (StudentAnalytics, Double, PaymentType, String) -> Unit
) {
    var selected by remember { mutableStateOf(initialTarget) }
    var menuOpen by remember { mutableStateOf(false) }
    var amountStr by remember {
        mutableStateOf(
            initialTarget.currentMonthDebt.takeIf { it > 0 }?.toLong()?.toString()
                ?: initialTarget.currentMonthDue.toLong().toString()
        )
    }
    var payType by remember { mutableStateOf(PaymentType.TOLIQ) }
    var note by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("To'lov kiritish ($monthKey)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ExposedDropdownMenuBox(expanded = menuOpen, onExpandedChange = { menuOpen = !menuOpen }) {
                    OutlinedTextField(
                        value = selected.student.fullName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("O'quvchi") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = menuOpen) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        allStudents.forEach { st ->
                            DropdownMenuItem(
                                text = { Text("${st.student.fullName} (Qarz: ${formatSoum(st.currentMonthDebt)})") },
                                onClick = {
                                    selected = st
                                    amountStr = st.currentMonthDebt.takeIf { it > 0 }?.toLong()?.toString() ?: st.currentMonthDue.toLong().toString()
                                    menuOpen = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = amountStr,
                    onValueChange = {
                        amountStr = it.filter { ch -> ch.isDigit() }
                        validationError = null
                    },
                    label = { Text("To'langan summa (so'm)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PaymentType.entries.forEach { t ->
                        FilterChip(
                            selected = payType == t,
                            onClick = { payType = t },
                            label = { Text(t.labelUz) }
                        )
                    }
                }
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Izoh") }, singleLine = true, modifier = Modifier.fillMaxWidth())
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
                val parsed = amountStr.toDoubleOrNull() ?: 0.0
                if (parsed <= 0.0) {
                    validationError = "To'lov summasi 0 dan katta bo'lishi kerak."
                } else {
                    onConfirm(selected, parsed, payType, note)
                }
            }) { Text("Saqlash") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Bekor qilish") } }
    )
}

@Composable
fun ReportsScreen(
    data: SessionData,
    onExportFile: suspend (ReportKind, Boolean) -> Result<File>,
    onShowMessage: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var exportingTag by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            CleanCard(modifier = Modifier.fillMaxWidth()) {
                Text("Hisobotlar va Eksport Markazi", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Har bir hisobotni haqiqiy Excel (.xlsx) yoki PDF formatida yaratib, ulashishingiz mumkin.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        items(ReportKind.entries, key = { it.name }) { kind ->
            val pdfKey = "pdf_${kind.name}"
            val xlsxKey = "xlsx_${kind.name}"
            val busy = exportingTag != null

            CleanCard(modifier = Modifier.fillMaxWidth()) {
                Text(kind.titleUz, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(2.dp))
                Text(kind.subtitleUz, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            exportingTag = pdfKey
                            scope.launch {
                                val res = onExportFile(kind, false)
                                exportingTag = null
                                res.onSuccess { file ->
                                    val shared = shareFileWithProvider(context, file, "application/pdf")
                                    if (!shared) {
                                        onShowMessage("PDF fayl yaratildi (${file.name}), ulashish ilovasi topilmadi.")
                                    }
                                }.onFailure { err ->
                                    onShowMessage(err.localizedMessage ?: "PDF yaratishda xatolik.")
                                }
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.weight(1f).testTag("export_pdf_${kind.name}")
                    ) {
                        if (exportingTag == pdfKey) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                            Spacer(Modifier.width(6.dp))
                            Text("Yuklanmoqda")
                        } else {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("PDF eksport", maxLines = 1)
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            exportingTag = xlsxKey
                            scope.launch {
                                val res = onExportFile(kind, true)
                                exportingTag = null
                                res.onSuccess { file ->
                                    val shared = shareFileWithProvider(
                                        context,
                                        file,
                                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                                    )
                                    if (!shared) {
                                        onShowMessage("Excel fayl yaratildi (${file.name}), ulashish ilovasi topilmadi.")
                                    }
                                }.onFailure { err ->
                                    onShowMessage(err.localizedMessage ?: "Excel yaratishda xatolik.")
                                }
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.weight(1f).testTag("export_xlsx_${kind.name}")
                    ) {
                        if (exportingTag == xlsxKey) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(6.dp))
                            Text("Yuklanmoqda")
                        } else {
                            Icon(Icons.Default.TableView, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Excel (.xlsx)", maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
