package com.example.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.CleanCard
import com.example.ui.components.KpiTile
import com.example.ui.components.SoftQuickActionTile
import com.example.ui.components.StatusPill
import com.example.ui.components.formatSoum
import com.example.ui.components.sharePlainTextSafely
import com.example.ui.components.softNeumorphic
import com.example.ui.theme.ErrorContainer
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.FrostCyanGlow
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueDark
import com.example.ui.theme.PrimaryContainerBlue
import com.example.ui.theme.SecondarySky
import com.example.ui.theme.SuccessContainer
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.TabularNumberStyle
import com.example.ui.theme.TertiaryIndigo
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningContainer
import com.example.ui.theme.adaptiveBlueAccent
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.SessionData
import java.util.Calendar
import java.util.Locale

enum class MenuDestination(
    val route: String,
    val titleUz: String,
    val subtitleUz: String,
    val icon: ImageVector,
    val accent: Color
) {
    ADMIN_PANEL("admin_panel", "Admin paneli", "Ustozlar va kodlar", Icons.Default.AdminPanelSettings, PrimaryBlueDark),
    JOURNAL("journal", "Elektron jurnal", "Excel uslubida baho", Icons.Default.TableView, PrimaryBlue),
    STUDENTS("students", "O'quvchilar", "Ro'yxat va profillar", Icons.Default.People, PrimaryBlue),
    GROUPS("groups", "Guruhlar", "Jadval va fanlar", Icons.Default.Groups, SecondarySky),
    ATTENDANCE("attendance", "Davomat", "Kunlik nazorat", Icons.AutoMirrored.Filled.FactCheck, SuccessGreen),
    HOMEWORK("homework", "Vazifalar", "Tayyorgarlik 0-100", Icons.AutoMirrored.Filled.Assignment, WarningAmber),
    TESTS("tests", "Testlar", "Yaratish va onlayn", Icons.Default.Quiz, TertiaryIndigo),
    OMR("omr", "OMR tekshirish", "Kamera skaneri", Icons.Default.DocumentScanner, PrimaryBlueDark),
    RASCH("rasch", "Rasch tahlili", "1PL IRT statistika", Icons.Default.Analytics, SecondarySky),
    PAYMENTS("payments", "To'lovlar", "Oylik va qarzdorlik", Icons.Default.Payments, SuccessGreen),
    REPORTS("reports", "Hisobotlar", "Excel va PDF eksport", Icons.Default.Assessment, PrimaryBlue),
    SETTINGS("settings", "Sozlamalar", "Foizlar va tizim", Icons.Default.Settings, TertiaryIndigo)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    data: SessionData,
    onNavigateMenu: (MenuDestination) -> Unit,
    onOpenStudent: (String) -> Unit = {},
    onShowMessage: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val dash = data.dashboard
    var quickSearch by remember { mutableStateOf("") }

    val matchingStudents = remember(data.studentAnalytics, quickSearch) {
        if (quickSearch.isBlank()) emptyList()
        else data.studentAnalytics.filter {
            it.student.fullName.contains(quickSearch, ignoreCase = true) ||
                it.student.groupName.contains(quickSearch, ignoreCase = true)
        }.take(5)
    }
    val matchingGroups = remember(data.groups, quickSearch) {
        if (quickSearch.isBlank()) emptyList()
        else data.groups.filter {
            it.name.contains(quickSearch, ignoreCase = true) ||
                it.subject.contains(quickSearch, ignoreCase = true)
        }.take(3)
    }

    val todayCalDay = remember { Calendar.getInstance().get(Calendar.DAY_OF_WEEK) }
    val todaysGroups = remember(data.groups, todayCalDay) {
        data.groups.filter { MainViewModel.isGroupScheduledOnCalendarDay(it.scheduleDays, todayCalDay) }
    }

    val atRiskStudents = remember(data.studentAnalytics) {
        data.studentAnalytics.filter { st ->
            st.attendancePercent < 75.0 ||
                st.currentMonthDebt > 0.0 ||
                (st.averageTestPercent > 0.0 && st.averageTestPercent < 60.0)
        }.take(5)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Winter Icy-Blue Luminous Hero Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .softNeumorphic(cornerRadius = 24.dp, accentGlow = FrostCyanGlow)
                    .clip(RoundedCornerShape(24.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_hero_academy),
                    contentDescription = "Bosh sahifa banneri",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    PrimaryBlueDark.copy(alpha = 0.90f),
                                    PrimaryBlue.copy(alpha = 0.80f),
                                    SecondarySky.copy(alpha = 0.72f)
                                )
                            )
                        )
                        .padding(18.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = data.center.name,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "${data.profile.displayName} • ${data.profile.roleEnum().labelUz}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.9f)
                                )
                            }
                            StatusPill(
                                text = data.profile.roleEnum().labelUz,
                                containerColor = Color.White.copy(alpha = 0.24f),
                                contentColor = Color.White
                            )
                        }

                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val canSeePayments = data.isAdmin || data.myTeacherRecord?.canManagePayments == true
                            Column {
                                Text(
                                    text = if (canSeePayments) "Umumiy qarzdorlik" else "Bugungi darslarim",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.88f)
                                )
                                Text(
                                    text = if (canSeePayments) formatSoum(dash.totalDebtAmount) else "${todaysGroups.size} ta guruh",
                                    style = MaterialTheme.typography.titleMedium.merge(TabularNumberStyle),
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color.White,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onNavigateMenu(MenuDestination.JOURNAL) }
                                    .testTag("hero_journal_quick_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Icon(
                                        Icons.Default.TableView,
                                        contentDescription = "Elektron jurnal",
                                        tint = PrimaryBlue,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Jurnalni ochish",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = PrimaryBlue,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Global Quick Search (O'quvchi va guruh qidirish)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = quickSearch,
                    onValueChange = { quickSearch = it },
                    placeholder = { Text("Tezkor qidiruv: o'quvchi yoki guruh nomi...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (quickSearch.isNotBlank()) {
                            IconButton(onClick = { quickSearch = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Tozalash")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_quick_search")
                )
                if (matchingStudents.isNotEmpty() || matchingGroups.isNotEmpty()) {
                    CleanCard(modifier = Modifier.fillMaxWidth()) {
                        matchingStudents.forEachIndexed { idx, item ->
                            if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        quickSearch = ""
                                        onOpenStudent(item.student.id)
                                    }
                                    .padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.student.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text("${item.student.groupName} • ${item.student.subject}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                StatusPill(
                                    text = String.format(Locale.US, "%.1f ball", item.overallRatingScore),
                                    containerColor = PrimaryContainerBlue,
                                    contentColor = PrimaryBlue
                                )
                            }
                        }
                        matchingGroups.forEach { grp ->
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        quickSearch = ""
                                        onNavigateMenu(MenuDestination.JOURNAL)
                                    }
                                    .padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Guruh: ${grp.name}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text("${grp.subject} • ${grp.scheduleDays} ${grp.lessonTime}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                StatusPill("Jurnal", SuccessContainer, SuccessGreen)
                            }
                        }
                    }
                }
            }
        }

        // 3. Role Banner: Admin Panel Entry or Teacher Scope Banner
        item {
            if (data.isAdmin) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onNavigateMenu(MenuDestination.ADMIN_PANEL) }
                        .testTag("dashboard_admin_panel_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(PrimaryBlue),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = Color.White)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Admin Paneli • O'qituvchilar (${data.teachers.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Login va kod yaratish, huquqlar, KPI va oylik ish haqini boshqaring",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(text = "Ochish", containerColor = PrimaryBlue, contentColor = Color.White)
                    }
                }
            } else {
                val tRec = data.myTeacherRecord
                val monthKey = remember { MainViewModel.currentMonthKey() }
                val collectedByMyStudents = remember(data.payments, monthKey) {
                    data.payments.filter { it.monthKey == monthKey }.sumOf { it.paidAmount }
                }
                val estimatedSalary = remember(collectedByMyStudents, tRec?.salaryPercent) {
                    collectedByMyStudents * ((tRec?.salaryPercent ?: 0.0).coerceIn(0.0, 100.0) / 100.0)
                }
                CleanCard(modifier = Modifier.fillMaxWidth(), accentGlow = SecondarySky) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(SecondarySky),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.School, contentDescription = null, tint = Color.White)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Mening natijalarim va ulushim • ${tRec?.subject ?: data.profile.subject}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Biriktirilgan: ${data.groups.size} ta guruh • ${data.students.size} nafar o'quvchi",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("Test o'rtacha", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(String.format(Locale.US, "%.1f%%", dash.averageTestScore), style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle), fontWeight = FontWeight.Bold)
                        }
                        Column {
                            Text("Bugungi davomat", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(String.format(Locale.US, "%.0f%%", dash.todayAttendancePercent), style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle), fontWeight = FontWeight.Bold)
                        }
                        if (tRec != null && tRec.salaryPercent > 0.0) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Mening ulushim (${tRec.salaryPercent.toInt()}%)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(formatSoum(estimatedSalary), style = MaterialTheme.typography.titleSmall.merge(TabularNumberStyle), fontWeight = FontWeight.Bold, color = SuccessGreen)
                            }
                        }
                    }
                }
            }
        }

        // 4. Bugungi darslar jadvali
        if (todaysGroups.isNotEmpty()) {
            item {
                CleanCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Schedule, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Bugungi darslar (${todaysGroups.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        StatusPill("Jurnal", PrimaryContainerBlue, PrimaryBlue)
                    }
                    Spacer(Modifier.height(8.dp))
                    todaysGroups.take(4).forEachIndexed { idx, grp ->
                        if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))
                        val groupStudentCount = data.students.count { it.groupId == grp.id }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onNavigateMenu(MenuDestination.JOURNAL) }
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(grp.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "${grp.subject} • ${grp.scheduleDays} • ${grp.lessonTime}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusPill("$groupStudentCount nafar", SuccessContainer, SuccessGreen)
                        }
                    }
                }
            }
        }

        // 5. Tezkor amallar (2x2 Grid with Elektron Jurnal!)
        item {
            Text(
                text = "Tezkor amallar",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SoftQuickActionTile(
                        label = "Elektron jurnal",
                        icon = Icons.Default.TableView,
                        accentColor = PrimaryBlue,
                        onClick = { onNavigateMenu(MenuDestination.JOURNAL) },
                        modifier = Modifier.weight(1f).testTag("quick_journal")
                    )
                    SoftQuickActionTile(
                        label = "Davomat",
                        icon = Icons.AutoMirrored.Filled.FactCheck,
                        accentColor = SuccessGreen,
                        onClick = { onNavigateMenu(MenuDestination.ATTENDANCE) },
                        modifier = Modifier.weight(1f).testTag("quick_attendance")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SoftQuickActionTile(
                        label = "OMR skaner",
                        icon = Icons.Default.DocumentScanner,
                        accentColor = TertiaryIndigo,
                        onClick = { onNavigateMenu(MenuDestination.OMR) },
                        modifier = Modifier.weight(1f).testTag("quick_omr")
                    )
                    SoftQuickActionTile(
                        label = if (data.isAdmin) "Admin paneli" else "To'lovlar",
                        icon = if (data.isAdmin) Icons.Default.AdminPanelSettings else Icons.Default.Payments,
                        accentColor = if (data.isAdmin) PrimaryBlueDark else SecondarySky,
                        onClick = {
                            onNavigateMenu(if (data.isAdmin) MenuDestination.ADMIN_PANEL else MenuDestination.PAYMENTS)
                        },
                        modifier = Modifier.weight(1f).testTag("quick_payment")
                    )
                }
            }
        }

        // 6. Diqqat talab o'quvchilar (At-Risk Radar)
        if (atRiskStudents.isNotEmpty()) {
            item {
                CleanCard(modifier = Modifier.fillMaxWidth(), accentGlow = WarningAmber) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Diqqat talab o'quvchilar (${atRiskStudents.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(6.dp))
                    atRiskStudents.forEachIndexed { idx, item ->
                        if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenStudent(item.student.id) }
                                .padding(vertical = 8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.student.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(item.student.groupName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (item.attendancePercent < 75.0) {
                                        StatusPill("Davomat ${item.attendancePercent.toInt()}%", WarningContainer, WarningAmber)
                                    }
                                    if (item.currentMonthDebt > 0.0) {
                                        StatusPill("Qarz ${formatSoum(item.currentMonthDebt)}", ErrorContainer, ErrorRed)
                                    }
                                    if (item.averageTestPercent in 0.1..59.9) {
                                        StatusPill("Test ${item.averageTestPercent.toInt()}%", ErrorContainer, ErrorRed)
                                    }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            OutlinedButton(
                                onClick = {
                                    val alertText = MainViewModel.buildParentAlertMessage(data.center.name, item)
                                    val shared = sharePlainTextSafely(
                                        context = context,
                                        subject = "Ota-onaga ogohlantirish",
                                        chooserTitle = "Ota-onaga xabar yuborish",
                                        text = alertText
                                    )
                                    if (!shared) {
                                        clipboardManager.setText(AnnotatedString(alertText))
                                        onShowMessage("Ota-ona xabari nusxalandi.")
                                    }
                                },
                                modifier = Modifier.testTag("at_risk_alert_${item.student.id}")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Ota-onaga xabar")
                            }
                        }
                    }
                }
            }
        }

        // 7. 6 Required Dashboard KPIs (Soft UI 3D Tiles)
        item {
            Text(
                text = "Asosiy ko'rsatkichlar",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    KpiTile(
                        label = "Jami o'quvchilar",
                        value = "${dash.totalStudents} nafar",
                        icon = Icons.Default.People,
                        accentColor = PrimaryBlue,
                        modifier = Modifier.weight(1f)
                    )
                    KpiTile(
                        label = "Jami testlar",
                        value = "${dash.totalTests} ta",
                        icon = Icons.Default.Quiz,
                        accentColor = TertiaryIndigo,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    KpiTile(
                        label = "O'rtacha natija",
                        value = String.format(Locale.US, "%.1f%%", dash.averageTestScore),
                        icon = Icons.Default.Analytics,
                        accentColor = SecondarySky,
                        modifier = Modifier.weight(1f)
                    )
                    KpiTile(
                        label = "Bugungi davomat",
                        value = String.format(Locale.US, "%.0f%%", dash.todayAttendancePercent),
                        icon = Icons.AutoMirrored.Filled.FactCheck,
                        accentColor = SuccessGreen,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    KpiTile(
                        label = "Bajarilgan vazifalar",
                        value = String.format(Locale.US, "%.0f%%", dash.completedHomeworkPercent),
                        icon = Icons.Default.CheckCircle,
                        accentColor = WarningAmber,
                        modifier = Modifier.weight(1f)
                    )
                    KpiTile(
                        label = "Umumiy reyting",
                        value = String.format(Locale.US, "%.1f ball", dash.averageOverallRating),
                        icon = Icons.Default.EmojiEvents,
                        accentColor = PrimaryBlueDark,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 8. Main Menu Sections (Soft UI Neumorphic Cards)
        item {
            Text(
                text = "Bosh menyu bo'limlari",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(10.dp))
            val items = if (data.isAdmin) {
                MenuDestination.entries
            } else {
                MenuDestination.entries.filter { dest ->
                    dest != MenuDestination.ADMIN_PANEL &&
                        (dest != MenuDestination.PAYMENTS || data.myTeacherRecord?.canManagePayments != false)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        pair.forEach { dest ->
                            MenuGridCard(
                                dest = dest,
                                onClick = { onNavigateMenu(dest) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuGridCard(
    dest: MenuDestination,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val resolvedAccent = adaptiveBlueAccent(dest.accent)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "menu_card_scale"
    )

    Row(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .softNeumorphic(cornerRadius = 20.dp, pressed = isPressed, accentGlow = resolvedAccent)
            .clip(RoundedCornerShape(20.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = onClick
            )
            .testTag("menu_${dest.route}")
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(resolvedAccent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = dest.icon,
                contentDescription = dest.titleUz,
                tint = resolvedAccent,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = dest.titleUz,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = dest.subtitleUz,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
