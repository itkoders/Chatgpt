package com.example.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.domain.model.AttendanceStatus
import com.example.domain.model.HomeworkStatus
import com.example.domain.model.NotificationRecord
import com.example.domain.model.NotificationType
import com.example.domain.model.ParentPortalSnapshot
import org.json.JSONArray
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

data class NotificationSettings(
    val enabled: Boolean = true,
    val paymentsEnabled: Boolean = true,
    val homeworkEnabled: Boolean = true,
    val attendanceEnabled: Boolean = true,
    val testsEnabled: Boolean = true,
    val portalLiveAlertsEnabled: Boolean = true,
    val uiTapSoundsEnabled: Boolean = true,
    val lastSeenNotificationEpoch: Long = 0L,
    val lastPortalDigest: String = ""
)

object NotificationFormatter {
    fun formatSpaces(amount: Long): String {
        val formatted = NumberFormat.getNumberInstance(Locale.US).format(amount)
        return formatted.replace(',', ' ')
    }

    fun emojiForType(type: NotificationType, title: String = "", body: String = ""): String {
        val combined = "$title $body".lowercase(Locale.ROOT)
        return when (type) {
            NotificationType.TEST -> when {
                "a'lo" in combined || "alo" in combined || "9" in title || "100%" in combined -> "🏆"
                else -> "📝"
            }
            NotificationType.TOLOV_MUDDAT -> when {
                "muddat" in combined || "eslatma" in combined -> "⏰"
                else -> "💳"
            }
            NotificationType.QARZDORLIK -> "💸"
            NotificationType.VAZIFA -> when {
                "bajarilmadi" in combined -> "⚠️"
                "qisman" in combined -> "✏️"
                "a'lo" in combined || "baho" in combined -> "🌟"
                else -> "📚"
            }
            NotificationType.DAVOMAT -> when {
                "kelmadi" in combined -> "🚨"
                "kechik" in combined -> "⏳"
                else -> "📅"
            }
        }
    }

    fun decorateTitle(type: NotificationType, rawTitle: String, rawMessage: String = ""): String {
        val clean = rawTitle.trim()
        if (clean.isEmpty()) return "${emojiForType(type, rawTitle, rawMessage)} Xabar"
        val firstCodePoint = clean.codePointAt(0)
        val hasLeadingEmoji = firstCodePoint > 0x2300
        return if (hasLeadingEmoji) clean else "${emojiForType(type, clean, rawMessage)} $clean"
    }

    fun formatTestResult(
        studentName: String,
        testTitle: String,
        correct: Int,
        total: Int,
        pct: Double,
        theta: Double,
        levelUz: String = ""
    ): Pair<String, String> {
        val badge = when {
            pct >= 90.0 -> "🏆 A'lo natija!"
            pct >= 75.0 -> "🎯 Yaxshi natija!"
            pct >= 55.0 -> "📝 Test natijasi:"
            else -> "📊 Test tahlili:"
        }
        val title = "$badge $testTitle"
        val pctStr = String.format(Locale.US, "%.1f%%", pct)
        val thetaStr = String.format(Locale.US, "%.2f", theta)
        val levelSuffix = if (levelUz.isNotBlank()) " • 🎓 $levelUz" else ""
        val body = "👤 $studentName\n✅ To'g'ri javob: $correct/$total ($pctStr)\n📈 Rasch Theta: $thetaStr$levelSuffix"
        return title to body
    }

    fun formatGradeOrHomework(
        studentName: String,
        title: String,
        status: HomeworkStatus,
        score: Int,
        comment: String = "",
        isJournalGrade: Boolean = false
    ): Pair<String, String> {
        val header = when {
            isJournalGrade && score >= 85 -> "🌟 A'lo baho ($score/100): $studentName"
            isJournalGrade && score >= 65 -> "📘 Jurnal bahosi ($score/100): $studentName"
            isJournalGrade -> "📌 Jurnal bahosi ($score/100): $studentName"
            status == HomeworkStatus.BAJARILMADI -> "⚠️ Vazifa bajarilmadi ($score/100): $studentName"
            status == HomeworkStatus.QISMAN -> "✏️ Qisman bajarildi ($score/100): $studentName"
            score >= 85 -> "🌟 A'lo tayyorgarlik ($score/100): $studentName"
            else -> "📚 Vazifa baholandi ($score/100): $studentName"
        }
        val commentLine = if (comment.isNotBlank()) "\n💬 Izoh: $comment" else ""
        val body = "📖 $title\n🎯 Ball: $score/100 • Holat: ${status.labelUz}$commentLine"
        return header to body
    }

    fun formatPayment(
        studentName: String,
        monthKey: String,
        paidAmount: Long,
        remainingDebt: Long,
        isReminder: Boolean = false
    ): Pair<String, String> {
        return when {
            isReminder -> {
                "⏰ Oylik to'lov muddati: $studentName" to
                    "📅 Oy: $monthKey\n💸 Qolgan qarzdorlik: ${formatSpaces(remainingDebt)} so'm\n📌 Iltimos, o'z vaqtida to'lovni amalga oshiring."
            }
            remainingDebt > 0L -> {
                "💸 Qisman to'lov va qarzdorlik: $studentName" to
                    "📅 Oy: $monthKey\n💰 To'landi: ${formatSpaces(paidAmount)} so'm\n⏳ Qolgan qarz: ${formatSpaces(remainingDebt)} so'm"
            }
            else -> {
                "💳 To'lov qabul qilindi: $studentName" to
                    "📅 Oy: $monthKey\n💰 Summa: ${formatSpaces(paidAmount)} so'm\n✅ Joriy oy to'lovi to'liq yopildi!"
            }
        }
    }

    fun formatAttendance(
        studentName: String,
        groupName: String,
        date: String,
        status: AttendanceStatus
    ): Pair<String, String> {
        return if (status == AttendanceStatus.KELMADI) {
            "🚨 Darsga kelmadi: $studentName" to
                "📅 Sana: $date • 🏫 Guruh: $groupName\n📞 Ota-onani xabardor qilish tavsiya etiladi."
        } else {
            "⏳ Darsga kechikdi: $studentName" to
                "📅 Sana: $date • 🏫 Guruh: $groupName"
        }
    }

    fun formatDailySummary(
        today: String,
        studentCount: Int,
        absentCount: Int,
        lateCount: Int,
        pendingHwCount: Int,
        debtorCount: Int,
        totalDebt: Long,
        topStudentName: String? = null,
        topRating: Double? = null
    ): Pair<String, String> {
        val title = "📊 Kunlik markaz xulosasi ($today)"
        val body = buildString {
            appendLine("👥 O'quvchilar: $studentCount ta")
            appendLine("📅 Kelmadi: $absentCount • Kechikdi: $lateCount")
            appendLine("📚 Bajarilmagan vazifa: $pendingHwCount ta")
            append("💰 Qarzdorlar: $debtorCount ta (${formatSpaces(totalDebt)} so'm)")
            if (!topStudentName.isNullOrBlank() && topRating != null) {
                append("\n🏆 Yetakchi: $topStudentName (${String.format(Locale.US, "%.1f", topRating)} ball)")
            }
        }
        return title to body
    }

    fun formatTeacherPayrollNotification(
        centerName: String,
        monthKey: String,
        teacherName: String,
        salaryAmount: Long,
        revenueAmount: Long,
        sharePercent: Int
    ): Pair<String, String> {
        val title = "💼 Oylik maosh hisoboti ($monthKey): $teacherName"
        val body = "🏫 $centerName\n💰 Yig'ilgan tushum: ${formatSpaces(revenueAmount)} so'm\n📈 Ulush: $sharePercent% → Oylik: ${formatSpaces(salaryAmount)} so'm"
        return title to body
    }
}

object AppNotificationHelper {
    const val CHANNEL_PAYMENTS = "talim_tolov_v2"
    const val CHANNEL_HOMEWORK_ATTENDANCE = "talim_vazifa_davomat_v2"
    const val CHANNEL_TESTS_RASCH = "talim_test_rasch_v2"
    const val CHANNEL_PORTAL_SUMMARY = "talim_kabinet_xulosa_v2"

    private val LEGACY_CHANNEL_IDS = listOf(
        "talim_tolov",
        "talim_vazifa_davomat",
        "talim_test_rasch",
        "talim_kabinet_xulosa"
    )

    const val EXTRA_OPEN_TAB = "extra_open_tab"
    const val TAB_MESSAGES = "tab_messages"
    const val TAB_PORTAL_ALERTS = "portal_alerts"

    private const val GROUP_KEY_TALIM = "com.example.talim_nazorati.ALERTS"
    private const val SUMMARY_NOTIFICATION_ID = 900001

    private const val COLOR_PAYMENTS = 0xFFD97706.toInt()
    private const val COLOR_HW_ATT = 0xFFDC2626.toInt()
    private const val COLOR_TESTS = 0xFF10B981.toInt()
    private const val COLOR_DEFAULT = 0xFF0A66C2.toInt()

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        LEGACY_CHANNEL_IDS.forEach { oldId ->
            runCatching { manager.deleteNotificationChannel(oldId) }
        }

        val notifAudioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val richSoundUri = Uri.parse("android.resource://${context.packageName}/${R.raw.notif_bell_rich}")
        val urgentSoundUri = Uri.parse("android.resource://${context.packageName}/${R.raw.notif_bell_urgent}")

        val channels = listOf(
            NotificationChannel(
                CHANNEL_PAYMENTS,
                "To'lov va oylik hisobotlar",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Oylik to'lovlar, cheklar, oylik maosh va qarzdorlik eslatmalari"
                setSound(urgentSoundUri, notifAudioAttrs)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 140, 80, 160)
                enableLights(true)
                lightColor = COLOR_PAYMENTS
            },
            NotificationChannel(
                CHANNEL_HOMEWORK_ATTENDANCE,
                "Ball, vazifa va davomat",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Darsga kelmaslik, kechikish, jurnal ballari va uy vazifasi nazorati"
                setSound(urgentSoundUri, notifAudioAttrs)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 120, 70, 140)
                enableLights(true)
                lightColor = COLOR_HW_ATT
            },
            NotificationChannel(
                CHANNEL_TESTS_RASCH,
                "Test natijalari va Rasch",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Onlayn/OMR test ballari, foizlari va Rasch Theta tahlili"
                setSound(richSoundUri, notifAudioAttrs)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 100, 60, 120)
                enableLights(true)
                lightColor = COLOR_TESTS
            },
            NotificationChannel(
                CHANNEL_PORTAL_SUMMARY,
                "Ota-ona kabineti va kunlik xulosa",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Kunlik markaz xulosasi, e'lonlar va ota-ona kabineti yangilanishlari"
                setSound(richSoundUri, notifAudioAttrs)
                enableVibration(true)
                enableLights(true)
                lightColor = COLOR_DEFAULT
            }
        )
        manager.createNotificationChannels(channels)
    }

    fun channelIdForType(type: NotificationType): String = when (type) {
        NotificationType.TOLOV_MUDDAT,
        NotificationType.QARZDORLIK -> CHANNEL_PAYMENTS
        NotificationType.DAVOMAT,
        NotificationType.VAZIFA -> CHANNEL_HOMEWORK_ATTENDANCE
        NotificationType.TEST -> CHANNEL_TESTS_RASCH
    }

    fun isCategoryEnabled(type: NotificationType, settings: NotificationSettings): Boolean {
        if (!settings.enabled) return false
        return when (type) {
            NotificationType.TOLOV_MUDDAT,
            NotificationType.QARZDORLIK -> settings.paymentsEnabled
            NotificationType.VAZIFA -> settings.homeworkEnabled
            NotificationType.DAVOMAT -> settings.attendanceEnabled
            NotificationType.TEST -> settings.testsEnabled
        }
    }

    fun filterNewUnreadNotifications(
        notifications: List<NotificationRecord>,
        lastSeenEpoch: Long,
        alreadyDispatchedIds: Set<String>,
        settings: NotificationSettings
    ): List<NotificationRecord> {
        if (!settings.enabled) return emptyList()
        return notifications
            .filter { record ->
                !record.read &&
                    record.id.isNotBlank() &&
                    record.id !in alreadyDispatchedIds &&
                    record.createdAtEpoch > lastSeenEpoch &&
                    isCategoryEnabled(record.typeEnum(), settings)
            }
            .sortedBy { it.createdAtEpoch }
    }

    fun computePortalDigest(snapshot: ParentPortalSnapshot): String {
        val topAlert = firstAlertPair(snapshot.recentAlertsJson)
        val topTest = firstTestSummary(snapshot.recentTestsJson)
        val topHw = firstHomeworkSummary(snapshot.recentHomeworkJson)
        return listOf(
            snapshot.id,
            snapshot.currentMonthDebt.toLong().toString(),
            snapshot.currentMonthPaid.toLong().toString(),
            snapshot.absentCount.toString(),
            snapshot.lateCount.toString(),
            topAlert?.let { "${it.first}|${it.second}" }.orEmpty(),
            topTest.orEmpty(),
            topHw.orEmpty()
        ).joinToString("::")
    }

    fun extractPortalChangeNotification(
        oldDigest: String,
        snapshot: ParentPortalSnapshot
    ): Triple<String, String, NotificationType>? {
        val newDigest = computePortalDigest(snapshot)
        if (oldDigest.isBlank() || oldDigest == newDigest) return null

        val oldParts = oldDigest.split("::")
        val oldDebt = oldParts.getOrNull(1)?.toLongOrNull() ?: 0L
        val oldPaid = oldParts.getOrNull(2)?.toLongOrNull() ?: 0L
        val oldAbsent = oldParts.getOrNull(3)?.toLongOrNull() ?: 0L
        val oldLate = oldParts.getOrNull(4)?.toLongOrNull() ?: 0L
        val oldAlert = oldParts.getOrNull(5).orEmpty()
        val oldTest = oldParts.getOrNull(6).orEmpty()
        val oldHw = oldParts.getOrNull(7).orEmpty()

        val newAlert = firstAlertPair(snapshot.recentAlertsJson)
        val newAlertStr = newAlert?.let { "${it.first}|${it.second}" }.orEmpty()
        if (newAlert != null && newAlertStr != oldAlert && newAlert.first.isNotBlank()) {
            val type = guessTypeFromText("${newAlert.first} ${newAlert.second}")
            return Triple(
                NotificationFormatter.decorateTitle(type, newAlert.first, newAlert.second),
                newAlert.second,
                type
            )
        }

        val newTest = firstTestSummary(snapshot.recentTestsJson).orEmpty()
        if (newTest.isNotBlank() && newTest != oldTest) {
            return Triple(
                "📝 Yangi test natijasi: ${snapshot.studentName}",
                "🎯 $newTest",
                NotificationType.TEST
            )
        }

        val newHw = firstHomeworkSummary(snapshot.recentHomeworkJson).orEmpty()
        if (newHw.isNotBlank() && newHw != oldHw) {
            return Triple(
                "🌟 Ball va uy vazifasi: ${snapshot.studentName}",
                "📚 $newHw",
                NotificationType.VAZIFA
            )
        }

        val newDebt = snapshot.currentMonthDebt.toLong()
        val newPaid = snapshot.currentMonthPaid.toLong()
        if (newPaid > oldPaid) {
            val paidDiff = (newPaid - oldPaid).coerceAtLeast(newPaid)
            val (t, b) = NotificationFormatter.formatPayment(
                studentName = snapshot.studentName,
                monthKey = "Joriy oy",
                paidAmount = paidDiff,
                remainingDebt = newDebt,
                isReminder = false
            )
            return Triple(t, b, if (newDebt > 0L) NotificationType.QARZDORLIK else NotificationType.TOLOV_MUDDAT)
        }
        if (newDebt > oldDebt && newDebt > 0L) {
            val (t, b) = NotificationFormatter.formatPayment(
                studentName = snapshot.studentName,
                monthKey = "Joriy oy",
                paidAmount = newPaid,
                remainingDebt = newDebt,
                isReminder = true
            )
            return Triple(t, b, NotificationType.QARZDORLIK)
        }

        if (snapshot.absentCount > oldAbsent || snapshot.lateCount > oldLate) {
            return Triple(
                "📅 Davomat yangilandi: ${snapshot.studentName}",
                "🚨 Kelmagan: ${snapshot.absentCount} kun • ⏳ Kechikkan: ${snapshot.lateCount} kun",
                NotificationType.DAVOMAT
            )
        }

        return null
    }

    fun showRecordNotification(
        context: Context,
        record: NotificationRecord,
        settings: NotificationSettings
    ) {
        val type = record.typeEnum()
        if (!isCategoryEnabled(type, settings)) return
        val notifId = stableNotificationId(record.id.ifBlank { "${record.title}_${record.createdAtEpoch}" })
        val richTitle = NotificationFormatter.decorateTitle(type, record.title, record.message)
        showCustomNotification(
            context = context,
            notificationId = notifId,
            channelId = channelIdForType(type),
            title = richTitle,
            body = record.message,
            categoryLabel = "${NotificationFormatter.emojiForType(type, richTitle, record.message)} ${type.labelUz}",
            openTabRoute = TAB_MESSAGES,
            postSummary = true
        )
    }

    fun showCustomNotification(
        context: Context,
        notificationId: Int,
        channelId: String,
        title: String,
        body: String,
        categoryLabel: String = "🔔 Ta'lim Nazorati",
        openTabRoute: String = TAB_MESSAGES,
        postSummary: Boolean = false
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_TAB, openTabRoute)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val accentColor = when (channelId) {
            CHANNEL_PAYMENTS -> COLOR_PAYMENTS
            CHANNEL_HOMEWORK_ATTENDANCE -> COLOR_HW_ATT
            CHANNEL_TESTS_RASCH -> COLOR_TESTS
            else -> COLOR_DEFAULT
        }
        val singleLinePreview = body.replace("\n", " • ")

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_talim)
            .setColor(accentColor)
            .setContentTitle(title)
            .setContentText(singleLinePreview)
            .setSubText(categoryLabel)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(body)
                    .setBigContentTitle(title)
                    .setSummaryText(categoryLabel)
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(Notification.DEFAULT_VIBRATE or Notification.DEFAULT_LIGHTS)
            .setSound(
                Uri.parse(
                    "android.resource://${context.packageName}/" +
                        if (channelId == CHANNEL_PAYMENTS || channelId == CHANNEL_HOMEWORK_ATTENDANCE) {
                            R.raw.notif_bell_urgent
                        } else {
                            R.raw.notif_bell_rich
                        }
                )
            )
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setGroup(GROUP_KEY_TALIM)

        try {
            val manager = NotificationManagerCompat.from(context)
            manager.notify(notificationId, builder.build())

            if (postSummary) {
                val summary = NotificationCompat.Builder(context, channelId)
                    .setSmallIcon(R.drawable.ic_stat_talim)
                    .setColor(accentColor)
                    .setContentTitle("🔔 TA'LIM NAZORATI")
                    .setContentText("Yangi muhim bildirishnomalar keldi")
                    .setStyle(
                        NotificationCompat.InboxStyle()
                            .setSummaryText("TA'LIM NAZORATI xabarnomalari")
                    )
                    .setGroup(GROUP_KEY_TALIM)
                    .setGroupSummary(true)
                    .setAutoCancel(true)
                    .setContentIntent(pendingIntent)
                    .build()
                manager.notify(SUMMARY_NOTIFICATION_ID, summary)
            }
        } catch (_: SecurityException) {
            // Permission revoked mid-flight
        }
    }

    fun showTestNotification(context: Context) {
        showCustomNotification(
            context = context,
            notificationId = 900105,
            channelId = CHANNEL_TESTS_RASCH,
            title = "🔔 Bildirishnoma ovozi va ko'rinishi faol!",
            body = "🌟 Ball: 95/100 • 📝 Test: 92% • 💳 Oylik to'lov: qabul qilindi.\n🔊 Bildirishnoma qo'ng'irog'i doim yoniq holatda ishlaydi!",
            categoryLabel = "🔔 Sinov xabari",
            openTabRoute = TAB_MESSAGES,
            postSummary = false
        )
    }

    fun cancelAll(context: Context) {
        try {
            NotificationManagerCompat.from(context).cancelAll()
        } catch (_: Exception) {
        }
    }

    private fun stableNotificationId(key: String): Int {
        val hash = abs(key.hashCode())
        return if (hash == SUMMARY_NOTIFICATION_ID || hash == 0) 900201 else (hash % 800000) + 1000
    }

    private fun guessTypeFromText(text: String): NotificationType {
        val lower = text.lowercase(Locale.ROOT)
        return when {
            "qarz" in lower -> NotificationType.QARZDORLIK
            "to'lov" in lower || "tolov" in lower || "oylik" in lower -> NotificationType.TOLOV_MUDDAT
            "vazifa" in lower || "tayyorgarlik" in lower || "baho" in lower || "ball" in lower -> NotificationType.VAZIFA
            "kelmadi" in lower || "kechik" in lower || "davomat" in lower -> NotificationType.DAVOMAT
            else -> NotificationType.TEST
        }
    }

    private fun firstAlertPair(json: String): Pair<String, String>? {
        return try {
            val arr = JSONArray(json.ifBlank { "[]" })
            if (arr.length() == 0) null else {
                val obj = arr.getJSONObject(0)
                obj.optString("title", "") to obj.optString("message", "")
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun firstTestSummary(json: String): String? {
        return try {
            val arr = JSONArray(json.ifBlank { "[]" })
            if (arr.length() == 0) null else {
                val obj = arr.getJSONObject(0)
                val title = obj.optString("title", "Test")
                val correct = obj.optLong("correct", 0L)
                val total = obj.optLong("total", 0L)
                val pct = obj.optDouble("pct", 0.0)
                "$title: $correct/$total (${String.format(Locale.US, "%.1f%%", pct)})"
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun firstHomeworkSummary(json: String): String? {
        return try {
            val arr = JSONArray(json.ifBlank { "[]" })
            if (arr.length() == 0) null else {
                val obj = arr.getJSONObject(0)
                val title = obj.optString("title", "Uy vazifasi")
                val status = obj.optString("status", "")
                val score = obj.optLong("score", 0L)
                "$title — $status ($score/100)"
            }
        } catch (_: Exception) {
            null
        }
    }
}
