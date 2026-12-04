package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.documents.DocumentImportExportEngine
import com.example.data.local.ActiveAuthSession
import com.example.data.local.AppThemeMode
import com.example.data.local.PreferencesStore
import com.example.data.local.TelegramConfig
import com.example.data.remote.CenterRepository
import com.example.data.remote.TelegramService
import com.example.domain.model.AdminFinanceSummary
import com.example.domain.model.AssessmentTest
import com.example.domain.model.AttendanceRecord
import com.example.domain.model.AttendanceStatus
import com.example.domain.model.DashboardSummary
import com.example.domain.model.GroupComparisonStat
import com.example.domain.model.HomeworkRecord
import com.example.domain.model.HomeworkStatus
import com.example.domain.model.NotificationRecord
import com.example.domain.model.NotificationType
import com.example.domain.model.OmrBlankSheetConfig
import com.example.domain.model.OmrScanResult
import com.example.domain.model.PaymentRecord
import com.example.domain.model.PaymentType
import com.example.domain.model.QuestionAccuracyStat
import com.example.domain.model.RaschAnalysisResult
import com.example.domain.model.RaschPersonMetric
import com.example.domain.model.ReportKind
import com.example.domain.model.StudentAnalytics
import com.example.domain.model.StudentRecord
import com.example.domain.model.StudyGroup
import com.example.domain.model.TeacherKpiSummary
import com.example.domain.model.TeacherRecord
import com.example.domain.model.TestAttempt
import com.example.domain.model.TestMode
import com.example.domain.model.TestQuestion
import com.example.domain.model.TutoringCenter
import com.example.domain.model.UserProfile
import com.example.domain.model.UserRole
import com.example.domain.omr.OmrProcessor
import com.example.domain.portal.PortalCredentialsGenerator
import com.example.domain.rasch.RaschEngine
import com.example.domain.update.AppUpdateChecker
import com.example.domain.update.AppUpdateInfo
import com.example.notifications.NotificationFormatter
import com.example.notifications.NotificationSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class SessionData(
    val profile: UserProfile,
    val center: TutoringCenter,
    val teachers: List<TeacherRecord>,
    val groups: List<StudyGroup>,
    val students: List<StudentRecord>,
    val attendance: List<AttendanceRecord>,
    val homework: List<HomeworkRecord>,
    val tests: List<AssessmentTest>,
    val attempts: List<TestAttempt>,
    val payments: List<PaymentRecord>,
    val notifications: List<NotificationRecord>,
    val studentAnalytics: List<StudentAnalytics>,
    val dashboard: DashboardSummary,
    val selectedRaschAnalysis: RaschAnalysisResult?,
    val isAdmin: Boolean = true,
    val myTeacherRecord: TeacherRecord? = null,
    val teacherKpis: List<TeacherKpiSummary> = emptyList()
)

class MainViewModel(
    private val repository: CenterRepository,
    private val preferencesStore: PreferencesStore,
    private val currentUserId: String
) : ViewModel() {

    private val _centerId = MutableStateFlow<String?>(null)
    private val _userProfile = MutableStateFlow<UserProfile?>(null)
    private val _sessionInitError = MutableStateFlow<String?>(null)
    private val _selectedRaschTestId = MutableStateFlow<String?>(null)
    private val _refreshNonce = MutableStateFlow(0)
    private val _isOnline = MutableStateFlow(true)
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _omrScanResult = MutableStateFlow<OmrScanResult?>(null)
    val omrScanResult: StateFlow<OmrScanResult?> = _omrScanResult.asStateFlow()

    private val _omrScannedBitmap = MutableStateFlow<Bitmap?>(null)
    val omrScannedBitmap: StateFlow<Bitmap?> = _omrScannedBitmap.asStateFlow()

    private val _lastAttemptResult = MutableStateFlow<TestAttempt?>(null)
    val lastAttemptResult: StateFlow<TestAttempt?> = _lastAttemptResult.asStateFlow()

    private val _availableUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    val availableUpdate: StateFlow<AppUpdateInfo?> = _availableUpdate.asStateFlow()

    private val _isCheckingUpdate = MutableStateFlow(false)
    val isCheckingUpdate: StateFlow<Boolean> = _isCheckingUpdate.asStateFlow()

    private val _uiSuccessSoundEvent = MutableStateFlow(0)
    val uiSuccessSoundEvent: StateFlow<Int> = _uiSuccessSoundEvent.asStateFlow()

    private fun emitSuccessSound() {
        _uiSuccessSoundEvent.value++
    }

    val telegramConfig: StateFlow<TelegramConfig> = preferencesStore.telegramConfig
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), TelegramConfig())

    val themeMode: StateFlow<AppThemeMode> = preferencesStore.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AppThemeMode.SYSTEM)

    val notificationSettings: StateFlow<NotificationSettings> = preferencesStore.notificationSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), NotificationSettings())

    val activeAuthSession: StateFlow<ActiveAuthSession> = preferencesStore.activeAuthSession
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), ActiveAuthSession())

    fun updateNetworkStatus(online: Boolean) {
        val wasOnline = _isOnline.value
        _isOnline.value = online
        if (online && !wasOnline) {
            if (_userProfile.value == null || !_sessionInitError.value.isNullOrBlank()) {
                initializeSession()
            } else {
                _refreshNonce.value++
                _centerId.value?.let { repository.triggerRefresh(it) }
            }
        }
    }

    fun recheckConnectivity(context: Context) {
        val onlineNow = isDeviceOnline(context)
        _isOnline.value = onlineNow
        if (onlineNow) {
            if (_userProfile.value == null || !_sessionInitError.value.isNullOrBlank()) {
                initializeSession()
            } else {
                _refreshNonce.value++
                _centerId.value?.let { repository.triggerRefresh(it) }
            }
        } else {
            _snackbarMessage.value = "Internet aloqasi hali ham yo'q. Wi-Fi yoki mobil internetni yoqing."
        }
    }

    fun forceOnlineSync() {
        if (!_isOnline.value) {
            _snackbarMessage.value = "Internet aloqasi yo'q — ilova faqat onlayn ishlaydi."
            return
        }
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                if (_userProfile.value == null || !_sessionInitError.value.isNullOrBlank()) {
                    initializeSession()
                } else {
                    _refreshNonce.value++
                    _centerId.value?.let { repository.triggerRefresh(it) }
                }
                _snackbarMessage.value = "Neon bulut bazasi bilan ma'lumotlar yangilandi."
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun clearOmrScan() {
        _omrScanResult.value = null
        _omrScannedBitmap.value = null
    }

    fun clearLastAttempt() {
        _lastAttemptResult.value = null
    }

    fun selectRaschTest(testId: String) {
        _selectedRaschTestId.value = testId
    }

    fun saveThemeMode(mode: AppThemeMode) {
        viewModelScope.launch {
            preferencesStore.saveThemeMode(mode)
        }
    }

    fun updateNotificationSettings(transform: (NotificationSettings) -> NotificationSettings) {
        val updated = transform(notificationSettings.value)
        viewModelScope.launch {
            preferencesStore.saveNotificationSettings(updated)
        }
    }

    fun recordLastSeenNotificationEpoch(epoch: Long) {
        viewModelScope.launch {
            preferencesStore.updateLastSeenNotificationEpoch(epoch)
        }
    }

    fun initializeSession() {
        if (!_isOnline.value) {
            _sessionInitError.value = "Internet aloqasi yo'q — ilova faqat onlayn rejimda ishlaydi."
            return
        }
        _sessionInitError.value = null
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                val authSession = preferencesStore.activeAuthSession.first()
                val preferredCenter = authSession.centerId.ifBlank { preferencesStore.activeCenterId.first().orEmpty() }
                repository.ensureSessionInitialized(
                    preferredCenterId = preferredCenter,
                    role = authSession.role.ifBlank { UserRole.ADMIN.name },
                    accessKey = authSession.accessKey
                )
            }
            result
                .onSuccess { (profile, center) ->
                    _sessionInitError.value = null
                    _userProfile.value = profile
                    _centerId.value = center.id
                    _refreshNonce.value++
                }
                .onFailure { err ->
                    Log.e(TAG, "Session init failed", err)
                    val msg = err.localizedMessage ?: "Sessiyani yuklashda xatolik"
                    _sessionInitError.value = msg
                    _snackbarMessage.value = msg
                }
        }
    }

    fun switchCenter(newCenterId: String) {
        val clean = newCenterId.trim()
        if (clean.isBlank()) {
            _snackbarMessage.value = "Markaz ID kiriting."
            return
        }
        if (!_isOnline.value) {
            _snackbarMessage.value = "Internet aloqasi yo'q — markazni ulab bo'lmaydi."
            return
        }
        viewModelScope.launch {
            preferencesStore.saveActiveCenterId(clean)
            initializeSession()
            _snackbarMessage.value = "Markaz ID yangilandi."
        }
    }

    private fun currentData(): SessionData? = (sessionState.value as? UiState.Success)?.data

    private fun requireOnlineAndData(): SessionData? {
        if (!_isOnline.value) {
            _snackbarMessage.value = "Internet aloqasi uzilgan. Amal bajarish uchun internetni yoqing."
            return null
        }
        val data = currentData()
        if (data == null) {
            _snackbarMessage.value = "Ma'lumotlar hali yuklanmoqda, biroz kuting."
            return null
        }
        return data
    }

    private data class SessionStreamParams(
        val centerId: String?,
        val profile: UserProfile?,
        val initError: String?,
        val isOnline: Boolean,
        val refreshNonce: Int
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    val sessionState: StateFlow<UiState<SessionData>> = combine(
        _centerId,
        _userProfile,
        _sessionInitError,
        _isOnline,
        _refreshNonce
    ) { cid, prof, err, online, nonce ->
        SessionStreamParams(cid, prof, err, online, nonce)
    }
        .flatMapLatest { params ->
            val centerId = params.centerId
            val profile = params.profile
            val initErr = params.initError
            if (!params.isOnline) {
                flowOf(UiState.Error("Internet aloqasi uzilgan. Ilova faqat onlayn (Neon bulut) rejimida ishlaydi."))
            } else if (!initErr.isNullOrBlank()) {
                flowOf(UiState.Error(initErr))
            } else if (centerId.isNullOrBlank() || profile == null) {
                flowOf(UiState.Loading)
            } else {
                combine(
                    repository.observeCenterSnapshot(centerId),
                    _selectedRaschTestId,
                    preferencesStore.activeAuthSession
                ) { snap, selectedTestId, authSession ->
                    val base = BaseSlice(
                        center = snap.center,
                        teachers = snap.teachers,
                        groups = snap.groups,
                        students = snap.students,
                        attendance = snap.attendance
                    )
                    val sec = SecondarySlice(
                        homework = snap.homework,
                        tests = snap.tests,
                        attempts = snap.attempts,
                        payments = snap.payments,
                        notifications = snap.notifications
                    )
                    val effectiveCenter = base.center ?: TutoringCenter(
                        id = centerId,
                        ownerUid = profile.userId,
                        memberUids = listOf(currentUserId)
                    )
                    val myTeacherRecord = base.teachers.firstOrNull { it.teacherUid == currentUserId }
                    val isAdminCapable = effectiveCenter.ownerUid == currentUserId ||
                        currentUserId in effectiveCenter.adminUids ||
                        (profile.roleEnum() == UserRole.ADMIN && myTeacherRecord == null)
                    val isAdmin = when (authSession.role) {
                        "TEACHER" -> false
                        "ADMIN" -> isAdminCapable || effectiveCenter.ownerUid == currentUserId
                        else -> isAdminCapable
                    }
                    if (!isAdmin && myTeacherRecord != null && !myTeacherRecord.active) {
                        return@combine UiState.Error(
                            "Sizning o'qituvchi hisobingiz administrator tomonidan vaqtincha bloklangan. Iltimos, markaz administratoriga murojaat qiling."
                        )
                    }
                    val visibleGroups = if (isAdmin) base.groups else base.groups.filter {
                        it.teacherUid == currentUserId ||
                            (myTeacherRecord != null && (it.assignedTeacherId == myTeacherRecord.id || it.id in myTeacherRecord.assignedGroupIds))
                    }
                    val visibleStudents = if (isAdmin) base.students else base.students.filter {
                        it.teacherUid == currentUserId || visibleGroups.any { g -> g.id == it.groupId }
                    }
                    val visibleStudentIds = visibleStudents.map { it.id }.toSet()
                    val visibleAttendance = if (isAdmin) base.attendance else base.attendance.filter { it.studentId in visibleStudentIds }
                    val visibleHomework = if (isAdmin) sec.homework else sec.homework.filter { it.studentId in visibleStudentIds }
                    val visibleTests = if (isAdmin) sec.tests else sec.tests.filter {
                        it.teacherUid == currentUserId ||
                            it.groupId.isBlank() ||
                            it.groupId.equals("ALL", ignoreCase = true) ||
                            visibleGroups.any { g -> g.id == it.groupId }
                    }
                    val visibleAttempts = if (isAdmin) sec.attempts else sec.attempts.filter { it.studentId in visibleStudentIds }
                    val visiblePayments = if (isAdmin) sec.payments else sec.payments.filter { it.studentId in visibleStudentIds }
                    val visibleNotifications = if (isAdmin) {
                        sec.notifications
                    } else {
                        sec.notifications.filter { it.studentId.isBlank() || it.studentId in visibleStudentIds }
                    }

                    val targetTest = visibleTests.firstOrNull { it.id == selectedTestId }
                        ?: visibleTests.firstOrNull()
                    val studentsById = visibleStudents.associateBy { it.id }

                    val raschResult = targetTest?.let { test ->
                        val anchors = RaschEngine.buildAnchorDictionary(visibleTests, visibleAttempts, test.id)
                        RaschEngine.analyzeTest(
                            test = test,
                            attempts = visibleAttempts.filter { it.testId == test.id },
                            studentsById = studentsById,
                            externalAnchorDifficulties = anchors
                        )
                    }
                    val raschByStudent: Map<String, RaschPersonMetric> =
                        raschResult?.persons?.associateBy { it.studentId }.orEmpty()

                    val todayStr = todayDate()
                    val monthKey = currentMonthKey()

                    val analytics = visibleStudents.map { stu ->
                        RaschEngine.computeStudentAnalytics(
                            student = stu,
                            center = effectiveCenter,
                            attempts = visibleAttempts,
                            attendance = visibleAttendance,
                            homework = visibleHomework,
                            payments = visiblePayments,
                            raschByStudent = raschByStudent,
                            currentMonthKey = monthKey
                        )
                    }.sortedByDescending { it.overallRatingScore }

                    val todayAtt = visibleAttendance.filter { it.date == todayStr }
                    val todayAttPct = if (todayAtt.isNotEmpty()) {
                        (todayAtt.count {
                            it.statusEnum() == AttendanceStatus.KELDI || it.statusEnum() == AttendanceStatus.KECHIKDI
                        }.toDouble() / todayAtt.size.toDouble()) * 100.0
                    } else 0.0

                    val hwDonePct = if (visibleHomework.isNotEmpty()) {
                        (visibleHomework.count { it.statusEnum() == HomeworkStatus.BAJARILDI }.toDouble() / visibleHomework.size.toDouble()) * 100.0
                    } else 0.0

                    val avgTestPct = if (visibleAttempts.isNotEmpty()) visibleAttempts.map { it.percentage }.average() else 0.0
                    val avgRating = if (analytics.isNotEmpty()) analytics.map { it.overallRatingScore }.average() else 0.0
                    val totalDebt = analytics.sumOf { it.currentMonthDebt }
                    val unreadNotifs = visibleNotifications.count { !it.read }

                    val dashboard = DashboardSummary(
                        totalStudents = visibleStudents.size,
                        totalTests = visibleTests.size,
                        averageTestScore = avgTestPct,
                        todayAttendancePercent = todayAttPct,
                        completedHomeworkPercent = hwDonePct,
                        averageOverallRating = avgRating,
                        totalDebtAmount = totalDebt,
                        unreadNotifications = unreadNotifs
                    )

                    val teacherKpis = if (isAdmin) {
                        computeTeacherKpis(
                            teachers = base.teachers,
                            groups = base.groups,
                            students = base.students,
                            attempts = sec.attempts,
                            attendance = base.attendance,
                            payments = sec.payments,
                            currentMonthKey = monthKey
                        )
                    } else {
                        emptyList()
                    }

                    UiState.Success(
                        SessionData(
                            profile = profile,
                            center = effectiveCenter,
                            teachers = if (isAdmin) base.teachers.sortedBy { it.fullName } else listOfNotNull(myTeacherRecord),
                            groups = visibleGroups.sortedBy { it.name },
                            students = visibleStudents.sortedBy { it.fullName },
                            attendance = visibleAttendance.sortedByDescending { it.date },
                            homework = visibleHomework.sortedByDescending { it.assignedDate },
                            tests = visibleTests.sortedByDescending { it.createdAtEpoch },
                            attempts = visibleAttempts.sortedByDescending { it.submittedAtEpoch },
                            payments = visiblePayments.sortedByDescending { it.paymentDate },
                            notifications = visibleNotifications.sortedByDescending { it.createdAtEpoch },
                            studentAnalytics = analytics,
                            dashboard = dashboard,
                            selectedRaschAnalysis = raschResult,
                            isAdmin = isAdmin,
                            myTeacherRecord = myTeacherRecord,
                            teacherKpis = teacherKpis
                        )
                    )
                }.flowOn(Dispatchers.Default)
                    .catch { error ->
                        if (error is CancellationException) throw error
                        Log.w(TAG, "Ma'lumotlarni yuklashda xatolik yuz berdi", error)
                        emit(UiState.Error(error.message ?: "Ma'lumotlarni yuklashda xatolik yuz berdi"))
                    }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private var didAutoBackfillPortals = false
    private var didAutoCheckUpdates = false
    private var lastSyncedTeacherStamp = ""

    init {
        initializeSession()
        viewModelScope.launch {
            sessionState.collect { state ->
                if (state is UiState.Success) {
                    if (!didAutoBackfillPortals) {
                        val needsBackfill = state.data.students.any { it.portalKey.isBlank() || it.portalCode.isBlank() }
                        if (needsBackfill) {
                            didAutoBackfillPortals = true
                            syncAllStudentPortalsInternal(state.data, silent = true)
                        } else if (state.data.students.isNotEmpty()) {
                            didAutoBackfillPortals = true
                        }
                    }
                    if (!didAutoCheckUpdates) {
                        didAutoCheckUpdates = true
                        checkForUpdatesInternal(state.data.center, manual = false)
                    } else {
                        val centerUpdate = AppUpdateChecker.resolveCenterUpdate(
                            center = state.data.center,
                            currentCode = BuildConfig.VERSION_CODE,
                            currentName = BuildConfig.VERSION_NAME
                        )
                        if (centerUpdate != null && _availableUpdate.value == null) {
                            _availableUpdate.value = centerUpdate
                        }
                    }
                    if (state.data.isAdmin) {
                        val stamp = state.data.teachers.joinToString("|") {
                            "${it.id}:${it.teacherUid}:${it.active}:${it.assignedGroupIds.joinToString(",")}"
                        } + "::" + state.data.groups.size + "::" + state.data.students.size
                        if (stamp != lastSyncedTeacherStamp) {
                            lastSyncedTeacherStamp = stamp
                            state.data.teachers.filter { it.isClaimedByTeacher() && it.active }.forEach { teacher ->
                                repository.syncTeacherMembershipToAssignedDocs(
                                    center = state.data.center,
                                    teacher = teacher,
                                    groups = state.data.groups,
                                    students = state.data.students
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private data class BaseSlice(
        val center: TutoringCenter?,
        val teachers: List<TeacherRecord>,
        val groups: List<StudyGroup>,
        val students: List<StudentRecord>,
        val attendance: List<AttendanceRecord>
    )

    private data class SecondarySlice(
        val homework: List<HomeworkRecord>,
        val tests: List<AssessmentTest>,
        val attempts: List<TestAttempt>,
        val payments: List<PaymentRecord>,
        val notifications: List<NotificationRecord>
    )

    // --- ACTIONS ---

    fun saveGroup(
        existing: StudyGroup?,
        name: String,
        subject: String,
        teacherName: String,
        scheduleDays: String,
        lessonTime: String,
        assignedTeacher: TeacherRecord? = null
    ) {
        val data = requireOnlineAndData() ?: return
        if (!data.isAdmin && data.myTeacherRecord?.canManageStudents == false) {
            _snackbarMessage.value = "Guruh yaratish/tahrirlash huquqi administrator tomonidan cheklangan."
            return
        }
        if (!data.isAdmin && existing != null &&
            existing.teacherUid != currentUserId &&
            existing.assignedTeacherId != data.myTeacherRecord?.id
        ) {
            _snackbarMessage.value = "Siz faqat o'zingizga biriktirilgan guruhni tahrirlay olasiz."
            return
        }
        if (name.isBlank() || subject.isBlank()) {
            _snackbarMessage.value = "Guruh nomi va fan kiritilishi shart."
            return
        }
        viewModelScope.launch {
            repository.addOrUpdateGroup(
                center = data.center,
                existingGroup = existing,
                name = name,
                subject = subject,
                teacherName = teacherName.ifBlank { data.profile.displayName },
                scheduleDays = scheduleDays.ifBlank { "Du-Chor-Ju" },
                lessonTime = lessonTime.ifBlank { "15:00" },
                assignedTeacher = if (data.isAdmin) assignedTeacher else data.myTeacherRecord,
                actingTeacherUid = if (!data.isAdmin) currentUserId else ""
            ).onSuccess {
                _snackbarMessage.value = if (existing == null) "Guruh qo'shildi." else "Guruh yangilandi."
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Guruhni saqlashda xatolik"
            }
        }
    }

    fun deleteGroup(groupId: String) {
        val data = requireOnlineAndData() ?: return
        if (!data.isAdmin) {
            _snackbarMessage.value = "Faqat administrator guruhni o'chira oladi."
            return
        }
        viewModelScope.launch {
            repository.deleteGroup(data.center, groupId)
                .onSuccess { _snackbarMessage.value = "Guruh o'chirildi (o'quvchilar guruhsiz holatga o'tkazildi)." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Guruhni o'chirishda xatolik." }
        }
    }

    fun transferStudentToGroup(student: StudentRecord, targetGroup: StudyGroup) {
        val data = requireOnlineAndData() ?: return
        if (!data.isAdmin) {
            _snackbarMessage.value = "Faqat administrator o'quvchini boshqa guruhga ko'chira oladi."
            return
        }
        if (student.groupId == targetGroup.id) {
            _snackbarMessage.value = "O'quvchi allaqachon ushbu guruhda."
            return
        }
        viewModelScope.launch {
            repository.transferStudentToGroup(data.center, student, targetGroup)
                .onSuccess { moved ->
                    syncStudentPortalSnapshot(data, moved)
                    _snackbarMessage.value = "${moved.fullName} -> ${targetGroup.name} guruhiga ko'chirildi."
                }
                .onFailure {
                    _snackbarMessage.value = it.localizedMessage ?: "Guruhga ko'chirishda xatolik."
                }
        }
    }

    fun saveStudent(
        existing: StudentRecord?,
        fullName: String,
        phone: String,
        parentPhone: String,
        group: StudyGroup?,
        subject: String,
        enrolledDate: String,
        monthlyFee: Double,
        discountPercent: Double,
        portalLogin: String = "",
        portalCode: String = ""
    ) {
        val data = requireOnlineAndData() ?: return
        if (!data.isAdmin && data.myTeacherRecord?.canManageStudents == false) {
            _snackbarMessage.value = "O'quvchi qo'shish/tahrirlash huquqi administrator tomonidan cheklangan."
            return
        }
        if (fullName.isBlank()) {
            _snackbarMessage.value = "O'quvchi ism-familiyasini kiriting."
            return
        }
        viewModelScope.launch {
            repository.addOrUpdateStudent(
                center = data.center,
                existingStudent = existing,
                fullName = fullName,
                phone = phone,
                parentPhone = parentPhone,
                group = group,
                subject = subject,
                enrolledDate = enrolledDate.ifBlank { todayDate() },
                monthlyFee = monthlyFee,
                discountPercent = discountPercent,
                portalLogin = portalLogin,
                portalCode = portalCode
            ).onSuccess { savedStudent ->
                syncStudentPortalSnapshot(data, savedStudent)
                _snackbarMessage.value = if (existing == null) {
                    "O'quvchi qo'shildi. Kabinet kodi: ${savedStudent.portalCode}"
                } else {
                    "O'quvchi ma'lumotlari yangilandi."
                }
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "O'quvchini saqlashda xatolik"
            }
        }
    }

    fun regenerateStudentPortalCredentials(student: StudentRecord) {
        val data = requireOnlineAndData() ?: return
        if (!data.isAdmin && data.myTeacherRecord?.canManageStudents == false) {
            _snackbarMessage.value = "O'quvchi kabinet kodini yangilash huquqi cheklangan."
            return
        }
        val fresh = PortalCredentialsGenerator.generateForStudent(student.fullName)
        val group = data.groups.firstOrNull { it.id == student.groupId }
        viewModelScope.launch {
            repository.addOrUpdateStudent(
                center = data.center,
                existingStudent = student,
                fullName = student.fullName,
                phone = student.phone,
                parentPhone = student.parentPhone,
                group = group,
                subject = student.subject,
                enrolledDate = student.enrolledDate,
                monthlyFee = student.monthlyFee,
                discountPercent = student.discountPercent,
                portalLogin = student.portalLogin.ifBlank { fresh.login },
                portalCode = fresh.code
            ).onSuccess { savedStudent ->
                syncStudentPortalSnapshot(data, savedStudent)
                _snackbarMessage.value = "Yangi kirish kodi yaratildi: ${savedStudent.portalCode}"
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Kodni yangilashda xatolik"
            }
        }
    }

    fun syncAllStudentPortals() {
        val data = requireOnlineAndData() ?: return
        viewModelScope.launch {
            syncAllStudentPortalsInternal(data, silent = false)
        }
    }

    private suspend fun syncAllStudentPortalsInternal(data: SessionData, silent: Boolean) {
        var syncedCount = 0
        data.students.forEach { stu ->
            val resolvedStu = if (stu.portalKey.isBlank() || stu.portalCode.isBlank()) {
                val fresh = PortalCredentialsGenerator.generateForStudent(stu.fullName)
                val grp = data.groups.firstOrNull { it.id == stu.groupId }
                repository.addOrUpdateStudent(
                    center = data.center,
                    existingStudent = stu,
                    fullName = stu.fullName,
                    phone = stu.phone,
                    parentPhone = stu.parentPhone,
                    group = grp,
                    subject = stu.subject,
                    enrolledDate = stu.enrolledDate,
                    monthlyFee = stu.monthlyFee,
                    discountPercent = stu.discountPercent,
                    portalLogin = stu.portalLogin.ifBlank { fresh.login },
                    portalCode = stu.portalCode.ifBlank { fresh.code }
                ).getOrNull() ?: stu
            } else {
                stu
            }
            if (syncStudentPortalSnapshot(data, resolvedStu).isSuccess) {
                syncedCount++
            }
        }
        if (!silent) {
            _snackbarMessage.value = "$syncedCount ta o'quvchi kabineti sinxronlandi."
        }
    }

    fun deleteStudent(studentId: String) {
        val data = requireOnlineAndData() ?: return
        if (!data.isAdmin && data.myTeacherRecord?.canManageStudents == false) {
            _snackbarMessage.value = "O'quvchini o'chirish huquqi administrator tomonidan cheklangan."
            return
        }
        val existingKey = data.students.firstOrNull { it.id == studentId }?.portalKey.orEmpty()
        viewModelScope.launch {
            repository.deleteStudent(data.center, studentId, existingKey)
                .onSuccess { _snackbarMessage.value = "O'quvchi o'chirildi." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "O'chirishda xatolik" }
        }
    }

    fun markAttendance(
        student: StudentRecord,
        date: String,
        status: AttendanceStatus,
        note: String,
        existing: AttendanceRecord?
    ) {
        val data = requireOnlineAndData() ?: return
        viewModelScope.launch {
            repository.recordAttendance(data.center, student, date, status, note, existing)
                .onSuccess {
                    val syntheticAtt = AttendanceRecord(
                        id = existing?.id ?: "${student.id}_${date.replace("-", "")}",
                        studentId = student.id,
                        groupId = student.groupId,
                        date = date,
                        monthKey = date.take(7),
                        status = status.name,
                        note = note
                    )
                    val updatedAtt = data.attendance.filterNot {
                        it.id == syntheticAtt.id || (it.studentId == student.id && it.date == date)
                    } + syntheticAtt
                    var updatedNotifs = data.notifications
                    if (status == AttendanceStatus.KELMADI || status == AttendanceStatus.KECHIKDI) {
                        val (title, msg) = NotificationFormatter.formatAttendance(
                            studentName = student.fullName,
                            groupName = student.groupName,
                            date = date,
                            status = status
                        )
                        sendAndRecordNotification(
                            data.center,
                            student.id,
                            student.fullName,
                            NotificationType.DAVOMAT,
                            title,
                            msg
                        )
                        updatedNotifs = updatedNotifs + NotificationRecord(
                            studentId = student.id,
                            studentName = student.fullName,
                            type = NotificationType.DAVOMAT.name,
                            title = title,
                            message = msg,
                            createdAtEpoch = System.currentTimeMillis() / 1000L
                        )
                    }
                    syncStudentPortalSnapshot(data, student, attendanceOverride = updatedAtt, notificationsOverride = updatedNotifs)
                    emitSuccessSound()
                    _snackbarMessage.value = "${student.fullName}: ${status.labelUz} saqlandi."
                }
                .onFailure {
                    _snackbarMessage.value = it.localizedMessage ?: "Davomatni saqlashda xatolik"
                }
        }
    }

    fun saveHomework(
        student: StudentRecord,
        assignedDate: String,
        title: String,
        content: String,
        status: HomeworkStatus,
        readinessScore: Int,
        comment: String,
        existingId: String? = null
    ) {
        val data = requireOnlineAndData() ?: return
        if (title.isBlank()) {
            _snackbarMessage.value = "Vazifa sarlavhasini kiriting."
            return
        }
        viewModelScope.launch {
            repository.saveHomework(
                center = data.center,
                student = student,
                assignedDate = assignedDate,
                title = title,
                content = content,
                status = status,
                readinessScore = readinessScore,
                comment = comment,
                existingId = existingId
            )
                .onSuccess {
                    val syntheticHw = HomeworkRecord(
                        id = existingId ?: UUID.randomUUID().toString().take(12),
                        studentId = student.id,
                        groupId = student.groupId,
                        assignedDate = assignedDate,
                        title = title,
                        content = content,
                        completionStatus = status.name,
                        readinessScore = readinessScore.toLong(),
                        teacherComment = comment
                    )
                    val updatedHw = data.homework.filterNot { it.id == syntheticHw.id } + syntheticHw
                    val (nTitle, nMsg) = NotificationFormatter.formatGradeOrHomework(
                        studentName = student.fullName,
                        title = title,
                        status = status,
                        score = readinessScore,
                        comment = comment,
                        isJournalGrade = false
                    )
                    sendAndRecordNotification(
                        data.center,
                        student.id,
                        student.fullName,
                        NotificationType.VAZIFA,
                        nTitle,
                        nMsg
                    )
                    val updatedNotifs = data.notifications + NotificationRecord(
                        studentId = student.id,
                        studentName = student.fullName,
                        type = NotificationType.VAZIFA.name,
                        title = nTitle,
                        message = nMsg,
                        createdAtEpoch = System.currentTimeMillis() / 1000L
                    )
                    syncStudentPortalSnapshot(data, student, homeworkOverride = updatedHw, notificationsOverride = updatedNotifs)
                    emitSuccessSound()
                    _snackbarMessage.value = "Uy vazifasi baholandi."
                }
                .onFailure {
                    _snackbarMessage.value = it.localizedMessage ?: "Vazifani saqlashda xatolik"
                }
        }
    }

    fun saveJournalCell(
        student: StudentRecord,
        date: String,
        attendanceStatus: AttendanceStatus,
        attendanceNote: String,
        existingAttendance: AttendanceRecord?,
        gradeScore: Int?,
        homeworkTitle: String,
        teacherComment: String,
        existingHomework: HomeworkRecord?
    ) {
        val data = requireOnlineAndData() ?: return
        viewModelScope.launch {
            val attRes = repository.recordAttendance(
                center = data.center,
                student = student,
                date = date,
                status = attendanceStatus,
                note = attendanceNote,
                existingRecord = existingAttendance
            )
            if (attRes.isFailure) {
                _snackbarMessage.value = attRes.exceptionOrNull()?.localizedMessage ?: "Jurnal davomatini saqlashda xatolik"
                return@launch
            }

            val syntheticAtt = AttendanceRecord(
                id = existingAttendance?.id ?: "${student.id}_${date.replace("-", "")}",
                studentId = student.id,
                groupId = student.groupId,
                date = date,
                monthKey = date.take(7),
                status = attendanceStatus.name,
                note = attendanceNote
            )
            val updatedAtt = data.attendance.filterNot {
                it.id == syntheticAtt.id || (it.studentId == student.id && it.date == date)
            } + syntheticAtt

            var updatedHw = data.homework
            var updatedNotifs = data.notifications
            if (gradeScore != null || homeworkTitle.isNotBlank() || teacherComment.isNotBlank()) {
                val safeScore = (gradeScore ?: existingHomework?.readinessScore?.toInt() ?: 85).coerceIn(0, 100)
                val resolvedTitle = homeworkTitle.trim().ifBlank { existingHomework?.title?.ifBlank { "Dars faoliyati ($date)" } ?: "Dars faoliyati ($date)" }
                val hwStatus = when {
                    safeScore >= 70 -> HomeworkStatus.BAJARILDI
                    safeScore >= 35 -> HomeworkStatus.QISMAN
                    else -> HomeworkStatus.BAJARILMADI
                }
                val hwRes = repository.saveHomework(
                    center = data.center,
                    student = student,
                    assignedDate = date,
                    title = resolvedTitle,
                    content = existingHomework?.content.orEmpty(),
                    status = hwStatus,
                    readinessScore = safeScore,
                    comment = teacherComment,
                    existingId = existingHomework?.id,
                    upsertByStudentDate = true
                )
                if (hwRes.isFailure) {
                    _snackbarMessage.value = hwRes.exceptionOrNull()?.localizedMessage ?: "Jurnal bahosini saqlashda xatolik"
                    return@launch
                }
                val hwId = existingHomework?.id?.takeIf { it.isNotBlank() }
                    ?: "hw_${student.id}_${date.replace("-", "")}"
                val syntheticHw = HomeworkRecord(
                    id = hwId,
                    studentId = student.id,
                    groupId = student.groupId,
                    assignedDate = date,
                    title = resolvedTitle,
                    completionStatus = hwStatus.name,
                    readinessScore = safeScore.toLong(),
                    teacherComment = teacherComment,
                    updatedAtEpoch = System.currentTimeMillis() / 1000L
                )
                updatedHw = data.homework.filterNot {
                    it.id == hwId || (it.studentId == student.id && it.assignedDate == date)
                } + syntheticHw

                if (gradeScore != null) {
                    val (gTitle, gMsg) = NotificationFormatter.formatGradeOrHomework(
                        studentName = student.fullName,
                        title = resolvedTitle,
                        status = hwStatus,
                        score = safeScore,
                        comment = teacherComment,
                        isJournalGrade = true
                    )
                    sendAndRecordNotification(
                        data.center,
                        student.id,
                        student.fullName,
                        NotificationType.VAZIFA,
                        gTitle,
                        gMsg
                    )
                    updatedNotifs = updatedNotifs + NotificationRecord(
                        studentId = student.id,
                        studentName = student.fullName,
                        type = NotificationType.VAZIFA.name,
                        title = gTitle,
                        message = gMsg,
                        createdAtEpoch = System.currentTimeMillis() / 1000L
                    )
                }
            }

            if (attendanceStatus == AttendanceStatus.KELMADI || attendanceStatus == AttendanceStatus.KECHIKDI) {
                val (aTitle, aMsg) = NotificationFormatter.formatAttendance(
                    studentName = student.fullName,
                    groupName = student.groupName,
                    date = date,
                    status = attendanceStatus
                )
                sendAndRecordNotification(
                    data.center,
                    student.id,
                    student.fullName,
                    NotificationType.DAVOMAT,
                    aTitle,
                    aMsg
                )
                updatedNotifs = updatedNotifs + NotificationRecord(
                    studentId = student.id,
                    studentName = student.fullName,
                    type = NotificationType.DAVOMAT.name,
                    title = aTitle,
                    message = aMsg,
                    createdAtEpoch = System.currentTimeMillis() / 1000L
                )
            }

            syncStudentPortalSnapshot(
                data = data,
                student = student,
                attendanceOverride = updatedAtt,
                homeworkOverride = updatedHw,
                notificationsOverride = updatedNotifs
            )
            emitSuccessSound()
            val gradeLabel = gradeScore?.let { " • $it ball" }.orEmpty()
            _snackbarMessage.value = "${student.fullName} ($date): ${attendanceStatus.shortUz}$gradeLabel saqlandi."
        }
    }

    fun markGroupAllPresent(
        groupStudents: List<StudentRecord>,
        date: String
    ) {
        val data = requireOnlineAndData() ?: return
        if (groupStudents.isEmpty()) {
            _snackbarMessage.value = "Belgilash uchun o'quvchilar topilmadi."
            return
        }
        viewModelScope.launch {
            val existingByStudent = data.attendance
                .filter { it.date == date }
                .associateBy { it.studentId }
            repository.markGroupAttendanceBulk(
                center = data.center,
                students = groupStudents,
                date = date,
                status = AttendanceStatus.KELDI,
                existingByStudent = existingByStudent
            ).onSuccess { count ->
                val updatedAtt = data.attendance.filterNot { att ->
                    att.date == date && groupStudents.any { it.id == att.studentId }
                } + groupStudents.map { stu ->
                    AttendanceRecord(
                        id = existingByStudent[stu.id]?.id ?: "${stu.id}_${date.replace("-", "")}",
                        studentId = stu.id,
                        groupId = stu.groupId,
                        date = date,
                        monthKey = date.take(7),
                        status = AttendanceStatus.KELDI.name
                    )
                }
                groupStudents.forEach { stu ->
                    syncStudentPortalSnapshot(data, stu, attendanceOverride = updatedAtt)
                }
                emitSuccessSound()
                _snackbarMessage.value = "$count nafar o'quvchi '$date' uchun Keldi deb belgilandi."
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Ommaviy davomatni saqlashda xatolik."
            }
        }
    }

    fun batchGradeGroupHomework(
        groupStudents: List<StudentRecord>,
        date: String,
        title: String,
        score: Int,
        comment: String
    ) {
        val data = requireOnlineAndData() ?: return
        if (groupStudents.isEmpty()) return
        val safeTitle = title.trim().ifBlank { "Guruh mashg'uloti ($date)" }
        val safeScore = score.coerceIn(0, 100)
        val status = when {
            safeScore >= 70 -> HomeworkStatus.BAJARILDI
            safeScore >= 35 -> HomeworkStatus.QISMAN
            else -> HomeworkStatus.BAJARILMADI
        }
        viewModelScope.launch {
            repository.batchUpsertGroupHomework(
                center = data.center,
                students = groupStudents,
                assignedDate = date,
                title = safeTitle,
                status = status,
                readinessScore = safeScore,
                comment = comment
            ).onSuccess { count ->
                val safeDate = date.replace("-", "")
                val targetIds = groupStudents.map { it.id }.toSet()
                val updatedHw = data.homework.filterNot {
                    it.studentId in targetIds && it.assignedDate == date
                } + groupStudents.map { stu ->
                    HomeworkRecord(
                        id = "hw_${stu.id}_$safeDate",
                        studentId = stu.id,
                        groupId = stu.groupId,
                        assignedDate = date,
                        title = safeTitle,
                        completionStatus = status.name,
                        readinessScore = safeScore.toLong(),
                        teacherComment = comment
                    )
                }
                groupStudents.forEach { stu ->
                    syncStudentPortalSnapshot(data, stu, homeworkOverride = updatedHw)
                }
                emitSuccessSound()
                _snackbarMessage.value = "$count nafar o'quvchiga $safeScore ball qo'yildi."
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Ommaviy baholashda xatolik."
            }
        }
    }

    fun duplicateTest(test: AssessmentTest) {
        val data = requireOnlineAndData() ?: return
        if (!data.isAdmin && data.myTeacherRecord?.canManageTests == false) {
            _snackbarMessage.value = "Test yaratish huquqi administrator tomonidan cheklangan."
            return
        }
        viewModelScope.launch {
            repository.saveTest(
                center = data.center,
                title = "${test.title} (nusxa)",
                subject = test.subject,
                groupId = test.groupId,
                durationMinutes = test.durationMinutes.toInt().coerceAtLeast(5),
                questions = test.questions,
                actingTeacherUid = if (!data.isAdmin) currentUserId else ""
            ).onSuccess {
                _snackbarMessage.value = "\"${test.title}\" nusxasi yaratildi."
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Testni nusxalashda xatolik."
            }
        }
    }

    fun createTest(
        title: String,
        subject: String,
        groupId: String,
        durationMinutes: Int,
        questions: List<TestQuestion>
    ) {
        val data = requireOnlineAndData() ?: return
        if (!data.isAdmin && data.myTeacherRecord?.canManageTests == false) {
            _snackbarMessage.value = "Test yaratish huquqi administrator tomonidan cheklangan."
            return
        }
        if (title.isBlank() || questions.isEmpty()) {
            _snackbarMessage.value = "Test nomi va kamida 1 ta savol kiriting."
            return
        }
        viewModelScope.launch {
            repository.saveTest(
                center = data.center,
                title = title,
                subject = subject.ifBlank { "Umumiy" },
                groupId = groupId,
                durationMinutes = durationMinutes,
                questions = questions,
                actingTeacherUid = if (!data.isAdmin) currentUserId else ""
            )
                .onSuccess { _snackbarMessage.value = "Test saqlandi (${questions.size} ta savol)." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Testni saqlashda xatolik" }
        }
    }

    fun deleteTest(testId: String) {
        val data = requireOnlineAndData() ?: return
        if (!data.isAdmin && data.myTeacherRecord?.canManageTests == false) {
            _snackbarMessage.value = "Testni o'chirish huquqi cheklangan."
            return
        }
        viewModelScope.launch {
            repository.deleteTest(data.center, testId)
                .onSuccess { _snackbarMessage.value = "Test o'chirildi." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Testni o'chirishda xatolik." }
        }
    }

    fun importQuestionsFromFile(context: Context, uri: Uri, nameOrMime: String, onLoaded: (List<TestQuestion>) -> Unit) {
        viewModelScope.launch {
            try {
                val parsed = withContext(Dispatchers.IO) {
                    DocumentImportExportEngine.importQuestionsFromUri(context, uri, nameOrMime)
                }
                if (parsed.isEmpty()) {
                    _snackbarMessage.value = "Fayldan savollar topilmadi. Format: Savol | A | B | C | D | Javob."
                } else {
                    onLoaded(parsed)
                    _snackbarMessage.value = "${parsed.size} ta savol import qilindi."
                }
            } catch (e: Exception) {
                _snackbarMessage.value = "Import xatosi: ${e.localizedMessage}"
            }
        }
    }

    fun submitTestAttempt(
        attemptKey: String,
        test: AssessmentTest,
        student: StudentRecord,
        mode: TestMode,
        answers: List<String>,
        uncertainQuestions: List<Int> = emptyList()
    ) {
        val data = requireOnlineAndData() ?: return
        viewModelScope.launch {
            val sortedQuestions = test.questions.sortedBy { it.index }
            val correct = sortedQuestions.indices.count { i ->
                val given = answers.getOrNull(i).orEmpty()
                sortedQuestions[i].isAnswerCorrect(given)
            }
            val (theta, se) = RaschEngine.estimateSingleAttemptTheta(correct, sortedQuestions.size)

            repository.submitTestAttempt(
                center = data.center,
                attemptKey = attemptKey,
                test = test,
                student = student,
                mode = mode,
                answers = answers,
                uncertainQuestions = uncertainQuestions,
                raschTheta = theta,
                raschSe = se
            ).onSuccess { attempt ->
                _lastAttemptResult.value = attempt
                val levelUz = when {
                    attempt.raschTheta >= 1.5 -> "Oliy daraja"
                    attempt.raschTheta >= 0.4 -> "Yuqori"
                    attempt.raschTheta >= -0.4 -> "O'rta"
                    else -> "Tayanch"
                }
                val (nTitle, nMsg) = NotificationFormatter.formatTestResult(
                    studentName = student.fullName,
                    testTitle = test.title,
                    correct = attempt.correctCount.toInt(),
                    total = sortedQuestions.size,
                    pct = attempt.percentage,
                    theta = attempt.raschTheta,
                    levelUz = levelUz
                )
                sendAndRecordNotification(
                    data.center,
                    student.id,
                    student.fullName,
                    NotificationType.TEST,
                    nTitle,
                    nMsg
                )
                val updatedAttempts = data.attempts.filterNot { it.attemptKey == attempt.attemptKey } + attempt
                val updatedNotifs = data.notifications + NotificationRecord(
                    studentId = student.id,
                    studentName = student.fullName,
                    type = NotificationType.TEST.name,
                    title = nTitle,
                    message = nMsg,
                    createdAtEpoch = System.currentTimeMillis() / 1000L
                )
                syncStudentPortalSnapshot(data, student, attemptsOverride = updatedAttempts, notificationsOverride = updatedNotifs)
                emitSuccessSound()
                _snackbarMessage.value = "Test natijasi saqlandi!"
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Natijani saqlashda xatolik"
            }
        }
    }

    fun scanOmrBitmap(
        bitmap: Bitmap,
        questionCount: Int,
        optionCount: Int = 4,
        hasOpenSection: Boolean = false
    ) {
        viewModelScope.launch {
            _omrScannedBitmap.value = bitmap
            val res = withContext(Dispatchers.Default) {
                OmrProcessor.processBitmap(
                    bitmap = bitmap,
                    questionCount = questionCount,
                    optionCount = optionCount,
                    hasOpenSection = hasOpenSection
                )
            }
            _omrScanResult.value = res
            _snackbarMessage.value = res.previewSummaryUz
        }
    }

    fun createQuickOmrTestAndSubmit(
        title: String,
        subject: String,
        groupId: String,
        questions: List<TestQuestion>,
        student: StudentRecord,
        attemptKey: String,
        answers: List<String>,
        uncertainQuestions: List<Int>
    ) {
        val data = requireOnlineAndData() ?: return
        if (!data.isAdmin && data.myTeacherRecord?.canManageTests == false) {
            _snackbarMessage.value = "Test yaratish huquqi administrator tomonidan cheklangan."
            return
        }
        if (title.isBlank() || questions.isEmpty()) {
            _snackbarMessage.value = "Kalit nomi va kamida 1 ta savol kerak."
            return
        }
        viewModelScope.launch {
            val savedTestRes = repository.saveTest(
                center = data.center,
                title = title,
                subject = subject.ifBlank { "Umumiy" },
                groupId = groupId,
                durationMinutes = 45,
                questions = questions,
                actingTeacherUid = if (!data.isAdmin) currentUserId else ""
            )
            val savedTest = savedTestRes.getOrElse { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Tezkor OMR testni saqlashda xatolik"
                return@launch
            }
            submitTestAttempt(
                attemptKey = attemptKey,
                test = savedTest,
                student = student,
                mode = TestMode.QOGOZ_OMR,
                answers = answers,
                uncertainQuestions = uncertainQuestions
            )
        }
    }

    fun recordPayment(
        studentAnalytics: StudentAnalytics,
        monthKey: String,
        paidAmount: Double,
        paymentType: PaymentType,
        note: String
    ) {
        val data = requireOnlineAndData() ?: return
        if (!data.isAdmin && data.myTeacherRecord?.canManagePayments == false) {
            _snackbarMessage.value = "To'lov qabul qilish huquqi administrator tomonidan cheklangan."
            return
        }
        if (paidAmount <= 0.0) {
            _snackbarMessage.value = "To'lov summasi 0 dan katta bo'lishi kerak."
            return
        }
        viewModelScope.launch {
            repository.recordPayment(
                center = data.center,
                student = studentAnalytics.student,
                monthKey = monthKey,
                paidAmount = paidAmount,
                alreadyPaidThisMonth = studentAnalytics.currentMonthPaid,
                paymentDate = todayDate(),
                paymentType = paymentType,
                note = note
            ).onSuccess {
                val remaining = (studentAnalytics.currentMonthDue - (studentAnalytics.currentMonthPaid + paidAmount)).coerceAtLeast(0.0)
                val syntheticPayment = PaymentRecord(
                    id = UUID.randomUUID().toString().take(12),
                    studentId = studentAnalytics.student.id,
                    studentName = studentAnalytics.student.fullName,
                    monthKey = monthKey,
                    monthlyFee = studentAnalytics.student.monthlyFee,
                    paidAmount = paidAmount,
                    debtAmount = remaining,
                    paymentDate = todayDate(),
                    paymentType = paymentType.name,
                    note = note
                )
                val updatedPayments = data.payments + syntheticPayment
                val nType = if (remaining > 0.0) NotificationType.QARZDORLIK else NotificationType.TOLOV_MUDDAT
                val (nTitle, nMsg) = NotificationFormatter.formatPayment(
                    studentName = studentAnalytics.student.fullName,
                    monthKey = monthKey,
                    paidAmount = paidAmount.toLong(),
                    remainingDebt = remaining.toLong(),
                    isReminder = false
                )
                sendAndRecordNotification(
                    data.center,
                    studentAnalytics.student.id,
                    studentAnalytics.student.fullName,
                    nType,
                    nTitle,
                    nMsg
                )
                val updatedNotifs = data.notifications + NotificationRecord(
                    studentId = studentAnalytics.student.id,
                    studentName = studentAnalytics.student.fullName,
                    type = nType.name,
                    title = nTitle,
                    message = nMsg,
                    createdAtEpoch = System.currentTimeMillis() / 1000L
                )
                syncStudentPortalSnapshot(data, studentAnalytics.student, paymentsOverride = updatedPayments, notificationsOverride = updatedNotifs)
                emitSuccessSound()
                _snackbarMessage.value = "To'lov qayd etildi."
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "To'lovni saqlashda xatolik"
            }
        }
    }

    fun triggerDebtReminders() {
        val data = requireOnlineAndData() ?: return
        if (!data.isAdmin && data.myTeacherRecord?.canManagePayments == false) {
            _snackbarMessage.value = "To'lov eslatmalari faqat administrator yoki moliya huquqiga ega ustozlar uchun."
            return
        }
        val debtors = data.studentAnalytics.filter { it.currentMonthDebt > 0.0 }
        if (debtors.isEmpty()) {
            _snackbarMessage.value = "Hozircha qarzdor o'quvchilar yo'q."
            return
        }
        viewModelScope.launch {
            debtors.take(10).forEach { item ->
                val (dTitle, dMsg) = NotificationFormatter.formatPayment(
                    studentName = item.student.fullName,
                    monthKey = currentMonthKey(),
                    paidAmount = item.currentMonthPaid.toLong(),
                    remainingDebt = item.currentMonthDebt.toLong(),
                    isReminder = true
                )
                sendAndRecordNotification(
                    data.center,
                    item.student.id,
                    item.student.fullName,
                    NotificationType.TOLOV_MUDDAT,
                    dTitle,
                    dMsg
                )
            }
            emitSuccessSound()
            _snackbarMessage.value = "${debtors.size} ta qarzdor o'quvchi uchun eslatma yaratildi."
        }
    }

    fun triggerSmartDailySummary() {
        val data = requireOnlineAndData() ?: return
        val today = todayDate()
        val todayAtt = data.attendance.filter { it.date == today }
        val absentCount = todayAtt.count { it.statusEnum() == AttendanceStatus.KELMADI }
        val lateCount = todayAtt.count { it.statusEnum() == AttendanceStatus.KECHIKDI }
        val pendingHwCount = data.homework.count { it.statusEnum() != HomeworkStatus.BAJARILDI }
        val debtors = data.studentAnalytics.filter { it.currentMonthDebt > 0.0 }
        val totalDebt = debtors.sumOf { it.currentMonthDebt }.toLong()
        val topStudent = data.studentAnalytics.firstOrNull()

        val (title, body) = NotificationFormatter.formatDailySummary(
            today = today,
            studentCount = data.students.size,
            absentCount = absentCount,
            lateCount = lateCount,
            pendingHwCount = pendingHwCount,
            debtorCount = debtors.size,
            totalDebt = totalDebt,
            topStudentName = topStudent?.student?.fullName,
            topRating = topStudent?.overallRatingScore
        )
        val summaryType = if (debtors.isNotEmpty()) NotificationType.TOLOV_MUDDAT else NotificationType.DAVOMAT

        viewModelScope.launch {
            sendAndRecordNotification(
                center = data.center,
                studentId = "",
                studentName = data.center.name,
                type = summaryType,
                title = title,
                message = body
            )
            emitSuccessSound()
            _snackbarMessage.value = "Kunlik aqlli xulosa yuborildi."
        }
    }

    private suspend fun sendAndRecordNotification(
        center: TutoringCenter,
        studentId: String,
        studentName: String,
        type: NotificationType,
        title: String,
        message: String
    ) {
        val tg = telegramConfig.value
        var sentTg = false
        if (tg.botToken.isNotBlank() && tg.chatId.isNotBlank()) {
            val tgRes = TelegramService.sendMessage(tg.botToken, tg.chatId, title, message)
            sentTg = tgRes.isSuccess
        }
        repository.createNotification(center, studentId, studentName, type, title, message, sentTg)
    }

    fun sendManualTelegramAlert(notification: NotificationRecord) {
        val data = requireOnlineAndData() ?: return
        val tg = telegramConfig.value
        viewModelScope.launch {
            TelegramService.sendMessage(tg.botToken, tg.chatId, notification.title, notification.message)
                .onSuccess {
                    _snackbarMessage.value = "Telegram orqali yuborildi."
                }
                .onFailure {
                    _snackbarMessage.value = it.localizedMessage ?: "Telegram sozlamalarini tekshiring."
                }
            repository.markNotificationRead(data.center, notification)
        }
    }

    fun markNotificationRead(notification: NotificationRecord) {
        val data = requireOnlineAndData() ?: return
        viewModelScope.launch {
            repository.markNotificationRead(data.center, notification)
        }
    }

    fun markAllNotificationsRead() {
        val data = requireOnlineAndData() ?: return
        val unread = data.notifications.filter { !it.read }
        if (unread.isEmpty()) return
        viewModelScope.launch {
            unread.forEach { repository.markNotificationRead(data.center, it) }
            _snackbarMessage.value = "Barcha xabarlar o'qilgan deb belgilandi."
        }
    }

    fun updateSettingsWeights(
        centerName: String,
        testW: Int,
        attW: Int,
        hwW: Int,
        parentPortal: Boolean
    ) {
        val data = requireOnlineAndData() ?: return
        if (!data.isAdmin) {
            _snackbarMessage.value = "Faqat administrator markaz sozlamalarini o'zgartira oladi."
            return
        }
        if (testW + attW + hwW != 100) {
            _snackbarMessage.value = "Foizlar yig'indisi 100% bo'lishi shart (hozir: ${testW + attW + hwW}%)."
            return
        }
        viewModelScope.launch {
            repository.updateCenterWeights(data.center, centerName, testW, attW, hwW, parentPortal)
                .onSuccess {
                    val updatedCenter = data.center.copy(
                        name = centerName.trim().ifBlank { data.center.name },
                        testWeight = testW.toLong(),
                        attendanceWeight = attW.toLong(),
                        homeworkWeight = hwW.toLong(),
                        parentPortalEnabled = parentPortal
                    )
                    data.students.forEach { stu ->
                        syncStudentPortalSnapshot(data.copy(center = updatedCenter), stu)
                    }
                    _snackbarMessage.value = "Baholash tizimi va kabinet sozlamalari saqlandi."
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Faqat administrator o'zgartira oladi." }
        }
    }

    fun dismissUpdatePrompt() {
        _availableUpdate.value = null
    }

    fun checkForUpdates(manual: Boolean = true, overrideGithubRepo: String = "") {
        val center = currentData()?.center ?: TutoringCenter()
        viewModelScope.launch {
            checkForUpdatesInternal(center, manual = manual, overrideGithubRepo = overrideGithubRepo)
        }
    }

    private suspend fun checkForUpdatesInternal(
        center: TutoringCenter,
        manual: Boolean,
        overrideGithubRepo: String = ""
    ) {
        val repoToCheck = overrideGithubRepo.trim().ifBlank { center.githubUpdateRepo.trim() }
        _isCheckingUpdate.value = true
        val renderResult = AppUpdateChecker.checkRenderLatestRelease(BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME)
        _isCheckingUpdate.value = false
        renderResult.onSuccess { info ->
            if (info.hasUpdate) {
                _availableUpdate.value = info
                if (manual) _snackbarMessage.value = "Yangi versiya topildi: " + info.latestVersionName
            } else if (manual) _snackbarMessage.value = "Sizda eng so'nggi versiya (v" + BuildConfig.VERSION_NAME + ") o'rnatilgan."
            return
        }
        val centerUpdate = AppUpdateChecker.resolveCenterUpdate(
            center = center,
            currentCode = BuildConfig.VERSION_CODE,
            currentName = BuildConfig.VERSION_NAME
        )
        if (centerUpdate != null) {
            _availableUpdate.value = centerUpdate
            if (manual) {
                _snackbarMessage.value = "Yangi versiya topildi: ${centerUpdate.latestVersionName}"
            }
            return
        }

        if (repoToCheck.isBlank()) {
            if (manual) {
                _snackbarMessage.value = "Sizda eng so'nggi versiya (v${BuildConfig.VERSION_NAME}) o'rnatilgan."
            }
            return
        }

        _isCheckingUpdate.value = true
        val res = AppUpdateChecker.checkGithubLatestRelease(
            repoInput = repoToCheck,
            currentCode = BuildConfig.VERSION_CODE,
            currentName = BuildConfig.VERSION_NAME
        )
        _isCheckingUpdate.value = false

        res.onSuccess { info ->
            if (info.hasUpdate) {
                _availableUpdate.value = info
                if (manual) {
                    _snackbarMessage.value = "GitHub'da yangi versiya topildi: ${info.latestVersionName}"
                }
            } else if (manual) {
                _snackbarMessage.value = info.releaseNotes.ifBlank {
                    "Sizda eng so'nggi versiya (v${BuildConfig.VERSION_NAME}) o'rnatilgan."
                }
            }
        }.onFailure { err ->
            if (manual) {
                _snackbarMessage.value = err.localizedMessage ?: "Yangilanishni tekshirib bo'lmadi."
            }
        }
    }

    fun saveUpdateConfig(
        latestVersionCode: Long,
        latestVersionName: String,
        downloadUrl: String,
        updateNotes: String,
        githubRepo: String
    ) {
        val data = requireOnlineAndData() ?: return
        if (!data.isAdmin) {
            _snackbarMessage.value = "Faqat administrator yangilanish sozlamalarini o'zgartira oladi."
            return
        }
        viewModelScope.launch {
            repository.updateCenterUpdateConfig(
                center = data.center,
                latestVersionCode = latestVersionCode,
                latestVersionName = latestVersionName,
                downloadUrl = downloadUrl,
                updateNotes = updateNotes,
                githubRepo = githubRepo
            ).onSuccess {
                _snackbarMessage.value = "Avto-yangilanish sozlamalari saqlandi."
                checkForUpdates(manual = false, overrideGithubRepo = githubRepo)
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Sozlamani saqlashda xatolik."
            }
        }
    }

    private suspend fun syncStudentPortalSnapshot(
        data: SessionData,
        student: StudentRecord,
        attemptsOverride: List<TestAttempt>? = null,
        attendanceOverride: List<AttendanceRecord>? = null,
        homeworkOverride: List<HomeworkRecord>? = null,
        paymentsOverride: List<PaymentRecord>? = null,
        notificationsOverride: List<NotificationRecord>? = null
    ): Result<Unit> {
        val attempts = attemptsOverride ?: data.attempts
        val attendance = attendanceOverride ?: data.attendance
        val homework = homeworkOverride ?: data.homework
        val payments = paymentsOverride ?: data.payments
        val notifications = notificationsOverride ?: data.notifications
        val raschByStudent = data.selectedRaschAnalysis?.persons?.associateBy { it.studentId }.orEmpty()
        val computedAnalytics = RaschEngine.computeStudentAnalytics(
            student = student,
            center = data.center,
            attempts = attempts,
            attendance = attendance,
            homework = homework,
            payments = payments,
            raschByStudent = raschByStudent,
            currentMonthKey = currentMonthKey()
        )
        val groupTeacher = data.groups.firstOrNull { it.id == student.groupId }?.teacherName.orEmpty()
            .ifBlank { data.profile.displayName }
        return repository.syncParentPortalSnapshot(
            center = data.center,
            student = student,
            analytics = computedAnalytics,
            teacherName = groupTeacher,
            attempts = attempts,
            attendance = attendance,
            homework = homework,
            payments = payments,
            notifications = notifications
        )
    }

    fun buildParentInviteText(student: StudentRecord, centerName: String): String {
        return buildString {
            appendLine("TA'LIM NAZORATI — Ota-ona va o'quvchi kabineti")
            appendLine("Markaz: $centerName")
            appendLine("O'quvchi: ${student.fullName}")
            appendLine("Guruh: ${student.groupName} (${student.subject})")
            appendLine()
            appendLine("Kabinetga kirish ma'lumotlari:")
            appendLine("Login: ${student.portalLogin}")
            appendLine("Kirish kodi: ${student.portalCode}")
            appendLine()
            append("Ilovaning kirish sahifasida \"Ota-ona kabineti\" tugmasini tanlab ushbu login va kirish kodi bilan natijalarni kuzatishingiz mumkin.")
        }
    }

    fun addTeacher(fullName: String, email: String, phone: String, subject: String, teacherUid: String) {
        val data = requireOnlineAndData() ?: return
        if (!data.isAdmin) {
            _snackbarMessage.value = "Faqat administrator o'qituvchi qo'sha oladi."
            return
        }
        if (fullName.isBlank()) {
            _snackbarMessage.value = "O'qituvchi ismi kiritilishi shart."
            return
        }
        viewModelScope.launch {
            repository.addTeacher(data.center, fullName, email, phone, subject.ifBlank { "Umumiy" }, teacherUid)
                .onSuccess { _snackbarMessage.value = "O'qituvchi qo'shildi." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "O'qituvchi qo'shishda xatolik." }
        }
    }

    fun saveManagedTeacher(
        existing: TeacherRecord?,
        fullName: String,
        phone: String,
        subject: String,
        salaryPercent: Double,
        canManageStudents: Boolean,
        canManageTests: Boolean,
        canManagePayments: Boolean,
        assignedGroupIds: List<String>,
        customLogin: String = "",
        customCode: String = ""
    ) {
        val data = requireOnlineAndData() ?: return
        if (!data.isAdmin) {
            _snackbarMessage.value = "Faqat administrator o'qituvchilarni boshqara oladi."
            return
        }
        if (fullName.isBlank()) {
            _snackbarMessage.value = "O'qituvchi ism-familiyasini kiriting."
            return
        }
        viewModelScope.launch {
            repository.createOrUpdateTeacherWithCredentials(
                center = data.center,
                existingTeacher = existing,
                fullName = fullName,
                phone = phone,
                subject = subject,
                salaryPercent = salaryPercent,
                canManageStudents = canManageStudents,
                canManageTests = canManageTests,
                canManagePayments = canManagePayments,
                assignedGroupIds = assignedGroupIds,
                allGroups = data.groups,
                allStudents = data.students,
                customLogin = customLogin,
                customCode = customCode
            ).onSuccess { saved ->
                _snackbarMessage.value = if (existing == null) {
                    "${saved.fullName} qo'shildi. Login: ${saved.portalLogin} • Kod: ${saved.portalCode}"
                } else {
                    "${saved.fullName} ma'lumotlari saqlandi."
                }
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "O'qituvchini saqlashda xatolik."
            }
        }
    }

    fun regenerateTeacherCode(teacher: TeacherRecord) {
        val data = requireOnlineAndData() ?: return
        if (!data.isAdmin) return
        viewModelScope.launch {
            repository.createOrUpdateTeacherWithCredentials(
                center = data.center,
                existingTeacher = teacher,
                fullName = teacher.fullName,
                phone = teacher.phone,
                subject = teacher.subject,
                salaryPercent = teacher.salaryPercent,
                canManageStudents = teacher.canManageStudents,
                canManageTests = teacher.canManageTests,
                canManagePayments = teacher.canManagePayments,
                assignedGroupIds = teacher.assignedGroupIds,
                allGroups = data.groups,
                allStudents = data.students,
                regenerateCode = true
            ).onSuccess { updated ->
                _snackbarMessage.value = "Yangi kod yaratildi: ${updated.portalCode}"
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Kodni yangilashda xatolik."
            }
        }
    }

    fun toggleTeacherActive(teacher: TeacherRecord, active: Boolean) {
        val data = requireOnlineAndData() ?: return
        if (!data.isAdmin) return
        viewModelScope.launch {
            repository.toggleTeacherActiveStatus(
                center = data.center,
                teacher = teacher,
                active = active,
                allGroups = data.groups,
                allStudents = data.students
            ).onSuccess {
                _snackbarMessage.value = if (active) {
                    "${teacher.fullName} faollashtirildi."
                } else {
                    "${teacher.fullName} kirishi bloklandi."
                }
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Holatni o'zgartirishda xatolik."
            }
        }
    }

    fun deleteManagedTeacher(teacher: TeacherRecord) {
        val data = requireOnlineAndData() ?: return
        if (!data.isAdmin) return
        viewModelScope.launch {
            repository.deleteTeacherAndRevokeInvite(data.center, teacher)
                .onSuccess { _snackbarMessage.value = "${teacher.fullName} o'chirildi va kodi bekor qilindi." }
                .onFailure { err -> _snackbarMessage.value = err.localizedMessage ?: "O'chirishda xatolik." }
        }
    }

    fun sendAdminBroadcast(title: String, message: String) {
        val data = requireOnlineAndData() ?: return
        if (!data.isAdmin) return
        if (title.isBlank() || message.isBlank()) {
            _snackbarMessage.value = "E'lon sarlavhasi va matnini kiriting."
            return
        }
        val formattedTitle = NotificationFormatter.decorateTitle(
            type = NotificationType.DAVOMAT,
            rawTitle = "📢 E'lon: ${title.trim()}",
            rawMessage = message.trim()
        )
        viewModelScope.launch {
            sendAndRecordNotification(
                center = data.center,
                studentId = "",
                studentName = data.center.name,
                type = NotificationType.DAVOMAT,
                title = formattedTitle,
                message = "📣 ${message.trim()}"
            )
            emitSuccessSound()
            _snackbarMessage.value = "Markaz bo'ylab e'lon yuborildi."
        }
    }

    fun sendTeacherPayrollNotification(kpi: TeacherKpiSummary) {
        val data = requireOnlineAndData() ?: return
        if (!data.isAdmin) return
        val monthKey = currentMonthKey()
        val (title, body) = NotificationFormatter.formatTeacherPayrollNotification(
            centerName = data.center.name,
            monthKey = monthKey,
            teacherName = kpi.teacher.fullName,
            salaryAmount = kpi.calculatedSalary.toLong(),
            revenueAmount = kpi.collectedRevenue.toLong(),
            sharePercent = kpi.teacher.salaryPercent.toInt()
        )
        viewModelScope.launch {
            sendAndRecordNotification(
                center = data.center,
                studentId = "",
                studentName = kpi.teacher.fullName,
                type = NotificationType.TOLOV_MUDDAT,
                title = title,
                message = body
            )
            emitSuccessSound()
            _snackbarMessage.value = "${kpi.teacher.fullName} uchun oylik bildirishnomasi yuborildi!"
        }
    }

    fun updateAdminCode(newCode: String) {
        val data = requireOnlineAndData() ?: return
        if (!data.isAdmin) {
            _snackbarMessage.value = "Faqat administrator kirish kodini o'zgartira oladi."
            return
        }
        viewModelScope.launch {
            repository.updateAdminAccessCode(data.center, newCode)
                .onSuccess { newHash ->
                    preferencesStore.saveAdminSession(data.center.id, newHash)
                    _snackbarMessage.value = "Admin kirish kodi yangilandi!"
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Admin kodini yangilashda xatolik."
                }
        }
    }

    fun buildTeacherInviteText(teacher: TeacherRecord, centerName: String): String {
        return buildString {
            appendLine("TA'LIM NAZORATI — O'qituvchi paneli kirishi")
            appendLine("Markaz: $centerName")
            appendLine("O'qituvchi: ${teacher.fullName} (${teacher.subject})")
            appendLine()
            appendLine("Tizimga kirish ma'lumotlari:")
            appendLine("Login: ${teacher.portalLogin}")
            appendLine("Kirish kodi: ${teacher.portalCode}")
            appendLine()
            append("Ilovaning kirish sahifasida \"O'qituvchi\" bo'limini tanlab ushbu login va kirish kodini kiriting — guruhlaringiz darhol ochiladi.")
        }
    }

    fun saveTelegramSettings(botToken: String, chatId: String) {
        viewModelScope.launch {
            preferencesStore.saveTelegramConfig(botToken, chatId)
            _snackbarMessage.value = "Telegram bot sozlamalari saqlandi."
        }
    }

    suspend fun generateOmrSheetPdfAsync(
        context: Context,
        test: AssessmentTest,
        includePreFilledKey: Boolean = false
    ): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                DocumentImportExportEngine.exportOmrAnswerSheetPdf(
                    context = context,
                    test = test,
                    includePreFilledKey = includePreFilledKey
                )
            }
        }

    suspend fun generateCustomOmrBlankPdfAsync(
        context: Context,
        config: OmrBlankSheetConfig
    ): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching { DocumentImportExportEngine.exportCustomOmrBlankPdf(context, config) }
        }

    suspend fun exportReportFileAsync(context: Context, kind: ReportKind, asExcel: Boolean): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val data = currentData()
                    ?: throw IllegalStateException("Hisobot uchun ma'lumotlar hali yuklanmagan.")
                val table = DocumentImportExportEngine.buildReportData(
                    kind = kind,
                    analyticsList = data.studentAnalytics,
                    students = data.students,
                    attendance = data.attendance,
                    homework = data.homework,
                    attempts = data.attempts,
                    payments = data.payments,
                    rasch = data.selectedRaschAnalysis,
                    monthKey = currentMonthKey()
                )
                if (asExcel) {
                    DocumentImportExportEngine.exportReportXlsx(context, table)
                } else {
                    DocumentImportExportEngine.exportReportPdf(context, table)
                }
            }
        }

    suspend fun exportJournalFileAsync(
        context: Context,
        asExcel: Boolean,
        groupName: String,
        monthKey: String,
        groupStudents: List<StudentRecord>
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val data = currentData()
                ?: throw IllegalStateException("Jurnal ma'lumotlari hali yuklanmagan.")
            val table = DocumentImportExportEngine.buildJournalReportData(
                groupName = groupName,
                monthKey = monthKey,
                students = groupStudents,
                analyticsList = data.studentAnalytics,
                attendance = data.attendance,
                homework = data.homework
            )
            if (asExcel) {
                DocumentImportExportEngine.exportReportXlsx(context, table)
            } else {
                DocumentImportExportEngine.exportReportPdf(context, table)
            }
        }
    }

    companion object {
        private const val TAG = "MainViewModel"

        fun todayDate(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        fun currentMonthKey(): String = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
        fun newAttemptKey(): String = "att_${UUID.randomUUID().toString().replace("-", "").take(16)}"

        fun shiftDateString(yyyyMmDd: String, deltaDays: Int): String {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val parsed = runCatching { fmt.parse(yyyyMmDd.trim()) }.getOrNull() ?: Date()
            val cal = Calendar.getInstance().apply {
                time = parsed
                add(Calendar.DAY_OF_MONTH, deltaDays)
            }
            return fmt.format(cal.time)
        }

        fun shiftMonthString(yyyyMm: String, deltaMonths: Int): String {
            val fmt = SimpleDateFormat("yyyy-MM", Locale.US)
            val parsed = runCatching { fmt.parse(yyyyMm.trim()) }.getOrNull() ?: Date()
            val cal = Calendar.getInstance().apply {
                time = parsed
                add(Calendar.MONTH, deltaMonths)
            }
            return fmt.format(cal.time)
        }

        fun isGroupScheduledOnCalendarDay(scheduleDays: String, calendarDayOfWeek: Int): Boolean {
            val clean = scheduleDays.lowercase().trim()
            if (clean.isBlank() || clean.contains("har kuni") || clean.contains("daily")) return true
            val tokens = when (calendarDayOfWeek) {
                Calendar.MONDAY -> listOf("du", "dush", "mon")
                Calendar.TUESDAY -> listOf("se", "sesh", "tue")
                Calendar.WEDNESDAY -> listOf("chor", "ch", "wed")
                Calendar.THURSDAY -> listOf("pay", "pa", "thu")
                Calendar.FRIDAY -> listOf("ju", "jum", "fri")
                Calendar.SATURDAY -> listOf("sha", "sh", "sat")
                Calendar.SUNDAY -> listOf("yak", "ya", "sun")
                else -> emptyList()
            }
            val splitParts = clean.split("-", ",", "/", " ", "|").filter { it.isNotBlank() }
            return splitParts.any { part ->
                tokens.any { tok -> part == tok || part.startsWith(tok) }
            }
        }

        fun buildPaymentReceiptText(
            centerName: String,
            payment: PaymentRecord
        ): String = buildString {
            appendLine("TA'LIM NAZORATI — To'lov kvitansiyasi")
            appendLine("Markaz: $centerName")
            appendLine("O'quvchi: ${payment.studentName}")
            appendLine("Oy: ${payment.monthKey} | Sana: ${payment.paymentDate}")
            appendLine("To'langan summa: ${payment.paidAmount.toLong()} so'm (${payment.typeEnum().labelUz})")
            appendLine("Qolgan qarzdorlik: ${payment.debtAmount.toLong()} so'm")
            if (payment.note.isNotBlank()) appendLine("Izoh: ${payment.note}")
        }

        fun buildStudentCertificateSummary(
            analytics: StudentAnalytics,
            centerName: String
        ): String = buildString {
            appendLine("TA'LIM NAZORATI — O'quvchi natijalar kartasi")
            appendLine("Markaz: $centerName")
            appendLine("O'quvchi: ${analytics.student.fullName} (${analytics.student.groupName})")
            appendLine("Umumiy reyting: ${String.format(Locale.US, "%.1f", analytics.overallRatingScore)} / 100")
            appendLine("Test o'rtacha: ${String.format(Locale.US, "%.1f%%", analytics.averageTestPercent)} | Daraja: ${analytics.raschLevelUz}")
            appendLine("Davomat: ${String.format(Locale.US, "%.0f%%", analytics.attendancePercent)} | Vazifa: ${String.format(Locale.US, "%.0f%%", analytics.homeworkCompletionPercent)}")
        }

        fun isDeviceOnline(context: Context): Boolean {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_RESTRICTED)
        }

        fun computeTeacherKpis(
            teachers: List<TeacherRecord>,
            groups: List<StudyGroup>,
            students: List<StudentRecord>,
            attempts: List<TestAttempt>,
            attendance: List<AttendanceRecord>,
            payments: List<PaymentRecord>,
            currentMonthKey: String
        ): List<TeacherKpiSummary> {
            return teachers.map { teacher ->
                val isClaimed = teacher.isClaimedByTeacher()
                val tGroups = groups.filter { grp ->
                    grp.assignedTeacherId == teacher.id ||
                        grp.id in teacher.assignedGroupIds ||
                        (isClaimed && grp.teacherUid == teacher.teacherUid)
                }
                val tGroupIds = tGroups.map { it.id }.toSet()
                val tStudents = students.filter { st ->
                    st.groupId in tGroupIds || (isClaimed && st.teacherUid == teacher.teacherUid)
                }
                val tStudentIds = tStudents.map { it.id }.toSet()
                val tAttempts = attempts.filter { it.studentId in tStudentIds }
                val tAttendance = attendance.filter { it.studentId in tStudentIds }
                val tPayments = payments.filter { it.studentId in tStudentIds && it.monthKey == currentMonthKey }

                val avgTest = if (tAttempts.isNotEmpty()) tAttempts.map { it.percentage }.average() else 0.0
                val attPct = if (tAttendance.isNotEmpty()) {
                    tAttendance.count {
                        it.statusEnum() == AttendanceStatus.KELDI || it.statusEnum() == AttendanceStatus.KECHIKDI
                    }.toDouble() * 100.0 / tAttendance.size.toDouble()
                } else 0.0

                val paidByStudent = tPayments.groupBy { it.studentId }
                    .mapValues { (_, list) -> list.sumOf { it.paidAmount } }
                val collectedRevenue = tPayments.sumOf { it.paidAmount }
                val debtAmount = tStudents.sumOf { st ->
                    val paid = paidByStudent[st.id] ?: 0.0
                    (st.netMonthlyFee() - paid).coerceAtLeast(0.0)
                }
                val salary = collectedRevenue * (teacher.salaryPercent.coerceIn(0.0, 100.0) / 100.0)

                TeacherKpiSummary(
                    teacher = teacher,
                    groupCount = tGroups.size,
                    studentCount = tStudents.size,
                    averageTestPercent = avgTest,
                    attendancePercent = attPct,
                    collectedRevenue = collectedRevenue,
                    debtAmount = debtAmount,
                    calculatedSalary = salary,
                    isClaimed = isClaimed
                )
            }
        }

        fun computeAdminFinanceSummary(
            students: List<StudentRecord>,
            payments: List<PaymentRecord>,
            teacherKpis: List<TeacherKpiSummary>,
            currentMonthKey: String
        ): AdminFinanceSummary {
            val expected = students.sumOf { it.netMonthlyFee() }
            val collected = payments.filter { it.monthKey == currentMonthKey }.sumOf { it.paidAmount }
            val paidByStu = payments.filter { it.monthKey == currentMonthKey }
                .groupBy { it.studentId }
                .mapValues { (_, list) -> list.sumOf { it.paidAmount } }
            val debt = students.sumOf { stu ->
                (stu.netMonthlyFee() - (paidByStu[stu.id] ?: 0.0)).coerceAtLeast(0.0)
            }
            val collectionRate = if (expected > 0.0) ((collected / expected) * 100.0).coerceIn(0.0, 999.0) else 0.0
            val salaries = teacherKpis.sumOf { it.calculatedSalary }
            val netProfit = collected - salaries
            return AdminFinanceSummary(
                totalExpectedRevenue = expected,
                totalCollectedRevenue = collected,
                totalDebtAmount = debt,
                collectionRatePercent = collectionRate,
                totalTeacherSalaries = salaries,
                netCenterProfit = netProfit
            )
        }

        fun buildTeacherPayrollText(
            centerName: String,
            monthKey: String,
            kpi: TeacherKpiSummary
        ): String = buildString {
            appendLine("TA'LIM NAZORATI — Ustoz oylik hisoboti ($monthKey)")
            appendLine("Markaz: $centerName")
            appendLine("Ustoz: ${kpi.teacher.fullName} (${kpi.teacher.subject})")
            appendLine("Guruhlar: ${kpi.groupCount} ta • O'quvchilar: ${kpi.studentCount} ta")
            appendLine("Yig'ilgan tushum: ${kpi.collectedRevenue.toLong()} so'm")
            appendLine("Ulush foizi: ${kpi.teacher.salaryPercent.toInt()}%")
            appendLine("Hisoblangan oylik: ${kpi.calculatedSalary.toLong()} so'm")
            appendLine("O'rtacha test: ${String.format(Locale.US, "%.1f%%", kpi.averageTestPercent)} • Davomat: ${String.format(Locale.US, "%.0f%%", kpi.attendancePercent)}")
        }

        fun computeGroupComparisonStats(
            groups: List<StudyGroup>,
            analytics: List<StudentAnalytics>
        ): List<GroupComparisonStat> {
            return groups.map { grp ->
                val stuStats = analytics.filter { it.student.groupId == grp.id }
                val avgTest = if (stuStats.isNotEmpty()) stuStats.map { it.averageTestPercent }.average() else 0.0
                val avgAtt = if (stuStats.isNotEmpty()) stuStats.map { it.attendancePercent }.average() else 0.0
                val avgRating = if (stuStats.isNotEmpty()) stuStats.map { it.overallRatingScore }.average() else 0.0
                GroupComparisonStat(
                    group = grp,
                    studentCount = stuStats.size,
                    averageTestPercent = avgTest,
                    attendancePercent = avgAtt,
                    averageRatingScore = avgRating
                )
            }.sortedByDescending { it.averageRatingScore }
        }

        fun buildGroupPortalRosterText(
            centerName: String,
            groupName: String,
            students: List<StudentRecord>
        ): String = buildString {
            appendLine("TA'LIM NAZORATI — Ota-ona kabineti kodlari")
            appendLine("Markaz: $centerName")
            appendLine("Guruh: $groupName (${students.size} nafar o'quvchi)")
            appendLine()
            students.sortedBy { it.fullName }.forEachIndexed { idx, st ->
                appendLine("${idx + 1}. ${st.fullName} | Login: ${st.portalLogin} | Kod: ${st.portalCode}")
            }
        }

        fun computeQuestionAccuracyStats(
            test: AssessmentTest,
            attempts: List<TestAttempt>
        ): List<QuestionAccuracyStat> {
            val testAttempts = attempts.filter { it.testId == test.id }
            val sortedQuestions = test.questions.sortedBy { it.index }
            return sortedQuestions.mapIndexed { idx, q ->
                val correctCount = testAttempts.count { attempt ->
                    q.isAnswerCorrect(attempt.answers.getOrNull(idx).orEmpty())
                }
                val pct = if (testAttempts.isNotEmpty()) {
                    (correctCount.toDouble() / testAttempts.size.toDouble()) * 100.0
                } else 0.0
                QuestionAccuracyStat(
                    questionIndex = q.index.toInt(),
                    questionText = q.text,
                    correctOption = q.correctOption.trim(),
                    attemptCount = testAttempts.size,
                    correctCount = correctCount,
                    accuracyPercent = pct
                )
            }
        }

        fun buildAbsentSmsText(
            centerName: String,
            studentName: String,
            date: String
        ): String =
            "Assalomu alaykum! $centerName: $studentName $date sanasidagi darsga kelmadi. Iltimos, sababini ma'lum qiling."

        fun buildParentAlertMessage(
            centerName: String,
            analytics: StudentAnalytics
        ): String = buildString {
            append("Assalomu alaykum! $centerName markazidan xabar: ${analytics.student.fullName}ning o'zlashtirishi ")
            append("${String.format(Locale.US, "%.1f", analytics.overallRatingScore)} ball, ")
            append("davomat ${String.format(Locale.US, "%.0f%%", analytics.attendancePercent)}. ")
            if (analytics.currentMonthDebt > 0.0) {
                append("Joriy oylik qarzdorlik: ${analytics.currentMonthDebt.toLong()} so'm. ")
            }
            append("Birgalikda nazoratni kuchaytiraylik.")
        }

        fun registerNetworkMonitor(context: Context, onChanged: (Boolean) -> Unit): () -> Unit {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return {}
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    val caps = cm.getNetworkCapabilities(network)
                    val online = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true ||
                        isDeviceOnline(context)
                    onChanged(online)
                }

                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                    val online = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                        networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_RESTRICTED)
                    onChanged(online || isDeviceOnline(context))
                }

                override fun onLost(network: Network) {
                    val active = cm.activeNetwork
                    val stillOnline = if (active != null && active != network) {
                        val caps = cm.getNetworkCapabilities(active)
                        caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
                    } else {
                        false
                    }
                    onChanged(stillOnline)
                }

                override fun onUnavailable() {
                    onChanged(false)
                }
            }
            cm.registerDefaultNetworkCallback(callback)
            return {
                try { cm.unregisterNetworkCallback(callback) } catch (_: Exception) {}
            }
        }
    }
}
