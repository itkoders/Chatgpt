package com.example.data.remote

import android.content.Context
import com.example.domain.model.AssessmentTest
import com.example.domain.model.AttendanceRecord
import com.example.domain.model.AttendanceStatus
import com.example.domain.model.HomeworkRecord
import com.example.domain.model.HomeworkStatus
import com.example.domain.model.NotificationRecord
import com.example.domain.model.NotificationType
import com.example.domain.model.ParentPortalSnapshot
import com.example.domain.model.PaymentRecord
import com.example.domain.model.PaymentType
import com.example.domain.model.PortalAvailableTest
import com.example.domain.model.PortalTestsBundle
import com.example.domain.model.QuestionType
import com.example.domain.model.StudentAnalytics
import com.example.domain.model.StudentRecord
import com.example.domain.model.StudyGroup
import com.example.domain.model.TeacherInvite
import com.example.domain.model.TeacherRecord
import com.example.domain.model.TestAttempt
import com.example.domain.model.TestMode
import com.example.domain.model.TestQuestion
import com.example.domain.model.TutoringCenter
import com.example.domain.model.UserProfile
import com.example.domain.model.UserRole
import com.example.domain.portal.PortalCredentialsGenerator
import com.example.domain.rasch.RaschEngine
import com.example.domain.update.AppUpdateChecker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class CenterCloudSnapshot(
    val center: TutoringCenter?,
    val teachers: List<TeacherRecord>,
    val groups: List<StudyGroup>,
    val students: List<StudentRecord>,
    val attendance: List<AttendanceRecord>,
    val homework: List<HomeworkRecord>,
    val tests: List<AssessmentTest>,
    val attempts: List<TestAttempt>,
    val payments: List<PaymentRecord>,
    val notifications: List<NotificationRecord>
)

class CenterRepository(
    private val neon: NeonSqlClient = NeonSqlClient()
) {
    private val refreshSignals = MutableSharedFlow<String>(extraBufferCapacity = 32)

    constructor(context: Context) : this(
        neon = NeonSqlClient()
    )

    private fun nowEpochSec(): Long = System.currentTimeMillis() / 1000L

    private fun notifyCenterUpdated(centerId: String) {
        if (centerId.isNotBlank()) {
            refreshSignals.tryEmit(centerId)
        }
    }

    fun triggerRefresh(centerId: String) = notifyCenterUpdated(centerId)

    fun observeCenterSnapshot(centerId: String): Flow<CenterCloudSnapshot> {
        if (centerId.isBlank()) {
            return flow {
                emit(
                    CenterCloudSnapshot(
                        center = null,
                        teachers = emptyList(),
                        groups = emptyList(),
                        students = emptyList(),
                        attendance = emptyList(),
                        homework = emptyList(),
                        tests = emptyList(),
                        attempts = emptyList(),
                        payments = emptyList(),
                        notifications = emptyList()
                    )
                )
            }
        }
        return flow {
            while (true) {
                try {
                    emit(fetchCenterSnapshot(centerId))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logNeonError(e, NeonOperationType.LIST, "centers/$centerId")
                    throw e
                }
                withTimeoutOrNull(POLL_INTERVAL_MS) {
                    refreshSignals.filter { it == centerId || it == REFRESH_ALL }.first()
                }
            }
        }.flowOn(Dispatchers.IO)
    }

    private suspend fun fetchCenterSnapshot(centerId: String): CenterCloudSnapshot = coroutineScope {
        neon.ensureSchema()
        val centerDef = async { fetchCenterById(centerId) }
        val teachersDef = async { fetchTeachers(centerId) }
        val groupsDef = async { fetchGroups(centerId) }
        val studentsDef = async { fetchStudents(centerId) }
        val attendanceDef = async { fetchAttendance(centerId) }
        val homeworkDef = async { fetchHomework(centerId) }
        val testsDef = async { fetchTests(centerId) }
        val attemptsDef = async { fetchTestAttempts(centerId) }
        val paymentsDef = async { fetchPayments(centerId) }
        val notificationsDef = async { fetchNotifications(centerId) }

        CenterCloudSnapshot(
            center = centerDef.await(),
            teachers = teachersDef.await(),
            groups = groupsDef.await(),
            students = studentsDef.await(),
            attendance = attendanceDef.await(),
            homework = homeworkDef.await(),
            tests = testsDef.await(),
            attempts = attemptsDef.await(),
            payments = paymentsDef.await(),
            notifications = notificationsDef.await()
        )
    }

    private suspend fun fetchCenterById(centerId: String): TutoringCenter? {
        val res = neon.query("SELECT * FROM centers WHERE id = \$1::text LIMIT 1", listOf(centerId))
        return res.rows.firstOrNull()?.toTutoringCenter()
    }

    private suspend fun fetchTeachers(centerId: String): List<TeacherRecord> {
        val res = neon.query("SELECT * FROM teachers WHERE center_id = \$1::text ORDER BY full_name ASC", listOf(centerId))
        return res.rows.map { it.toTeacherRecord() }
    }

    private suspend fun fetchGroups(centerId: String): List<StudyGroup> {
        val res = neon.query("SELECT * FROM study_groups WHERE center_id = \$1::text ORDER BY name ASC", listOf(centerId))
        return res.rows.map { it.toStudyGroup() }
    }

    private suspend fun fetchStudents(centerId: String): List<StudentRecord> {
        val res = neon.query("SELECT * FROM students WHERE center_id = \$1::text ORDER BY full_name ASC", listOf(centerId))
        return res.rows.map { it.toStudentRecord() }
    }

    private suspend fun fetchAttendance(centerId: String): List<AttendanceRecord> {
        val res = neon.query("SELECT * FROM attendance_records WHERE center_id = \$1::text ORDER BY date DESC", listOf(centerId))
        return res.rows.map { it.toAttendanceRecord() }
    }

    private suspend fun fetchHomework(centerId: String): List<HomeworkRecord> {
        val res = neon.query("SELECT * FROM homework_records WHERE center_id = \$1::text ORDER BY assigned_date DESC", listOf(centerId))
        return res.rows.map { it.toHomeworkRecord() }
    }

    private suspend fun fetchTests(centerId: String): List<AssessmentTest> {
        val res = neon.query("SELECT * FROM assessment_tests WHERE center_id = \$1::text ORDER BY created_at_epoch DESC", listOf(centerId))
        return res.rows.map { it.toAssessmentTest() }
    }

    private suspend fun fetchTestAttempts(centerId: String): List<TestAttempt> {
        val res = neon.query("SELECT * FROM test_attempts WHERE center_id = \$1::text ORDER BY submitted_at_epoch DESC", listOf(centerId))
        return res.rows.map { it.toTestAttempt() }
    }

    private suspend fun fetchPayments(centerId: String): List<PaymentRecord> {
        val res = neon.query("SELECT * FROM payment_records WHERE center_id = \$1::text ORDER BY payment_date DESC", listOf(centerId))
        return res.rows.map { it.toPaymentRecord() }
    }

    private suspend fun fetchNotifications(centerId: String): List<NotificationRecord> {
        val res = neon.query("SELECT * FROM notification_records WHERE center_id = \$1::text ORDER BY created_at_epoch DESC", listOf(centerId))
        return res.rows.map { it.toNotificationRecord() }
    }

    /**
     * Initializes the active session from Neon PostgreSQL using the stored centerId & role.
     */
    suspend fun ensureSessionInitialized(
        preferredCenterId: String?,
        role: String = UserRole.ADMIN.name,
        accessKey: String = ""
    ): Result<Pair<UserProfile, TutoringCenter>> {
        val cleanCenterId = preferredCenterId?.trim().orEmpty()
        if (cleanCenterId.isBlank()) {
            return Result.failure(IllegalStateException("Sessiya topilmadi. Qaytadan kirish kodini kiriting."))
        }
        return try {
            val center = fetchCenterById(cleanCenterId)
                ?: return Result.failure(IllegalStateException("Markaz topilmadi. Kirish sahifasidan qayta kiring."))

            if (role.equals(UserRole.TEACHER.name, ignoreCase = true)) {
                val teacherRes = neon.query(
                    "SELECT * FROM teachers WHERE center_id = \$1::text AND teacher_uid = \$2::text LIMIT 1",
                    listOf(cleanCenterId, accessKey)
                )
                val teacher = teacherRes.rows.firstOrNull()?.toTeacherRecord()
                if (teacher != null && !teacher.active) {
                    return Result.failure(
                        IllegalStateException("Sizning o'qituvchi hisobingiz administrator tomonidan vaqtincha bloklangan.")
                    )
                }
                val uid = accessKey.ifBlank { "claimed_teacher" }
                val profile = UserProfile(
                    id = uid,
                    userId = uid,
                    email = teacher?.email.orEmpty(),
                    displayName = teacher?.fullName?.ifBlank { "O'qituvchi" } ?: "O'qituvchi",
                    role = UserRole.TEACHER.name,
                    centerId = center.id,
                    subject = teacher?.subject?.ifBlank { "Umumiy" } ?: "Umumiy",
                    active = true
                )
                Result.success(profile to center)
            } else {
                val adminUid = center.ownerUid.ifBlank { "admin_${center.id}" }
                val profile = UserProfile(
                    id = adminUid,
                    userId = adminUid,
                    email = "",
                    displayName = "Administrator",
                    role = UserRole.ADMIN.name,
                    centerId = center.id,
                    subject = "Boshqaruv",
                    active = true
                )
                Result.success(profile to center)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logNeonError(e, NeonOperationType.GET, "centers/$cleanCenterId")
            Result.failure(e)
        }
    }

    fun observeCenter(centerId: String, viewerUid: String): Flow<TutoringCenter?> =
        observeCenterSnapshot(centerId).map { it.center }

    fun observeTeachers(centerId: String, uid: String): Flow<List<TeacherRecord>> =
        observeCenterSnapshot(centerId).map { it.teachers }

    fun observeGroups(centerId: String, uid: String): Flow<List<StudyGroup>> =
        observeCenterSnapshot(centerId).map { it.groups }

    fun observeStudents(centerId: String, uid: String): Flow<List<StudentRecord>> =
        observeCenterSnapshot(centerId).map { it.students }

    fun observeAttendance(centerId: String, uid: String): Flow<List<AttendanceRecord>> =
        observeCenterSnapshot(centerId).map { it.attendance }

    fun observeHomework(centerId: String, uid: String): Flow<List<HomeworkRecord>> =
        observeCenterSnapshot(centerId).map { it.homework }

    fun observeTests(centerId: String, uid: String): Flow<List<AssessmentTest>> =
        observeCenterSnapshot(centerId).map { it.tests }

    fun observeTestAttempts(centerId: String, uid: String): Flow<List<TestAttempt>> =
        observeCenterSnapshot(centerId).map { it.attempts }

    fun observePayments(centerId: String, uid: String): Flow<List<PaymentRecord>> =
        observeCenterSnapshot(centerId).map { it.payments }

    fun observeNotifications(centerId: String, uid: String): Flow<List<NotificationRecord>> =
        observeCenterSnapshot(centerId).map { it.notifications }

    // --- AUTHENTICATION (CODE-ONLY + NEON) ---

    suspend fun verifyOrCreateAdminAccess(
        codeInput: String,
        createNewCenterName: String? = null
    ): Result<Pair<String, String>> {
        val cleanCode = PortalCredentialsGenerator.normalizeAdminCode(codeInput)
        if (!PortalCredentialsGenerator.isValidAdminCode(cleanCode)) {
            return Result.failure(IllegalArgumentException("Admin kodi kamida 4 ta belgidan iborat bo'lishi kerak."))
        }
        val adminKey = PortalCredentialsGenerator.computeAdminKey(cleanCode)
        return try {
            val portalRes = neon.query(
                "SELECT * FROM admin_portals WHERE admin_key = \$1::text LIMIT 1",
                listOf(adminKey)
            )
            val portalRow = portalRes.rows.firstOrNull()
            if (portalRow != null) {
                if (!portalRow.colBool("active", true)) {
                    return Result.failure(IllegalStateException("Bu Admin kodi o'chirib qo'yilgan."))
                }
                val centerId = portalRow.colStr("center_id")
                val center = fetchCenterById(centerId)
                if (center == null) {
                    return Result.failure(IllegalStateException("Ushbu kodga biriktirilgan markaz topilmadi."))
                }
                return Result.success(center.id to adminKey)
            }

            val requestedName = createNewCenterName?.trim()?.take(120).orEmpty()
            if (requestedName.isBlank()) {
                return Result.failure(
                    IllegalArgumentException("Bunday Admin kodi topilmadi. Agar birinchi marta markaz ochayotgan bo'lsangiz, 'Yangi markaz ochish' bo'limidan markaz nomini yozing.")
                )
            }

            val centerId = "ctr_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val ownerUid = "admin_$centerId"
            val now = nowEpochSec()
            val membersJson = JSONArray(listOf(ownerUid)).toString()

            neon.query(
                """
                INSERT INTO centers (
                    id, owner_uid, name, member_uids, admin_uids, admin_code_hash, last_admin_key,
                    test_weight, attendance_weight, homework_weight, parent_portal_enabled,
                    version, created_at_epoch, updated_at_epoch
                ) VALUES (
                    \$1::text, \$2::text, \$3::text, \$4::jsonb, \$5::jsonb, \$6::text, \$7::text,
                    50, 25, 25, TRUE, 1, \$8::bigint, \$8::bigint
                )
                """.trimIndent(),
                listOf(centerId, ownerUid, requestedName, membersJson, membersJson, adminKey, adminKey, now)
            )

            neon.query(
                """
                INSERT INTO admin_portals (
                    admin_key, center_id, center_name, owner_uid, active, version, created_at_epoch, updated_at_epoch
                ) VALUES (
                    \$1::text, \$2::text, \$3::text, \$4::text, TRUE, 1, \$5::bigint, \$5::bigint
                )
                ON CONFLICT (admin_key) DO UPDATE SET
                    center_id = EXCLUDED.center_id,
                    center_name = EXCLUDED.center_name,
                    owner_uid = EXCLUDED.owner_uid,
                    active = TRUE,
                    updated_at_epoch = EXCLUDED.updated_at_epoch
                """.trimIndent(),
                listOf(adminKey, centerId, requestedName, ownerUid, now)
            )

            Result.success(centerId to adminKey)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logNeonError(e, NeonOperationType.WRITE, "admin_portals/$adminKey")
            Result.failure(e)
        }
    }

    suspend fun updateAdminAccessCode(center: TutoringCenter, newCodeInput: String): Result<String> {
        val cleanCode = PortalCredentialsGenerator.normalizeAdminCode(newCodeInput)
        if (!PortalCredentialsGenerator.isValidAdminCode(cleanCode)) {
            return Result.failure(IllegalArgumentException("Yangi Admin kodi kamida 4 ta belgidan iborat bo'lishi kerak."))
        }
        val newKey = PortalCredentialsGenerator.computeAdminKey(cleanCode)
        val now = nowEpochSec()
        return try {
            neon.query(
                """
                INSERT INTO admin_portals (
                    admin_key, center_id, center_name, owner_uid, active, version, created_at_epoch, updated_at_epoch
                ) VALUES (
                    \$1::text, \$2::text, \$3::text, \$4::text, TRUE, 1, \$5::bigint, \$5::bigint
                )
                ON CONFLICT (admin_key) DO UPDATE SET
                    center_id = EXCLUDED.center_id,
                    center_name = EXCLUDED.center_name,
                    active = TRUE,
                    version = admin_portals.version + 1,
                    updated_at_epoch = EXCLUDED.updated_at_epoch
                """.trimIndent(),
                listOf(newKey, center.id, center.name.take(120), center.ownerUid, now)
            )

            neon.query(
                """
                UPDATE centers
                SET admin_code_hash = \$1::text,
                    last_admin_key = \$1::text,
                    version = version + 1,
                    updated_at_epoch = \$2::bigint
                WHERE id = \$3::text
                """.trimIndent(),
                listOf(newKey, now, center.id)
            )

            if (center.adminCodeHash.matches(Regex("^[a-f0-9]{64}$")) && center.adminCodeHash != newKey) {
                try {
                    neon.query("DELETE FROM admin_portals WHERE admin_key = \$1::text", listOf(center.adminCodeHash))
                } catch (_: Exception) {
                }
            }
            notifyCenterUpdated(center.id)
            Result.success(newKey)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logNeonError(e, NeonOperationType.WRITE, "admin_portals/$newKey")
            Result.failure(e)
        }
    }

    suspend fun verifyAndClaimTeacherInvite(loginInput: String, codeInput: String): Result<TeacherInvite> {
        val cleanLogin = PortalCredentialsGenerator.normalizeLogin(loginInput)
        val cleanCode = PortalCredentialsGenerator.normalizeCode(codeInput)
        if (cleanLogin.isBlank() || cleanCode.isBlank()) {
            return Result.failure(IllegalArgumentException("Login va kirish kodini to'liq kiriting."))
        }
        val inviteKey = PortalCredentialsGenerator.computePortalKey(cleanLogin, cleanCode)
        return try {
            val res = neon.query("SELECT * FROM teachers WHERE invite_key = \$1::text LIMIT 1", listOf(inviteKey))
            val row = res.rows.firstOrNull()
                ?: return Result.failure(IllegalArgumentException("Login yoki kirish kodi noto'g'ri. Markaz administratoridan tekshiring."))
            val teacher = row.toTeacherRecord()
            val centerId = row.colStr("center_id")
            if (!teacher.active) {
                return Result.failure(IllegalStateException("Ushbu kirish kodi administrator tomonidan bloklangan."))
            }
            val claimedUid = teacher.teacherUid.takeIf { teacher.isClaimedByTeacher() } ?: "claimed_${teacher.id}"
            val now = nowEpochSec()
            if (teacher.teacherUid != claimedUid) {
                val members = (teacher.memberUids + claimedUid).distinct()
                neon.query(
                    """
                    UPDATE teachers
                    SET teacher_uid = \$1::text,
                        member_uids = \$2::jsonb,
                        version = version + 1,
                        updated_at_epoch = \$3::bigint
                    WHERE id = \$4::text
                    """.trimIndent(),
                    listOf(claimedUid, JSONArray(members).toString(), now, teacher.id)
                )
            }

            if (teacher.assignedGroupIds.isNotEmpty()) {
                val idsJson = JSONArray(teacher.assignedGroupIds).toString()
                try {
                    neon.query(
                        """
                        UPDATE study_groups
                        SET teacher_uid = \$1::text,
                            updated_at_epoch = \$2::bigint
                        WHERE center_id = \$3::text
                          AND (assigned_teacher_id = \$4::text OR id = ANY(SELECT jsonb_array_elements_text(\$5::jsonb)))
                        """.trimIndent(),
                        listOf(claimedUid, now, centerId, teacher.id, idsJson)
                    )
                } catch (_: Exception) {
                }
            }

            val center = fetchCenterById(centerId)
            notifyCenterUpdated(centerId)
            Result.success(
                TeacherInvite(
                    id = inviteKey,
                    ownerUid = teacher.ownerUid,
                    teacherUid = claimedUid,
                    memberUids = teacher.memberUids,
                    centerId = centerId,
                    centerName = center?.name.orEmpty(),
                    teacherRecordId = teacher.id,
                    fullName = teacher.fullName,
                    phone = teacher.phone,
                    subject = teacher.subject,
                    portalLogin = teacher.portalLogin,
                    active = teacher.active,
                    claimedUid = claimedUid,
                    claimedEmail = teacher.email,
                    canManageStudents = teacher.canManageStudents,
                    canManageTests = teacher.canManageTests,
                    canManagePayments = teacher.canManagePayments,
                    salaryPercent = teacher.salaryPercent,
                    version = teacher.version
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logNeonError(e, NeonOperationType.GET, "teachers/invite")
            Result.failure(e)
        }
    }

    // --- MUTATIONS ---

    suspend fun updateCenterWeights(
        center: TutoringCenter,
        name: String,
        testWeight: Int,
        attendanceWeight: Int,
        homeworkWeight: Int,
        parentPortalEnabled: Boolean
    ): Result<Unit> {
        return try {
            require(testWeight + attendanceWeight + homeworkWeight == 100) {
                "Baholash foizlari yig'indisi 100% bo'lishi shart."
            }
            neon.query(
                """
                UPDATE centers
                SET name = \$1::text,
                    test_weight = \$2::bigint,
                    attendance_weight = \$3::bigint,
                    homework_weight = \$4::bigint,
                    parent_portal_enabled = \$5::boolean,
                    version = version + 1,
                    updated_at_epoch = \$6::bigint
                WHERE id = \$7::text
                """.trimIndent(),
                listOf(
                    name.trim().take(120),
                    testWeight.toLong(),
                    attendanceWeight.toLong(),
                    homeworkWeight.toLong(),
                    parentPortalEnabled,
                    nowEpochSec(),
                    center.id
                )
            )
            notifyCenterUpdated(center.id)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logNeonError(e, NeonOperationType.UPDATE, "centers/${center.id}")
            Result.failure(e)
        }
    }

    suspend fun updateCenterUpdateConfig(
        center: TutoringCenter,
        latestVersionCode: Long,
        latestVersionName: String,
        downloadUrl: String,
        updateNotes: String,
        githubRepo: String
    ): Result<Unit> {
        return try {
            val cleanUrl = downloadUrl.trim().take(300)
            require(cleanUrl.isEmpty() || AppUpdateChecker.isSafeHttpsUrl(cleanUrl)) {
                "Yuklab olish havolasi https:// bilan boshlanishi shart."
            }
            val normalizedRepo = if (githubRepo.isBlank()) {
                ""
            } else {
                AppUpdateChecker.normalizeGithubRepo(githubRepo).also {
                    require(it.isNotBlank()) {
                        "GitHub ombori formati noto'g'ri (masalan: username/talim-nazorati)."
                    }
                }
            }
            val safeCode = latestVersionCode.coerceIn(0L, 1_000_000L)
            neon.query(
                """
                UPDATE centers
                SET latest_app_version_code = \$1::bigint,
                    latest_app_version_name = \$2::text,
                    update_download_url = \$3::text,
                    update_notes = \$4::text,
                    github_update_repo = \$5::text,
                    version = version + 1,
                    updated_at_epoch = \$6::bigint
                WHERE id = \$7::text
                """.trimIndent(),
                listOf(
                    safeCode,
                    latestVersionName.trim().take(32),
                    cleanUrl,
                    updateNotes.trim().take(500),
                    normalizedRepo.take(120),
                    nowEpochSec(),
                    center.id
                )
            )
            notifyCenterUpdated(center.id)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logNeonError(e, NeonOperationType.UPDATE, "centers/${center.id}")
            Result.failure(e)
        }
    }

    private fun mergedMembers(center: TutoringCenter, extraUid: String? = null): List<String> =
        (center.memberUids + center.ownerUid + center.adminUids + listOfNotNull(extraUid))
            .filter { it.isNotBlank() && !it.startsWith("pending_") }
            .distinct()
            .take(50)

    suspend fun addTeacher(
        center: TutoringCenter,
        fullName: String,
        email: String,
        phone: String,
        subject: String,
        teacherUidInput: String
    ): Result<Unit> {
        return createOrUpdateTeacherWithCredentials(
            center = center,
            existingTeacher = null,
            fullName = fullName,
            phone = phone,
            subject = subject,
            salaryPercent = 40.0,
            canManageStudents = true,
            canManageTests = true,
            canManagePayments = false,
            assignedGroupIds = emptyList(),
            allGroups = emptyList(),
            allStudents = emptyList(),
            emailHint = email,
            explicitTeacherUid = teacherUidInput
        ).map { }
    }

    suspend fun createOrUpdateTeacherWithCredentials(
        center: TutoringCenter,
        existingTeacher: TeacherRecord?,
        fullName: String,
        phone: String,
        subject: String,
        salaryPercent: Double,
        canManageStudents: Boolean,
        canManageTests: Boolean,
        canManagePayments: Boolean,
        assignedGroupIds: List<String>,
        allGroups: List<StudyGroup>,
        allStudents: List<StudentRecord>,
        customLogin: String = "",
        customCode: String = "",
        regenerateCode: Boolean = false,
        emailHint: String = "",
        explicitTeacherUid: String = ""
    ): Result<TeacherRecord> {
        val cleanName = fullName.trim().take(120)
        val id = existingTeacher?.id?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString().replace("-", "").take(20)
        return try {
            val cleanSubject = subject.trim().ifBlank { "Umumiy" }.take(100)
            val cleanPhone = phone.trim().take(40)
            val cleanSalary = salaryPercent.coerceIn(0.0, 100.0)
            val cleanGroupIds = assignedGroupIds.distinct().take(50)

            val generated = PortalCredentialsGenerator.generateForTeacher(cleanName)
            val finalLogin = PortalCredentialsGenerator.normalizeLogin(customLogin)
                .ifBlank { existingTeacher?.portalLogin?.takeIf { it.isNotBlank() } ?: generated.login }
                .take(64)
            val finalCode = if (regenerateCode) {
                generated.code
            } else {
                PortalCredentialsGenerator.normalizeCode(customCode)
                    .ifBlank { existingTeacher?.portalCode?.takeIf { it.isNotBlank() } ?: generated.code }
            }.take(32)
            val finalInviteKey = PortalCredentialsGenerator.computePortalKey(finalLogin, finalCode)

            val resolvedTeacherUid = existingTeacher?.teacherUid?.takeIf { it.isNotBlank() }
                ?: explicitTeacherUid.trim().takeIf { it.isNotBlank() }
                ?: "claimed_$id"
            val isActive = existingTeacher?.active ?: true
            val resolvedEmail = existingTeacher?.email?.ifBlank { emailHint.trim() } ?: emailHint.trim().take(200)
            val resolvedMembers = mergedMembers(center, resolvedTeacherUid)
            val nextVersion = if (existingTeacher == null) 1L else existingTeacher.version + 1L
            val now = nowEpochSec()

            neon.query(
                """
                INSERT INTO teachers (
                    id, center_id, owner_uid, teacher_uid, member_uids, full_name, email, phone, subject,
                    active, portal_login, portal_code, invite_key, last_invite_key, assigned_group_ids,
                    can_manage_students, can_manage_tests, can_manage_payments, salary_percent,
                    version, created_at_epoch, updated_at_epoch
                ) VALUES (
                    \$1::text, \$2::text, \$3::text, \$4::text, \$5::jsonb, \$6::text, \$7::text, \$8::text, \$9::text,
                    \$10::boolean, \$11::text, \$12::text, \$13::text, '', \$14::jsonb,
                    \$15::boolean, \$16::boolean, \$17::boolean, \$18::double precision,
                    \$19::bigint, \$20::bigint, \$20::bigint
                )
                ON CONFLICT (id) DO UPDATE SET
                    member_uids = EXCLUDED.member_uids,
                    full_name = EXCLUDED.full_name,
                    phone = EXCLUDED.phone,
                    subject = EXCLUDED.subject,
                    portal_login = EXCLUDED.portal_login,
                    portal_code = EXCLUDED.portal_code,
                    invite_key = EXCLUDED.invite_key,
                    assigned_group_ids = EXCLUDED.assigned_group_ids,
                    can_manage_students = EXCLUDED.can_manage_students,
                    can_manage_tests = EXCLUDED.can_manage_tests,
                    can_manage_payments = EXCLUDED.can_manage_payments,
                    salary_percent = EXCLUDED.salary_percent,
                    version = EXCLUDED.version,
                    updated_at_epoch = EXCLUDED.updated_at_epoch
                """.trimIndent(),
                listOf(
                    id,
                    center.id,
                    center.ownerUid,
                    resolvedTeacherUid,
                    JSONArray(resolvedMembers).toString(),
                    cleanName,
                    resolvedEmail,
                    cleanPhone,
                    cleanSubject,
                    isActive,
                    finalLogin,
                    finalCode,
                    finalInviteKey,
                    JSONArray(cleanGroupIds).toString(),
                    canManageStudents,
                    canManageTests,
                    canManagePayments,
                    cleanSalary,
                    nextVersion,
                    now
                )
            )

            allGroups.forEach { grp ->
                if (grp.id in cleanGroupIds) {
                    if (grp.assignedTeacherId != id || grp.teacherName != cleanName || grp.teacherUid != resolvedTeacherUid) {
                        try {
                            neon.query(
                                """
                                UPDATE study_groups
                                SET assigned_teacher_id = \$1::text,
                                    teacher_name = \$2::text,
                                    teacher_uid = \$3::text,
                                    version = version + 1,
                                    updated_at_epoch = \$4::bigint
                                WHERE id = \$5::text
                                """.trimIndent(),
                                listOf(id, cleanName, resolvedTeacherUid, now, grp.id)
                            )
                        } catch (_: Exception) {
                        }
                    }
                    allStudents.filter { it.groupId == grp.id }.forEach { st ->
                        if (st.teacherUid != resolvedTeacherUid) {
                            try {
                                neon.query(
                                    """
                                    UPDATE students
                                    SET teacher_uid = \$1::text,
                                        version = version + 1,
                                        updated_at_epoch = \$2::bigint
                                    WHERE id = \$3::text
                                    """.trimIndent(),
                                    listOf(resolvedTeacherUid, now, st.id)
                                )
                            } catch (_: Exception) {
                            }
                        }
                    }
                } else if (grp.assignedTeacherId == id) {
                    try {
                        neon.query(
                            """
                            UPDATE study_groups
                            SET assigned_teacher_id = '',
                                version = version + 1,
                                updated_at_epoch = \$1::bigint
                            WHERE id = \$2::text
                            """.trimIndent(),
                            listOf(now, grp.id)
                        )
                    } catch (_: Exception) {
                    }
                }
            }

            notifyCenterUpdated(center.id)
            Result.success(
                TeacherRecord(
                    id = id,
                    ownerUid = center.ownerUid,
                    teacherUid = resolvedTeacherUid,
                    memberUids = resolvedMembers,
                    fullName = cleanName,
                    email = resolvedEmail,
                    phone = cleanPhone,
                    subject = cleanSubject,
                    active = isActive,
                    portalLogin = finalLogin,
                    portalCode = finalCode,
                    inviteKey = finalInviteKey,
                    assignedGroupIds = cleanGroupIds,
                    canManageStudents = canManageStudents,
                    canManageTests = canManageTests,
                    canManagePayments = canManagePayments,
                    salaryPercent = cleanSalary,
                    version = nextVersion
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logNeonError(e, NeonOperationType.WRITE, "teachers/$id")
            Result.failure(e)
        }
    }

    suspend fun toggleTeacherActiveStatus(
        center: TutoringCenter,
        teacher: TeacherRecord,
        active: Boolean,
        allGroups: List<StudyGroup>,
        allStudents: List<StudentRecord>
    ): Result<Unit> {
        return try {
            neon.query(
                """
                UPDATE teachers
                SET active = \$1::boolean,
                    version = version + 1,
                    updated_at_epoch = \$2::bigint
                WHERE id = \$3::text
                """.trimIndent(),
                listOf(active, nowEpochSec(), teacher.id)
            )
            notifyCenterUpdated(center.id)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logNeonError(e, NeonOperationType.UPDATE, "teachers/${teacher.id}")
            Result.failure(e)
        }
    }

    suspend fun deleteTeacherAndRevokeInvite(
        center: TutoringCenter,
        teacher: TeacherRecord
    ): Result<Unit> {
        return try {
            neon.query("DELETE FROM teachers WHERE id = \$1::text", listOf(teacher.id))
            notifyCenterUpdated(center.id)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logNeonError(e, NeonOperationType.DELETE, "teachers/${teacher.id}")
            Result.failure(e)
        }
    }

    suspend fun syncTeacherMembershipToAssignedDocs(
        center: TutoringCenter,
        teacher: TeacherRecord,
        groups: List<StudyGroup>,
        students: List<StudentRecord>
    ) {
        if (!teacher.isClaimedByTeacher() || !teacher.active) return
        val uid = teacher.teacherUid
        val now = nowEpochSec()
        val assignedGroups = groups.filter {
            it.assignedTeacherId == teacher.id || it.id in teacher.assignedGroupIds
        }
        assignedGroups.forEach { grp ->
            if (grp.teacherUid != uid) {
                try {
                    neon.query(
                        "UPDATE study_groups SET teacher_uid = \$1::text, updated_at_epoch = \$2::bigint WHERE id = \$3::text",
                        listOf(uid, now, grp.id)
                    )
                } catch (_: Exception) {
                }
            }
            students.filter { it.groupId == grp.id }.forEach { st ->
                if (st.teacherUid != uid) {
                    try {
                        neon.query(
                            "UPDATE students SET teacher_uid = \$1::text, updated_at_epoch = \$2::bigint WHERE id = \$3::text",
                            listOf(uid, now, st.id)
                        )
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }

    suspend fun addOrUpdateGroup(
        center: TutoringCenter,
        existingGroup: StudyGroup?,
        name: String,
        subject: String,
        teacherName: String,
        scheduleDays: String,
        lessonTime: String,
        assignedTeacher: TeacherRecord? = null,
        actingTeacherUid: String = ""
    ): Result<Unit> {
        val id = existingGroup?.id?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString().replace("-", "").take(20)
        return try {
            val resolvedTeacherId = assignedTeacher?.id ?: existingGroup?.assignedTeacherId.orEmpty()
            val resolvedTeacherName = assignedTeacher?.fullName ?: teacherName.trim().take(120)
            val resolvedTeacherUid = when {
                assignedTeacher != null && assignedTeacher.isClaimedByTeacher() -> assignedTeacher.teacherUid
                actingTeacherUid.isNotBlank() -> actingTeacherUid
                existingGroup != null && existingGroup.teacherUid.isNotBlank() -> existingGroup.teacherUid
                else -> center.ownerUid.ifBlank { "admin_${center.id}" }
            }
            val resolvedMembers = mergedMembers(center, resolvedTeacherUid)
            val now = nowEpochSec()
            val nextVersion = if (existingGroup == null) 1L else existingGroup.version + 1L

            neon.query(
                """
                INSERT INTO study_groups (
                    id, center_id, owner_uid, teacher_uid, member_uids, name, subject,
                    teacher_name, schedule_days, lesson_time, assigned_teacher_id,
                    version, created_at_epoch, updated_at_epoch
                ) VALUES (
                    \$1::text, \$2::text, \$3::text, \$4::text, \$5::jsonb, \$6::text, \$7::text,
                    \$8::text, \$9::text, \$10::text, \$11::text,
                    \$12::bigint, \$13::bigint, \$13::bigint
                )
                ON CONFLICT (id) DO UPDATE SET
                    teacher_uid = EXCLUDED.teacher_uid,
                    member_uids = EXCLUDED.member_uids,
                    name = EXCLUDED.name,
                    subject = EXCLUDED.subject,
                    teacher_name = EXCLUDED.teacher_name,
                    schedule_days = EXCLUDED.schedule_days,
                    lesson_time = EXCLUDED.lesson_time,
                    assigned_teacher_id = EXCLUDED.assigned_teacher_id,
                    version = EXCLUDED.version,
                    updated_at_epoch = EXCLUDED.updated_at_epoch
                """.trimIndent(),
                listOf(
                    id,
                    center.id,
                    center.ownerUid,
                    resolvedTeacherUid,
                    JSONArray(resolvedMembers).toString(),
                    name.trim().take(100),
                    subject.trim().take(100),
                    resolvedTeacherName,
                    scheduleDays.trim().take(100),
                    lessonTime.trim().take(50),
                    resolvedTeacherId,
                    nextVersion,
                    now
                )
            )
            notifyCenterUpdated(center.id)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logNeonError(e, NeonOperationType.WRITE, "study_groups/$id")
            Result.failure(e)
        }
    }

    suspend fun deleteGroup(center: TutoringCenter, groupId: String): Result<Unit> {
        return try {
            val now = nowEpochSec()
            neon.query(
                "UPDATE students SET group_id = '', group_name = 'Guruhsiz', updated_at_epoch = \$1::bigint WHERE center_id = \$2::text AND group_id = \$3::text",
                listOf(now, center.id, groupId)
            )
            neon.query(
                "DELETE FROM study_groups WHERE id = \$1::text AND center_id = \$2::text",
                listOf(groupId, center.id)
            )
            notifyCenterUpdated(center.id)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logNeonError(e, NeonOperationType.DELETE, "study_groups/$groupId")
            Result.failure(e)
        }
    }

    suspend fun transferStudentToGroup(
        center: TutoringCenter,
        student: StudentRecord,
        targetGroup: StudyGroup
    ): Result<StudentRecord> {
        return try {
            val now = nowEpochSec()
            val resolvedTeacherUid = targetGroup.teacherUid.takeIf {
                it.isNotBlank() && !it.startsWith("pending_")
            } ?: center.ownerUid.ifBlank { "admin_${center.id}" }
            val resolvedMembers = mergedMembers(center, resolvedTeacherUid)
            val resolvedSubject = targetGroup.subject.trim().ifBlank { student.subject.ifBlank { "Umumiy" } }
            val nextVersion = student.version + 1L

            neon.query(
                """
                UPDATE students SET
                    group_id = \$1::text,
                    group_name = \$2::text,
                    subject = \$3::text,
                    teacher_uid = \$4::text,
                    member_uids = \$5::jsonb,
                    version = \$6::bigint,
                    updated_at_epoch = \$7::bigint
                WHERE id = \$8::text AND center_id = \$9::text
                """.trimIndent(),
                listOf(
                    targetGroup.id,
                    targetGroup.name,
                    resolvedSubject,
                    resolvedTeacherUid,
                    JSONArray(resolvedMembers).toString(),
                    nextVersion,
                    now,
                    student.id,
                    center.id
                )
            )
            notifyCenterUpdated(center.id)
            Result.success(
                student.copy(
                    groupId = targetGroup.id,
                    groupName = targetGroup.name,
                    subject = resolvedSubject,
                    teacherUid = resolvedTeacherUid,
                    memberUids = resolvedMembers,
                    version = nextVersion,
                    updatedAtEpoch = now
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logNeonError(e, NeonOperationType.WRITE, "students/${student.id}")
            Result.failure(e)
        }
    }

    suspend fun addOrUpdateStudent(
        center: TutoringCenter,
        existingStudent: StudentRecord?,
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
    ): Result<StudentRecord> {
        val id = existingStudent?.id?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString().replace("-", "").take(20)
        return try {
            val resolvedGroupId = group?.id.orEmpty()
            val resolvedGroupName = group?.name ?: existingStudent?.groupName.orEmpty().ifBlank { "Guruhsiz" }
            val resolvedSubject = subject.trim().ifBlank { group?.subject.orEmpty().ifBlank { "Umumiy" } }
            val resolvedTeacherUid = group?.teacherUid?.takeIf {
                it.isNotBlank() && !it.startsWith("pending_")
            } ?: center.ownerUid.ifBlank { "admin_${center.id}" }
            val resolvedMembers = mergedMembers(center, resolvedTeacherUid)

            val generated = PortalCredentialsGenerator.generateForStudent(fullName)
            val finalLogin = PortalCredentialsGenerator.normalizeLogin(portalLogin)
                .ifBlank { existingStudent?.portalLogin?.takeIf { it.isNotBlank() } ?: generated.login }
                .take(64)
            val finalCode = PortalCredentialsGenerator.normalizeCode(portalCode)
                .ifBlank { existingStudent?.portalCode?.takeIf { it.isNotBlank() } ?: generated.code }
                .take(32)
            val finalPortalKey = PortalCredentialsGenerator.computePortalKey(finalLogin, finalCode)
            val savedVersion = if (existingStudent == null) 1L else existingStudent.version + 1L
            val now = nowEpochSec()

            neon.query(
                """
                INSERT INTO students (
                    id, center_id, owner_uid, teacher_uid, member_uids, full_name, phone, parent_phone,
                    group_id, group_name, subject, enrolled_date, monthly_fee, discount_percent,
                    portal_login, portal_code, portal_key, version, created_at_epoch, updated_at_epoch
                ) VALUES (
                    \$1::text, \$2::text, \$3::text, \$4::text, \$5::jsonb, \$6::text, \$7::text, \$8::text,
                    \$9::text, \$10::text, \$11::text, \$12::text, \$13::double precision, \$14::double precision,
                    \$15::text, \$16::text, \$17::text, \$18::bigint, \$19::bigint, \$19::bigint
                )
                ON CONFLICT (id) DO UPDATE SET
                    teacher_uid = EXCLUDED.teacher_uid,
                    member_uids = EXCLUDED.member_uids,
                    full_name = EXCLUDED.full_name,
                    phone = EXCLUDED.phone,
                    parent_phone = EXCLUDED.parent_phone,
                    group_id = EXCLUDED.group_id,
                    group_name = EXCLUDED.group_name,
                    subject = EXCLUDED.subject,
                    enrolled_date = EXCLUDED.enrolled_date,
                    monthly_fee = EXCLUDED.monthly_fee,
                    discount_percent = EXCLUDED.discount_percent,
                    portal_login = EXCLUDED.portal_login,
                    portal_code = EXCLUDED.portal_code,
                    portal_key = EXCLUDED.portal_key,
                    version = EXCLUDED.version,
                    updated_at_epoch = EXCLUDED.updated_at_epoch
                """.trimIndent(),
                listOf(
                    id,
                    center.id,
                    center.ownerUid,
                    resolvedTeacherUid,
                    JSONArray(resolvedMembers).toString(),
                    fullName.trim().take(120),
                    phone.trim().take(40),
                    parentPhone.trim().take(40),
                    resolvedGroupId,
                    resolvedGroupName,
                    resolvedSubject.take(100),
                    enrolledDate.trim().take(32),
                    monthlyFee.coerceAtLeast(0.0),
                    discountPercent.coerceIn(0.0, 100.0),
                    finalLogin,
                    finalCode,
                    finalPortalKey,
                    savedVersion,
                    now
                )
            )

            val oldKey = existingStudent?.portalKey.orEmpty()
            if (oldKey.isNotBlank() && oldKey != finalPortalKey && oldKey.matches(Regex("^[a-f0-9]{64}$"))) {
                try {
                    neon.query("DELETE FROM parent_portals WHERE portal_key = \$1::text", listOf(oldKey))
                } catch (_: Exception) {
                }
            }

            notifyCenterUpdated(center.id)
            Result.success(
                StudentRecord(
                    id = id,
                    ownerUid = existingStudent?.ownerUid?.ifBlank { center.ownerUid } ?: center.ownerUid,
                    teacherUid = resolvedTeacherUid,
                    memberUids = resolvedMembers,
                    fullName = fullName.trim().take(120),
                    phone = phone.trim().take(40),
                    parentPhone = parentPhone.trim().take(40),
                    groupId = resolvedGroupId,
                    groupName = resolvedGroupName,
                    subject = resolvedSubject.take(100),
                    enrolledDate = enrolledDate.trim().take(32),
                    monthlyFee = monthlyFee.coerceAtLeast(0.0),
                    discountPercent = discountPercent.coerceIn(0.0, 100.0),
                    portalLogin = finalLogin,
                    portalCode = finalCode,
                    portalKey = finalPortalKey,
                    version = savedVersion
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logNeonError(e, NeonOperationType.WRITE, "students/$id")
            Result.failure(e)
        }
    }

    suspend fun deleteStudent(center: TutoringCenter, studentId: String, portalKey: String = ""): Result<Unit> {
        return try {
            neon.query("DELETE FROM students WHERE id = \$1::text AND center_id = \$2::text", listOf(studentId, center.id))
            if (portalKey.isNotBlank() && portalKey.matches(Regex("^[a-f0-9]{64}$"))) {
                try {
                    neon.query("DELETE FROM parent_portals WHERE portal_key = \$1::text", listOf(portalKey))
                } catch (_: Exception) {
                }
            }
            notifyCenterUpdated(center.id)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logNeonError(e, NeonOperationType.DELETE, "students/$studentId")
            Result.failure(e)
        }
    }

    suspend fun syncParentPortalSnapshot(
        center: TutoringCenter,
        student: StudentRecord,
        analytics: StudentAnalytics,
        teacherName: String,
        attempts: List<TestAttempt>,
        attendance: List<AttendanceRecord>,
        homework: List<HomeworkRecord>,
        payments: List<PaymentRecord>,
        notifications: List<NotificationRecord>
    ): Result<Unit> {
        val portalKey = student.portalKey.takeIf { it.matches(Regex("^[a-f0-9]{64}$")) }
            ?: run {
                if (student.portalLogin.isBlank() || student.portalCode.isBlank()) {
                    return Result.success(Unit)
                }
                PortalCredentialsGenerator.computePortalKey(student.portalLogin, student.portalCode)
            }
        return try {
            val stuAttempts = attempts.filter { it.studentId == student.id }.sortedByDescending { it.submittedAtEpoch }
            val stuAttendance = attendance.filter { it.studentId == student.id }.sortedByDescending { it.date }
            val stuHomework = homework.filter { it.studentId == student.id }.sortedByDescending { it.assignedDate }
            val stuPayments = payments.filter { it.studentId == student.id }.sortedByDescending { it.paymentDate }
            val stuAlerts = notifications
                .filter { it.studentId == student.id || it.studentId.isBlank() }
                .sortedByDescending { it.createdAtEpoch }

            val scoresHistory = stuAttempts.sortedBy { it.submittedAtEpoch }
                .takeLast(30)
                .map { it.percentage.coerceIn(0.0, 100.0) }

            val testsJson = JSONArray(
                stuAttempts.take(12).map { a ->
                    JSONObject().apply {
                        put("title", a.testTitle)
                        put("mode", a.modeEnum().labelUz)
                        put("correct", a.correctCount)
                        put("total", a.correctCount + a.wrongCount)
                        put("pct", a.percentage)
                        put("theta", a.raschTheta)
                        put("wrong", a.wrongQuestions.joinToString(", "))
                        put("epoch", a.submittedAtEpoch)
                    }
                }
            ).toString().take(14800)

            val attJson = JSONArray(
                stuAttendance.take(15).map { att ->
                    JSONObject().apply {
                        put("date", att.date)
                        put("status", att.statusEnum().labelUz)
                        put("statusKey", att.status)
                        put("note", att.note)
                    }
                }
            ).toString().take(14800)

            val hwJson = JSONArray(
                stuHomework.take(12).map { hw ->
                    JSONObject().apply {
                        put("date", hw.assignedDate)
                        put("title", hw.title)
                        put("status", hw.statusEnum().labelUz)
                        put("statusKey", hw.completionStatus)
                        put("score", hw.readinessScore)
                        put("comment", hw.teacherComment)
                    }
                }
            ).toString().take(14800)

            val payJson = JSONArray(
                stuPayments.take(12).map { p ->
                    JSONObject().apply {
                        put("date", p.paymentDate)
                        put("month", p.monthKey)
                        put("amount", p.paidAmount)
                        put("debt", p.debtAmount)
                        put("type", p.typeEnum().labelUz)
                        put("note", p.note)
                    }
                }
            ).toString().take(14800)

            val alertJson = JSONArray(
                stuAlerts.take(10).map { n ->
                    JSONObject().apply {
                        put("type", n.typeEnum().labelUz)
                        put("title", n.title)
                        put("message", n.message)
                        put("epoch", n.createdAtEpoch)
                    }
                }
            ).toString().take(14800)

            val now = nowEpochSec()
            neon.query(
                """
                INSERT INTO parent_portals (
                    portal_key, center_id, center_name, student_id, student_name, group_name, subject,
                    teacher_name, enrolled_date, portal_login, parent_portal_enabled,
                    overall_rating_score, average_test_percent, attendance_percent, homework_completion_percent,
                    average_readiness_score, rasch_theta, has_rasch_theta, rasch_level_uz,
                    present_count, absent_count, late_count, excused_count,
                    current_month_due, current_month_paid, current_month_debt,
                    test_scores_history_json, recent_tests_json, recent_attendance_json,
                    recent_homework_json, recent_payments_json, recent_alerts_json,
                    version, created_at_epoch, updated_at_epoch
                ) VALUES (
                    \$1::text, \$2::text, \$3::text, \$4::text, \$5::text, \$6::text, \$7::text,
                    \$8::text, \$9::text, \$10::text, \$11::boolean,
                    \$12::double precision, \$13::double precision, \$14::double precision, \$15::double precision,
                    \$16::double precision, \$17::double precision, \$18::boolean, \$19::text,
                    \$20::bigint, \$21::bigint, \$22::bigint, \$23::bigint,
                    \$24::double precision, \$25::double precision, \$26::double precision,
                    \$27::jsonb, \$28::text, \$29::text,
                    \$30::text, \$31::text, \$32::text,
                    1, \$33::bigint, \$33::bigint
                )
                ON CONFLICT (portal_key) DO UPDATE SET
                    center_id = EXCLUDED.center_id,
                    center_name = EXCLUDED.center_name,
                    student_id = EXCLUDED.student_id,
                    student_name = EXCLUDED.student_name,
                    group_name = EXCLUDED.group_name,
                    subject = EXCLUDED.subject,
                    teacher_name = EXCLUDED.teacher_name,
                    enrolled_date = EXCLUDED.enrolled_date,
                    portal_login = EXCLUDED.portal_login,
                    parent_portal_enabled = EXCLUDED.parent_portal_enabled,
                    overall_rating_score = EXCLUDED.overall_rating_score,
                    average_test_percent = EXCLUDED.average_test_percent,
                    attendance_percent = EXCLUDED.attendance_percent,
                    homework_completion_percent = EXCLUDED.homework_completion_percent,
                    average_readiness_score = EXCLUDED.average_readiness_score,
                    rasch_theta = EXCLUDED.rasch_theta,
                    has_rasch_theta = EXCLUDED.has_rasch_theta,
                    rasch_level_uz = EXCLUDED.rasch_level_uz,
                    present_count = EXCLUDED.present_count,
                    absent_count = EXCLUDED.absent_count,
                    late_count = EXCLUDED.late_count,
                    excused_count = EXCLUDED.excused_count,
                    current_month_due = EXCLUDED.current_month_due,
                    current_month_paid = EXCLUDED.current_month_paid,
                    current_month_debt = EXCLUDED.current_month_debt,
                    test_scores_history_json = EXCLUDED.test_scores_history_json,
                    recent_tests_json = EXCLUDED.recent_tests_json,
                    recent_attendance_json = EXCLUDED.recent_attendance_json,
                    recent_homework_json = EXCLUDED.recent_homework_json,
                    recent_payments_json = EXCLUDED.recent_payments_json,
                    recent_alerts_json = EXCLUDED.recent_alerts_json,
                    version = parent_portals.version + 1,
                    updated_at_epoch = EXCLUDED.updated_at_epoch
                """.trimIndent(),
                listOf(
                    portalKey,
                    center.id,
                    center.name.trim().ifBlank { "Ta'lim Nazorati Markazi" }.take(120),
                    student.id,
                    student.fullName.trim().ifBlank { "O'quvchi" }.take(120),
                    student.groupName.trim().ifBlank { "Guruhsiz" }.take(100),
                    student.subject.trim().ifBlank { "Umumiy" }.take(100),
                    teacherName.trim().take(120),
                    student.enrolledDate.trim().take(32),
                    student.portalLogin.trim().ifBlank { "oquvchi" }.take(64),
                    center.parentPortalEnabled,
                    analytics.overallRatingScore.coerceIn(0.0, 100.0),
                    analytics.averageTestPercent.coerceIn(0.0, 100.0),
                    analytics.attendancePercent.coerceIn(0.0, 100.0),
                    analytics.homeworkCompletionPercent.coerceIn(0.0, 100.0),
                    analytics.averageReadinessScore.coerceIn(0.0, 100.0),
                    analytics.raschTheta ?: 0.0,
                    analytics.raschTheta != null,
                    analytics.raschLevelUz.take(80),
                    analytics.presentCount.toLong().coerceAtLeast(0L),
                    analytics.absentCount.toLong().coerceAtLeast(0L),
                    analytics.lateCount.toLong().coerceAtLeast(0L),
                    analytics.excusedCount.toLong().coerceAtLeast(0L),
                    analytics.currentMonthDue.coerceAtLeast(0.0),
                    analytics.currentMonthPaid.coerceAtLeast(0.0),
                    analytics.currentMonthDebt.coerceAtLeast(0.0),
                    JSONArray(scoresHistory).toString(),
                    testsJson,
                    attJson,
                    hwJson,
                    payJson,
                    alertJson,
                    now
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logNeonError(e, NeonOperationType.WRITE, "parent_portals/$portalKey")
            Result.failure(e)
        }
    }

    fun observeParentPortal(portalKey: String): Flow<ParentPortalSnapshot?> = flow {
        if (!portalKey.matches(Regex("^[a-f0-9]{64}$"))) {
            emit(null)
            return@flow
        }
        while (true) {
            try {
                val res = neon.query(
                    "SELECT * FROM parent_portals WHERE portal_key = \$1::text LIMIT 1",
                    listOf(portalKey)
                )
                emit(res.rows.firstOrNull()?.toParentPortalSnapshot())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logNeonError(e, NeonOperationType.GET, "parent_portals/$portalKey")
                throw e
            }
            withTimeoutOrNull(POLL_INTERVAL_MS) {
                refreshSignals.filter { it == portalKey || it == REFRESH_ALL }.first()
            }
        }
    }.flowOn(Dispatchers.IO)

    suspend fun verifyParentPortal(login: String, code: String): Result<Pair<String, ParentPortalSnapshot>> {
        val cleanLogin = PortalCredentialsGenerator.normalizeLogin(login)
        val cleanCode = PortalCredentialsGenerator.normalizeCode(code)
        if (cleanLogin.isBlank() || cleanCode.isBlank()) {
            return Result.failure(IllegalArgumentException("Login va kirish kodini kiriting."))
        }
        val portalKey = PortalCredentialsGenerator.computePortalKey(cleanLogin, cleanCode)
        return try {
            val res = neon.query(
                "SELECT * FROM parent_portals WHERE portal_key = \$1::text LIMIT 1",
                listOf(portalKey)
            )
            val existing = res.rows.firstOrNull()?.toParentPortalSnapshot()
            if (existing != null) {
                if (!existing.parentPortalEnabled) {
                    return Result.failure(IllegalStateException("Ushbu o'quv markazida ota-ona kabineti vaqtincha o'chirilgan."))
                }
                return Result.success(portalKey to existing)
            }

            // Fallback: check students table directly if portal snapshot hasn't synced yet
            val stRes = neon.query("SELECT * FROM students WHERE portal_key = \$1::text LIMIT 1", listOf(portalKey))
            val stRow = stRes.rows.firstOrNull()
                ?: return Result.failure(IllegalArgumentException("Login yoki kirish kodi noto'g'ri. O'qituvchingizdan tekshiring."))
            val student = stRow.toStudentRecord()
            val centerId = stRow.colStr("center_id")
            val center = fetchCenterById(centerId)
            if (center != null && !center.parentPortalEnabled) {
                return Result.failure(IllegalStateException("Ushbu o'quv markazida ota-ona kabineti vaqtincha o'chirilgan."))
            }
            val initialSnapshot = ParentPortalSnapshot(
                id = portalKey,
                centerId = centerId,
                centerName = center?.name ?: "Ta'lim Nazorati Markazi",
                studentId = student.id,
                studentName = student.fullName,
                groupName = student.groupName,
                subject = student.subject,
                enrolledDate = student.enrolledDate,
                portalLogin = student.portalLogin,
                parentPortalEnabled = center?.parentPortalEnabled ?: true
            )
            Result.success(portalKey to initialSnapshot)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logNeonError(e, NeonOperationType.GET, "parent_portals/$portalKey")
            Result.failure(e)
        }
    }

    suspend fun recordAttendance(
        center: TutoringCenter,
        student: StudentRecord,
        date: String,
        status: AttendanceStatus,
        note: String,
        existingRecord: AttendanceRecord?
    ): Result<Unit> {
        val docId = existingRecord?.id?.takeIf { it.isNotBlank() }
            ?: "${student.id}_${date.replace("-", "")}"
        return try {
            val monthKey = date.take(7)
            val now = nowEpochSec()
            val nextVersion = if (existingRecord == null) 1L else existingRecord.version + 1L
            val uid = center.ownerUid.ifBlank { "admin_${center.id}" }
            neon.query(
                """
                INSERT INTO attendance_records (
                    id, center_id, owner_uid, teacher_uid, member_uids, student_id, group_id,
                    date, month_key, status, note, version, created_at_epoch, updated_at_epoch
                ) VALUES (
                    \$1::text, \$2::text, \$3::text, \$4::text, \$5::jsonb, \$6::text, \$7::text,
                    \$8::text, \$9::text, \$10::text, \$11::text, \$12::bigint, \$13::bigint, \$13::bigint
                )
                ON CONFLICT (id) DO UPDATE SET
                    status = EXCLUDED.status,
                    note = EXCLUDED.note,
                    version = EXCLUDED.version,
                    updated_at_epoch = EXCLUDED.updated_at_epoch
                """.trimIndent(),
                listOf(
                    docId,
                    center.id,
                    center.ownerUid,
                    uid,
                    JSONArray(mergedMembers(center, uid)).toString(),
                    student.id,
                    student.groupId,
                    date,
                    monthKey,
                    status.name,
                    note.trim().take(300),
                    nextVersion,
                    now
                )
            )
            notifyCenterUpdated(center.id)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logNeonError(e, NeonOperationType.WRITE, "attendance_records/$docId")
            Result.failure(e)
        }
    }

    suspend fun saveHomework(
        center: TutoringCenter,
        student: StudentRecord,
        assignedDate: String,
        title: String,
        content: String,
        status: HomeworkStatus,
        readinessScore: Int,
        comment: String,
        existingId: String? = null,
        upsertByStudentDate: Boolean = false
    ): Result<Unit> {
        val id = when {
            !existingId.isNullOrBlank() -> existingId
            upsertByStudentDate -> "hw_${student.id}_${assignedDate.replace("-", "")}"
            else -> UUID.randomUUID().toString().replace("-", "").take(20)
        }
        return try {
            val now = nowEpochSec()
            val uid = center.ownerUid.ifBlank { "admin_${center.id}" }
            neon.query(
                """
                INSERT INTO homework_records (
                    id, center_id, owner_uid, teacher_uid, member_uids, student_id, group_id,
                    assigned_date, title, content, completion_status, readiness_score, teacher_comment,
                    version, created_at_epoch, updated_at_epoch
                ) VALUES (
                    \$1::text, \$2::text, \$3::text, \$4::text, \$5::jsonb, \$6::text, \$7::text,
                    \$8::text, \$9::text, \$10::text, \$11::text, \$12::bigint, \$13::text,
                    1, \$14::bigint, \$14::bigint
                )
                ON CONFLICT (id) DO UPDATE SET
                    title = EXCLUDED.title,
                    content = EXCLUDED.content,
                    completion_status = EXCLUDED.completion_status,
                    readiness_score = EXCLUDED.readiness_score,
                    teacher_comment = EXCLUDED.teacher_comment,
                    version = homework_records.version + 1,
                    updated_at_epoch = EXCLUDED.updated_at_epoch
                """.trimIndent(),
                listOf(
                    id,
                    center.id,
                    center.ownerUid,
                    uid,
                    JSONArray(mergedMembers(center, uid)).toString(),
                    student.id,
                    student.groupId,
                    assignedDate,
                    title.trim().take(150),
                    content.trim().take(1000),
                    status.name,
                    readinessScore.coerceIn(0, 100).toLong(),
                    comment.trim().take(500),
                    now
                )
            )
            notifyCenterUpdated(center.id)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logNeonError(e, NeonOperationType.CREATE, "homework_records/$id")
            Result.failure(e)
        }
    }

    suspend fun markGroupAttendanceBulk(
        center: TutoringCenter,
        students: List<StudentRecord>,
        date: String,
        status: AttendanceStatus,
        existingByStudent: Map<String, AttendanceRecord> = emptyMap(),
        note: String = ""
    ): Result<Int> {
        if (students.isEmpty()) return Result.success(0)
        return try {
            val monthKey = date.take(7)
            val now = nowEpochSec()
            val uid = center.ownerUid.ifBlank { "admin_${center.id}" }
            val membersJson = JSONArray(mergedMembers(center, uid)).toString()
            coroutineScope {
                students.chunked(8).forEach { batch ->
                    batch.map { stu ->
                        async {
                            val existing = existingByStudent[stu.id]
                            val docId = existing?.id?.takeIf { it.isNotBlank() }
                                ?: "${stu.id}_${date.replace("-", "")}"
                            val nextVer = (existing?.version ?: 0L) + 1L
                            neon.query(
                                """
                                INSERT INTO attendance_records (
                                    id, center_id, owner_uid, teacher_uid, member_uids, student_id, group_id,
                                    date, month_key, status, note, version, created_at_epoch, updated_at_epoch
                                ) VALUES (
                                    \$1::text, \$2::text, \$3::text, \$4::text, \$5::jsonb, \$6::text, \$7::text,
                                    \$8::text, \$9::text, \$10::text, \$11::text, \$12::bigint, \$13::bigint, \$13::bigint
                                )
                                ON CONFLICT (id) DO UPDATE SET
                                    status = EXCLUDED.status,
                                    note = EXCLUDED.note,
                                    version = EXCLUDED.version,
                                    updated_at_epoch = EXCLUDED.updated_at_epoch
                                """.trimIndent(),
                                listOf(
                                    docId,
                                    center.id,
                                    center.ownerUid,
                                    uid,
                                    membersJson,
                                    stu.id,
                                    stu.groupId,
                                    date,
                                    monthKey,
                                    status.name,
                                    note.trim().take(300),
                                    nextVer,
                                    now
                                )
                            )
                        }
                    }.awaitAll()
                }
            }
            notifyCenterUpdated(center.id)
            Result.success(students.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logNeonError(e, NeonOperationType.WRITE, "attendance_records/bulk_$date")
            Result.failure(e)
        }
    }

    suspend fun batchUpsertGroupHomework(
        center: TutoringCenter,
        students: List<StudentRecord>,
        assignedDate: String,
        title: String,
        status: HomeworkStatus,
        readinessScore: Int,
        comment: String
    ): Result<Int> {
        if (students.isEmpty()) return Result.success(0)
        return try {
            val now = nowEpochSec()
            val uid = center.ownerUid.ifBlank { "admin_${center.id}" }
            val membersJson = JSONArray(mergedMembers(center, uid)).toString()
            val safeDate = assignedDate.replace("-", "")
            coroutineScope {
                students.chunked(8).forEach { batch ->
                    batch.map { stu ->
                        async {
                            val docId = "hw_${stu.id}_$safeDate"
                            neon.query(
                                """
                                INSERT INTO homework_records (
                                    id, center_id, owner_uid, teacher_uid, member_uids, student_id, group_id,
                                    assigned_date, title, content, completion_status, readiness_score, teacher_comment,
                                    version, created_at_epoch, updated_at_epoch
                                ) VALUES (
                                    \$1::text, \$2::text, \$3::text, \$4::text, \$5::jsonb, \$6::text, \$7::text,
                                    \$8::text, \$9::text, '', \$10::text, \$11::bigint, \$12::text,
                                    1, \$13::bigint, \$13::bigint
                                )
                                ON CONFLICT (id) DO UPDATE SET
                                    title = EXCLUDED.title,
                                    completion_status = EXCLUDED.completion_status,
                                    readiness_score = EXCLUDED.readiness_score,
                                    teacher_comment = EXCLUDED.teacher_comment,
                                    version = homework_records.version + 1,
                                    updated_at_epoch = EXCLUDED.updated_at_epoch
                                """.trimIndent(),
                                listOf(
                                    docId,
                                    center.id,
                                    center.ownerUid,
                                    uid,
                                    membersJson,
                                    stu.id,
                                    stu.groupId,
                                    assignedDate,
                                    title.trim().take(150),
                                    status.name,
                                    readinessScore.coerceIn(0, 100).toLong(),
                                    comment.trim().take(500),
                                    now
                                )
                            )
                        }
                    }.awaitAll()
                }
            }
            notifyCenterUpdated(center.id)
            Result.success(students.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logNeonError(e, NeonOperationType.WRITE, "homework_records/bulk_$assignedDate")
            Result.failure(e)
        }
    }

    suspend fun saveTest(
        center: TutoringCenter,
        title: String,
        subject: String,
        groupId: String,
        durationMinutes: Int,
        questions: List<TestQuestion>,
        actingTeacherUid: String = ""
    ): Result<AssessmentTest> {
        val id = UUID.randomUUID().toString().replace("-", "").take(20)
        return try {
            val now = nowEpochSec()
            val uid = actingTeacherUid.ifBlank { center.ownerUid.ifBlank { "admin_${center.id}" } }
            val normalizedQuestions = questions.mapIndexed { idx, q ->
                val isOpen = q.typeEnum() == QuestionType.OCHIQ
                q.copy(
                    index = (idx + 1).toLong(),
                    text = q.text.trim(),
                    optionA = if (isOpen) "" else q.optionA.trim(),
                    optionB = if (isOpen) "" else q.optionB.trim(),
                    optionC = if (isOpen) "" else q.optionC.trim(),
                    optionD = if (isOpen) "" else q.optionD.trim(),
                    optionE = if (isOpen) "" else q.optionE.trim(),
                    correctOption = if (isOpen) q.correctOption.trim() else q.correctOption.trim().uppercase(),
                    anchorId = q.anchorId.trim(),
                    type = q.typeEnum().name
                )
            }
            val qJson = JSONArray(
                normalizedQuestions.map { q ->
                    JSONObject().apply {
                        put("index", q.index)
                        put("text", q.text)
                        put("optionA", q.optionA)
                        put("optionB", q.optionB)
                        put("optionC", q.optionC)
                        put("optionD", q.optionD)
                        put("optionE", q.optionE)
                        put("correctOption", q.correctOption)
                        put("anchorId", q.anchorId)
                        put("type", q.type)
                        put("points", q.points)
                    }
                }
            ).toString()
            val anchorCalibrated = normalizedQuestions.any { it.anchorId.isNotBlank() }
            val safeTitle = title.trim().take(160)
            val safeSubject = subject.trim().take(100)
            val safeDuration = durationMinutes.coerceIn(1, 360).toLong()
            val members = mergedMembers(center, uid)

            neon.query(
                """
                INSERT INTO assessment_tests (
                    id, center_id, owner_uid, teacher_uid, member_uids, title, subject, group_id,
                    duration_minutes, question_count, questions_json, anchor_calibrated,
                    version, created_at_epoch, updated_at_epoch
                ) VALUES (
                    \$1::text, \$2::text, \$3::text, \$4::text, \$5::jsonb, \$6::text, \$7::text, \$8::text,
                    \$9::bigint, \$10::bigint, \$11::jsonb, \$12::boolean,
                    1, \$13::bigint, \$13::bigint
                )
                """.trimIndent(),
                listOf(
                    id,
                    center.id,
                    center.ownerUid,
                    uid,
                    JSONArray(members).toString(),
                    safeTitle,
                    safeSubject,
                    groupId,
                    safeDuration,
                    normalizedQuestions.size.toLong(),
                    qJson,
                    anchorCalibrated,
                    now
                )
            )
            notifyCenterUpdated(center.id)
            Result.success(
                AssessmentTest(
                    id = id,
                    ownerUid = center.ownerUid,
                    teacherUid = uid,
                    memberUids = members,
                    title = safeTitle,
                    subject = safeSubject,
                    groupId = groupId,
                    durationMinutes = safeDuration,
                    questionCount = normalizedQuestions.size.toLong(),
                    questions = normalizedQuestions,
                    anchorCalibrated = anchorCalibrated,
                    version = 1L,
                    createdAtEpoch = now,
                    updatedAtEpoch = now
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logNeonError(e, NeonOperationType.CREATE, "assessment_tests/$id")
            Result.failure(e)
        }
    }

    suspend fun deleteTest(center: TutoringCenter, testId: String): Result<Unit> {
        return try {
            neon.query(
                "DELETE FROM test_attempts WHERE test_id = \$1::text AND center_id = \$2::text",
                listOf(testId, center.id)
            )
            neon.query(
                "DELETE FROM assessment_tests WHERE id = \$1::text AND center_id = \$2::text",
                listOf(testId, center.id)
            )
            notifyCenterUpdated(center.id)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logNeonError(e, NeonOperationType.DELETE, "assessment_tests/$testId")
            Result.failure(e)
        }
    }

    suspend fun submitTestAttempt(
        center: TutoringCenter,
        attemptKey: String,
        test: AssessmentTest,
        student: StudentRecord,
        mode: TestMode,
        answers: List<String>,
        uncertainQuestions: List<Int>,
        raschTheta: Double,
        raschSe: Double
    ): Result<TestAttempt> {
        val safeKey = attemptKey.replace(Regex("[^a-zA-Z0-9_-]"), "").ifBlank {
            UUID.randomUUID().toString().replace("-", "").take(24)
        }
        return try {
            val existingRes = neon.query("SELECT * FROM test_attempts WHERE id = \$1::text LIMIT 1", listOf(safeKey))
            val existingAttempt = existingRes.rows.firstOrNull()?.toTestAttempt()
            if (existingAttempt != null) {
                return Result.success(existingAttempt)
            }

            val sortedQuestions = test.questions.sortedBy { it.index }
            var correctCount = 0
            val wrongIndices = mutableListOf<Long>()
            sortedQuestions.forEachIndexed { idx, q ->
                val given = answers.getOrNull(idx).orEmpty()
                if (q.isAnswerCorrect(given)) {
                    correctCount++
                } else {
                    wrongIndices += q.index
                }
            }
            val total = sortedQuestions.size.coerceAtLeast(1)
            val wrongCount = total - correctCount
            val pct = (correctCount.toDouble() / total.toDouble()) * 100.0
            val nowEpoch = nowEpochSec()
            val uid = center.ownerUid.ifBlank { "admin_${center.id}" }

            neon.query(
                """
                INSERT INTO test_attempts (
                    id, center_id, owner_uid, teacher_uid, member_uids, attempt_key, test_id, test_title,
                    student_id, group_id, mode, answers_json, correct_count, wrong_count, percentage,
                    wrong_questions_json, uncertain_questions_json, rasch_theta, rasch_se,
                    submitted_at_epoch, version, created_at_epoch, updated_at_epoch
                ) VALUES (
                    \$1::text, \$2::text, \$3::text, \$4::text, \$5::jsonb, \$1::text, \$6::text, \$7::text,
                    \$8::text, \$9::text, \$10::text, \$11::jsonb, \$12::bigint, \$13::bigint, \$14::double precision,
                    \$15::jsonb, \$16::jsonb, \$17::double precision, \$18::double precision,
                    \$19::bigint, 1, \$19::bigint, \$19::bigint
                )
                """.trimIndent(),
                listOf(
                    safeKey,
                    center.id,
                    center.ownerUid,
                    uid,
                    JSONArray(mergedMembers(center, uid)).toString(),
                    test.id,
                    test.title,
                    student.id,
                    student.groupId,
                    mode.name,
                    JSONArray(answers).toString(),
                    correctCount.toLong(),
                    wrongCount.toLong(),
                    pct,
                    JSONArray(wrongIndices).toString(),
                    JSONArray(uncertainQuestions.map { it.toLong() }).toString(),
                    raschTheta,
                    raschSe,
                    nowEpoch
                )
            )
            notifyCenterUpdated(center.id)

            Result.success(
                TestAttempt(
                    id = safeKey,
                    ownerUid = center.ownerUid,
                    teacherUid = uid,
                    memberUids = center.memberUids,
                    attemptKey = safeKey,
                    testId = test.id,
                    testTitle = test.title,
                    studentId = student.id,
                    groupId = student.groupId,
                    mode = mode.name,
                    answers = answers,
                    correctCount = correctCount.toLong(),
                    wrongCount = wrongCount.toLong(),
                    percentage = pct,
                    wrongQuestions = wrongIndices,
                    uncertainQuestions = uncertainQuestions.map { it.toLong() },
                    raschTheta = raschTheta,
                    raschSe = raschSe,
                    submittedAtEpoch = nowEpoch
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logNeonError(e, NeonOperationType.CREATE, "test_attempts/$safeKey")
            Result.failure(e)
        }
    }

    suspend fun recordPayment(
        center: TutoringCenter,
        student: StudentRecord,
        monthKey: String,
        paidAmount: Double,
        alreadyPaidThisMonth: Double,
        paymentDate: String,
        paymentType: PaymentType,
        note: String
    ): Result<Unit> {
        val id = UUID.randomUUID().toString().replace("-", "").take(20)
        return try {
            val discountAmount = student.monthlyFee * (student.discountPercent.coerceIn(0.0, 100.0) / 100.0)
            val netFee = (student.monthlyFee - discountAmount).coerceAtLeast(0.0)
            val newDebt = (netFee - (alreadyPaidThisMonth + paidAmount)).coerceAtLeast(0.0)
            val now = nowEpochSec()
            val uid = center.ownerUid.ifBlank { "admin_${center.id}" }

            neon.query(
                """
                INSERT INTO payment_records (
                    id, center_id, owner_uid, teacher_uid, member_uids, student_id, student_name,
                    month_key, monthly_fee, discount_amount, paid_amount, debt_amount,
                    payment_date, payment_type, note, version, created_at_epoch, updated_at_epoch
                ) VALUES (
                    \$1::text, \$2::text, \$3::text, \$4::text, \$5::jsonb, \$6::text, \$7::text,
                    \$8::text, \$9::double precision, \$10::double precision, \$11::double precision, \$12::double precision,
                    \$13::text, \$14::text, \$15::text, 1, \$16::bigint, \$16::bigint
                )
                """.trimIndent(),
                listOf(
                    id,
                    center.id,
                    center.ownerUid,
                    uid,
                    JSONArray(mergedMembers(center, uid)).toString(),
                    student.id,
                    student.fullName,
                    monthKey,
                    student.monthlyFee,
                    discountAmount,
                    paidAmount.coerceAtLeast(0.0),
                    newDebt,
                    paymentDate,
                    paymentType.name,
                    note.trim().take(300),
                    now
                )
            )
            notifyCenterUpdated(center.id)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logNeonError(e, NeonOperationType.CREATE, "payment_records/$id")
            Result.failure(e)
        }
    }

    suspend fun createNotification(
        center: TutoringCenter,
        studentId: String,
        studentName: String,
        type: NotificationType,
        title: String,
        message: String,
        sentTelegram: Boolean
    ): Result<Unit> {
        val id = UUID.randomUUID().toString().replace("-", "").take(20)
        return try {
            val now = nowEpochSec()
            val uid = center.ownerUid.ifBlank { "admin_${center.id}" }
            neon.query(
                """
                INSERT INTO notification_records (
                    id, center_id, owner_uid, teacher_uid, member_uids, student_id, student_name,
                    type, title, message, read, sent_telegram, created_at_epoch, version, updated_at_epoch
                ) VALUES (
                    \$1::text, \$2::text, \$3::text, \$4::text, \$5::jsonb, \$6::text, \$7::text,
                    \$8::text, \$9::text, \$10::text, FALSE, \$11::boolean, \$12::bigint, 1, \$12::bigint
                )
                """.trimIndent(),
                listOf(
                    id,
                    center.id,
                    center.ownerUid,
                    uid,
                    JSONArray(mergedMembers(center, uid)).toString(),
                    studentId,
                    studentName.take(120),
                    type.name,
                    title.trim().take(160),
                    message.trim().take(800),
                    sentTelegram,
                    now
                )
            )
            notifyCenterUpdated(center.id)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logNeonError(e, NeonOperationType.CREATE, "notification_records/$id")
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(center: TutoringCenter, notification: NotificationRecord): Result<Unit> {
        return try {
            neon.query(
                """
                UPDATE notification_records
                SET read = TRUE,
                    version = version + 1,
                    updated_at_epoch = \$1::bigint
                WHERE id = \$2::text
                """.trimIndent(),
                listOf(nowEpochSec(), notification.id)
            )
            notifyCenterUpdated(center.id)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logNeonError(e, NeonOperationType.UPDATE, "notification_records/${notification.id}")
            Result.failure(e)
        }
    }

    suspend fun fetchParentPortalTests(
        centerId: String,
        studentId: String
    ): Result<PortalTestsBundle> {
        if (centerId.isBlank() || studentId.isBlank()) {
            return Result.success(PortalTestsBundle())
        }
        return try {
            coroutineScope {
                val studentDef = async {
                    neon.query("SELECT * FROM students WHERE id = \$1::text LIMIT 1", listOf(studentId))
                        .rows.firstOrNull()?.toStudentRecord()
                }
                val testsDef = async { fetchTests(centerId) }
                val attemptsDef = async {
                    neon.query(
                        "SELECT * FROM test_attempts WHERE center_id = \$1::text AND student_id = \$2::text ORDER BY submitted_at_epoch DESC",
                        listOf(centerId, studentId)
                    ).rows.map { it.toTestAttempt() }
                }

                val student = studentDef.await()
                val allTests = testsDef.await()
                val stuAttempts = attemptsDef.await()
                val eligible = filterPortalEligibleTests(allTests, student)
                val items = eligible.map { test ->
                    val latest = stuAttempts.firstOrNull { it.testId == test.id }
                    PortalAvailableTest(test = test, latestAttempt = latest)
                }
                Result.success(PortalTestsBundle(student = student, items = items))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logNeonError(e, NeonOperationType.LIST, "portal_tests/$centerId/$studentId")
            Result.failure(e)
        }
    }

    suspend fun submitParentPortalTestAttempt(
        portalKey: String,
        test: AssessmentTest,
        answers: List<String>,
        attemptKey: String
    ): Result<TestAttempt> {
        return try {
            val portalRow = neon.query(
                "SELECT * FROM parent_portals WHERE portal_key = \$1::text LIMIT 1",
                listOf(portalKey)
            ).rows.firstOrNull()?.toParentPortalSnapshot()

            val fallbackStudentRow = if (portalRow == null) {
                neon.query("SELECT * FROM students WHERE portal_key = \$1::text LIMIT 1", listOf(portalKey))
                    .rows.firstOrNull()
            } else null

            val resolvedCenterId = portalRow?.centerId
                ?: fallbackStudentRow?.colStr("center_id")
                ?: return Result.failure(IllegalStateException("Ota-ona kabineti topilmadi."))
            val resolvedStudentId = portalRow?.studentId
                ?: fallbackStudentRow?.colStr("id")
                ?: return Result.failure(IllegalStateException("O'quvchi topilmadi."))

            if (portalRow != null && !portalRow.parentPortalEnabled) {
                return Result.failure(IllegalStateException("Ushbu markazda ota-ona kabineti vaqtincha yopilgan."))
            }

            val center = fetchCenterById(resolvedCenterId)
                ?: return Result.failure(IllegalStateException("O'quv markaz topilmadi."))
            if (!center.parentPortalEnabled) {
                return Result.failure(IllegalStateException("Ushbu markazda ota-ona kabineti vaqtincha yopilgan."))
            }
            val student = fallbackStudentRow?.toStudentRecord()
                ?: neon.query("SELECT * FROM students WHERE id = \$1::text LIMIT 1", listOf(resolvedStudentId))
                    .rows.firstOrNull()?.toStudentRecord()
                ?: return Result.failure(IllegalStateException("O'quvchi ma'lumotlari topilmadi."))

            val sortedQuestions = test.questions.sortedBy { it.index }
            val correct = sortedQuestions.indices.count { idx ->
                val given = answers.getOrNull(idx).orEmpty()
                sortedQuestions[idx].isAnswerCorrect(given)
            }
            val (theta, se) = RaschEngine.estimateSingleAttemptTheta(correct, sortedQuestions.size)

            val attemptRes = submitTestAttempt(
                center = center,
                attemptKey = attemptKey,
                test = test,
                student = student,
                mode = TestMode.ONLAYN,
                answers = answers,
                uncertainQuestions = emptyList(),
                raschTheta = theta,
                raschSe = se
            )
            val attempt = attemptRes.getOrElse { return Result.failure(it) }

            val notifTitle = "Kabinetdan onlayn test: ${test.title}"
            val notifMsg = "${student.fullName} — ${attempt.correctCount}/${sortedQuestions.size} (${String.format(Locale.US, "%.1f%%", attempt.percentage)}), Rasch Theta: ${String.format(Locale.US, "%.2f", attempt.raschTheta)}"
            createNotification(
                center = center,
                studentId = student.id,
                studentName = student.fullName,
                type = NotificationType.TEST,
                title = notifTitle,
                message = notifMsg,
                sentTelegram = false
            )

            coroutineScope {
                val attemptsDef = async { fetchTestAttempts(center.id) }
                val attDef = async { fetchAttendance(center.id) }
                val hwDef = async { fetchHomework(center.id) }
                val payDef = async { fetchPayments(center.id) }
                val notifDef = async { fetchNotifications(center.id) }
                val groupsDef = async { fetchGroups(center.id) }
                val studentsDef = async { fetchStudents(center.id) }

                val allAttempts = attemptsDef.await()
                val allAtt = attDef.await()
                val allHw = hwDef.await()
                val allPay = payDef.await()
                val allNotifs = notifDef.await()
                val allGroups = groupsDef.await()
                val allStudents = studentsDef.await()

                val testAttempts = allAttempts.filter { it.testId == test.id }
                val raschResult = RaschEngine.analyzeTest(
                    test = test,
                    attempts = testAttempts,
                    studentsById = allStudents.associateBy { it.id },
                    externalAnchorDifficulties = RaschEngine.buildAnchorDictionary(
                        allTests = listOf(test),
                        allAttempts = allAttempts,
                        excludeTestId = test.id
                    )
                )
                val raschByStudent = raschResult.persons.associateBy { it.studentId }
                val monthKey = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
                val computedAnalytics = RaschEngine.computeStudentAnalytics(
                    student = student,
                    center = center,
                    attempts = allAttempts,
                    attendance = allAtt,
                    homework = allHw,
                    payments = allPay,
                    raschByStudent = raschByStudent,
                    currentMonthKey = monthKey
                )
                val teacherName = allGroups.firstOrNull { it.id == student.groupId }?.teacherName.orEmpty()
                syncParentPortalSnapshot(
                    center = center,
                    student = student,
                    analytics = computedAnalytics,
                    teacherName = teacherName,
                    attempts = allAttempts,
                    attendance = allAtt,
                    homework = allHw,
                    payments = allPay,
                    notifications = allNotifs
                )
            }

            refreshSignals.tryEmit(portalKey)
            notifyCenterUpdated(center.id)
            Result.success(attempt)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logNeonError(e, NeonOperationType.WRITE, "portal_submit/$portalKey")
            Result.failure(e)
        }
    }

    companion object {
        private const val POLL_INTERVAL_MS = 10_000L
        const val REFRESH_ALL = "__refresh_all__"

        fun filterPortalEligibleTests(
            allTests: List<AssessmentTest>,
            student: StudentRecord?
        ): List<AssessmentTest> {
            val nonEmptyTests = allTests.filter { it.questions.isNotEmpty() || it.questionCount > 0L }
            if (student == null) return nonEmptyTests
            return nonEmptyTests.filter { test ->
                test.groupId.isBlank() ||
                    test.groupId.equals("ALL", ignoreCase = true) ||
                    test.groupId == student.groupId
            }
        }
    }
}

private fun JSONObject.toTutoringCenter() = TutoringCenter(
    id = colStr("id"),
    ownerUid = colStr("owner_uid"),
    name = colStr("name", "Ta'lim Nazorati Markazi"),
    memberUids = colStringList("member_uids"),
    adminUids = colStringList("admin_uids"),
    adminCodeHash = colStr("admin_code_hash"),
    lastAdminKey = colStr("last_admin_key"),
    testWeight = colLong("test_weight", 50L),
    attendanceWeight = colLong("attendance_weight", 25L),
    homeworkWeight = colLong("homework_weight", 25L),
    parentPortalEnabled = colBool("parent_portal_enabled", true),
    lastInviteKey = colStr("last_invite_key"),
    latestAppVersionCode = colLong("latest_app_version_code", 0L),
    latestAppVersionName = colStr("latest_app_version_name"),
    updateDownloadUrl = colStr("update_download_url"),
    updateNotes = colStr("update_notes"),
    githubUpdateRepo = colStr("github_update_repo"),
    version = colLong("version", 1L),
    createdAtEpoch = colLong("created_at_epoch", 0L),
    updatedAtEpoch = colLong("updated_at_epoch", 0L)
)

private fun JSONObject.toTeacherRecord() = TeacherRecord(
    id = colStr("id"),
    ownerUid = colStr("owner_uid"),
    teacherUid = colStr("teacher_uid"),
    memberUids = colStringList("member_uids"),
    fullName = colStr("full_name"),
    email = colStr("email"),
    phone = colStr("phone"),
    subject = colStr("subject"),
    active = colBool("active", true),
    portalLogin = colStr("portal_login"),
    portalCode = colStr("portal_code"),
    inviteKey = colStr("invite_key"),
    lastInviteKey = colStr("last_invite_key"),
    assignedGroupIds = colStringList("assigned_group_ids"),
    canManageStudents = colBool("can_manage_students", true),
    canManageTests = colBool("can_manage_tests", true),
    canManagePayments = colBool("can_manage_payments", false),
    salaryPercent = colDouble("salary_percent", 40.0),
    version = colLong("version", 1L),
    createdAtEpoch = colLong("created_at_epoch", 0L),
    updatedAtEpoch = colLong("updated_at_epoch", 0L)
)

private fun JSONObject.toStudyGroup() = StudyGroup(
    id = colStr("id"),
    ownerUid = colStr("owner_uid"),
    teacherUid = colStr("teacher_uid"),
    memberUids = colStringList("member_uids"),
    name = colStr("name"),
    subject = colStr("subject"),
    teacherName = colStr("teacher_name"),
    scheduleDays = colStr("schedule_days"),
    lessonTime = colStr("lesson_time"),
    assignedTeacherId = colStr("assigned_teacher_id"),
    version = colLong("version", 1L),
    createdAtEpoch = colLong("created_at_epoch", 0L),
    updatedAtEpoch = colLong("updated_at_epoch", 0L)
)

private fun JSONObject.toStudentRecord() = StudentRecord(
    id = colStr("id"),
    ownerUid = colStr("owner_uid"),
    teacherUid = colStr("teacher_uid"),
    memberUids = colStringList("member_uids"),
    fullName = colStr("full_name"),
    phone = colStr("phone"),
    parentPhone = colStr("parent_phone"),
    groupId = colStr("group_id"),
    groupName = colStr("group_name"),
    subject = colStr("subject"),
    enrolledDate = colStr("enrolled_date"),
    monthlyFee = colDouble("monthly_fee", 0.0),
    discountPercent = colDouble("discount_percent", 0.0),
    portalLogin = colStr("portal_login"),
    portalCode = colStr("portal_code"),
    portalKey = colStr("portal_key"),
    version = colLong("version", 1L),
    createdAtEpoch = colLong("created_at_epoch", 0L),
    updatedAtEpoch = colLong("updated_at_epoch", 0L)
)

private fun JSONObject.toAttendanceRecord() = AttendanceRecord(
    id = colStr("id"),
    ownerUid = colStr("owner_uid"),
    teacherUid = colStr("teacher_uid"),
    memberUids = colStringList("member_uids"),
    studentId = colStr("student_id"),
    groupId = colStr("group_id"),
    date = colStr("date"),
    monthKey = colStr("month_key"),
    status = colStr("status", AttendanceStatus.KELDI.name),
    note = colStr("note"),
    version = colLong("version", 1L),
    createdAtEpoch = colLong("created_at_epoch", 0L),
    updatedAtEpoch = colLong("updated_at_epoch", 0L)
)

private fun JSONObject.toHomeworkRecord() = HomeworkRecord(
    id = colStr("id"),
    ownerUid = colStr("owner_uid"),
    teacherUid = colStr("teacher_uid"),
    memberUids = colStringList("member_uids"),
    studentId = colStr("student_id"),
    groupId = colStr("group_id"),
    assignedDate = colStr("assigned_date"),
    title = colStr("title"),
    content = colStr("content"),
    completionStatus = colStr("completion_status", HomeworkStatus.BAJARILDI.name),
    readinessScore = colLong("readiness_score", 100L),
    teacherComment = colStr("teacher_comment"),
    version = colLong("version", 1L),
    createdAtEpoch = colLong("created_at_epoch", 0L),
    updatedAtEpoch = colLong("updated_at_epoch", 0L)
)

private fun JSONObject.toAssessmentTest(): AssessmentTest {
    val qArr = colJsonArray("questions_json")
    val questions = buildList(qArr.length()) {
        for (i in 0 until qArr.length()) {
            val obj = qArr.optJSONObject(i) ?: continue
            add(
                TestQuestion(
                    index = obj.colLong("index", (i + 1).toLong()),
                    text = obj.colStr("text"),
                    optionA = obj.colStr("optionA"),
                    optionB = obj.colStr("optionB"),
                    optionC = obj.colStr("optionC"),
                    optionD = obj.colStr("optionD"),
                    optionE = obj.colStr("optionE"),
                    correctOption = obj.colStr("correctOption", "A"),
                    anchorId = obj.colStr("anchorId"),
                    type = obj.colStr("type", QuestionType.YOPIQ.name),
                    points = obj.colDouble("points", 1.0)
                )
            )
        }
    }
    return AssessmentTest(
        id = colStr("id"),
        ownerUid = colStr("owner_uid"),
        teacherUid = colStr("teacher_uid"),
        memberUids = colStringList("member_uids"),
        title = colStr("title"),
        subject = colStr("subject"),
        groupId = colStr("group_id"),
        durationMinutes = colLong("duration_minutes", 30L),
        questionCount = colLong("question_count", questions.size.toLong()),
        questions = questions,
        anchorCalibrated = colBool("anchor_calibrated", false),
        version = colLong("version", 1L),
        createdAtEpoch = colLong("created_at_epoch", 0L),
        updatedAtEpoch = colLong("updated_at_epoch", 0L)
    )
}

private fun JSONObject.toTestAttempt() = TestAttempt(
    id = colStr("id"),
    ownerUid = colStr("owner_uid"),
    teacherUid = colStr("teacher_uid"),
    memberUids = colStringList("member_uids"),
    attemptKey = colStr("attempt_key"),
    testId = colStr("test_id"),
    testTitle = colStr("test_title"),
    studentId = colStr("student_id"),
    groupId = colStr("group_id"),
    mode = colStr("mode", TestMode.ONLAYN.name),
    answers = colStringList("answers_json"),
    correctCount = colLong("correct_count", 0L),
    wrongCount = colLong("wrong_count", 0L),
    percentage = colDouble("percentage", 0.0),
    wrongQuestions = colLongList("wrong_questions_json"),
    uncertainQuestions = colLongList("uncertain_questions_json"),
    raschTheta = colDouble("rasch_theta", 0.0),
    raschSe = colDouble("rasch_se", 0.0),
    submittedAtEpoch = colLong("submitted_at_epoch", 0L),
    version = colLong("version", 1L),
    createdAtEpoch = colLong("created_at_epoch", 0L),
    updatedAtEpoch = colLong("updated_at_epoch", 0L)
)

private fun JSONObject.toPaymentRecord() = PaymentRecord(
    id = colStr("id"),
    ownerUid = colStr("owner_uid"),
    teacherUid = colStr("teacher_uid"),
    memberUids = colStringList("member_uids"),
    studentId = colStr("student_id"),
    studentName = colStr("student_name"),
    monthKey = colStr("month_key"),
    monthlyFee = colDouble("monthly_fee", 0.0),
    discountAmount = colDouble("discount_amount", 0.0),
    paidAmount = colDouble("paid_amount", 0.0),
    debtAmount = colDouble("debt_amount", 0.0),
    paymentDate = colStr("payment_date"),
    paymentType = colStr("payment_type", PaymentType.TOLIQ.name),
    note = colStr("note"),
    version = colLong("version", 1L),
    createdAtEpoch = colLong("created_at_epoch", 0L),
    updatedAtEpoch = colLong("updated_at_epoch", 0L)
)

private fun JSONObject.toNotificationRecord() = NotificationRecord(
    id = colStr("id"),
    ownerUid = colStr("owner_uid"),
    teacherUid = colStr("teacher_uid"),
    memberUids = colStringList("member_uids"),
    studentId = colStr("student_id"),
    studentName = colStr("student_name"),
    type = colStr("type", NotificationType.TEST.name),
    title = colStr("title"),
    message = colStr("message"),
    read = colBool("read", false),
    sentTelegram = colBool("sent_telegram", false),
    createdAtEpoch = colLong("created_at_epoch", 0L),
    version = colLong("version", 1L),
    updatedAtEpoch = colLong("updated_at_epoch", 0L)
)

private fun JSONObject.toParentPortalSnapshot() = ParentPortalSnapshot(
    id = colStr("portal_key"),
    centerId = colStr("center_id"),
    centerName = colStr("center_name"),
    studentId = colStr("student_id"),
    studentName = colStr("student_name"),
    groupName = colStr("group_name"),
    subject = colStr("subject"),
    teacherName = colStr("teacher_name"),
    enrolledDate = colStr("enrolled_date"),
    portalLogin = colStr("portal_login"),
    parentPortalEnabled = colBool("parent_portal_enabled", true),
    overallRatingScore = colDouble("overall_rating_score", 0.0),
    averageTestPercent = colDouble("average_test_percent", 0.0),
    attendancePercent = colDouble("attendance_percent", 0.0),
    homeworkCompletionPercent = colDouble("homework_completion_percent", 0.0),
    averageReadinessScore = colDouble("average_readiness_score", 0.0),
    raschTheta = colDouble("rasch_theta", 0.0),
    hasRaschTheta = colBool("has_rasch_theta", false),
    raschLevelUz = colStr("rasch_level_uz"),
    presentCount = colLong("present_count", 0L),
    absentCount = colLong("absent_count", 0L),
    lateCount = colLong("late_count", 0L),
    excusedCount = colLong("excused_count", 0L),
    currentMonthDue = colDouble("current_month_due", 0.0),
    currentMonthPaid = colDouble("current_month_paid", 0.0),
    currentMonthDebt = colDouble("current_month_debt", 0.0),
    testScoresHistory = colDoubleList("test_scores_history_json"),
    recentTestsJson = colStr("recent_tests_json", "[]"),
    recentAttendanceJson = colStr("recent_attendance_json", "[]"),
    recentHomeworkJson = colStr("recent_homework_json", "[]"),
    recentPaymentsJson = colStr("recent_payments_json", "[]"),
    recentAlertsJson = colStr("recent_alerts_json", "[]"),
    version = colLong("version", 1L),
    createdAtEpoch = colLong("created_at_epoch", 0L),
    updatedAtEpoch = colLong("updated_at_epoch", 0L)
)
