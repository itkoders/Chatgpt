package com.example.data.documents

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.util.Xml
import com.example.domain.model.AssessmentTest
import com.example.domain.model.AttendanceRecord
import com.example.domain.model.AttendanceStatus
import com.example.domain.model.HomeworkRecord
import com.example.domain.model.OmrBlankSheetConfig
import com.example.domain.model.PaymentRecord
import com.example.domain.model.QuestionType
import com.example.domain.model.RaschAnalysisResult
import com.example.domain.model.ReportKind
import com.example.domain.model.StudentAnalytics
import com.example.domain.model.StudentRecord
import com.example.domain.model.TestAttempt
import com.example.domain.model.TestQuestion
import com.example.domain.omr.OmrProcessor
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.text.NumberFormat
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Pure-Kotlin OOXML (.xlsx, .docx), CSV, and native Android PdfDocument engine
 * for importing test questions and exporting OMR bubble sheets + all 9 reports.
 */
object DocumentImportExportEngine {

    // --- 1. IMPORT TEST QUESTIONS FROM EXCEL (.xlsx), CSV (.csv), OR WORD (.docx) ---

    fun importQuestionsFromUri(context: Context, uri: Uri, mimeOrName: String): List<TestQuestion> {
        val lower = mimeOrName.lowercase(Locale.ROOT)
        context.contentResolver.openInputStream(uri)?.use { stream ->
            return when {
                lower.endsWith(".xlsx") || lower.contains("spreadsheetml") -> parseXlsxQuestions(stream)
                lower.endsWith(".docx") || lower.contains("wordprocessingml") -> parseDocxQuestions(stream)
                else -> parseCsvOrTextQuestions(stream)
            }
        }
        return emptyList()
    }

    private fun parseXlsxQuestions(input: InputStream): List<TestQuestion> {
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(input).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    entries[entry.name] = zip.readBytes()
                }
                entry = zip.nextEntry
            }
        }
        val sharedStrings = entries["xl/sharedStrings.xml"]?.let { parseSharedStrings(it) } ?: emptyList()
        val sheetBytes = entries["xl/worksheets/sheet1.xml"] ?: return emptyList()
        val rows = parseWorksheetRows(sheetBytes, sharedStrings)
        return rowsToQuestions(rows)
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val result = mutableListOf<String>()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
        var inSi = false
        val current = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    if (parser.name == "si") {
                        inSi = true
                        current.clear()
                    } else if (inSi && parser.name == "t") {
                        current.append(parser.nextText())
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "si") {
                        result += current.toString()
                        inSi = false
                    }
                }
            }
            event = parser.next()
        }
        return result
    }

    private fun parseWorksheetRows(bytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
        var currentRow = mutableListOf<String>()
        var cellType = ""
        var inRow = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "row" -> {
                            inRow = true
                            currentRow = mutableListOf()
                        }
                        "c" -> {
                            cellType = parser.getAttributeValue(null, "t") ?: ""
                        }
                        "v" -> if (inRow) {
                            val raw = parser.nextText()
                            val value = if (cellType == "s") {
                                raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) } ?: raw
                            } else raw
                            currentRow += value.trim()
                        }
                        "t" -> if (inRow && cellType == "inlineStr") {
                            currentRow += parser.nextText().trim()
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "row" && inRow) {
                        if (currentRow.any { it.isNotBlank() }) rows += currentRow
                        inRow = false
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun rowsToQuestions(rows: List<List<String>>): List<TestQuestion> {
        val list = mutableListOf<TestQuestion>()
        var idx = 1L
        for ((rowIdx, cols) in rows.withIndex()) {
            if (cols.size < 2) continue
            // Skip header row if first cell looks like "Savol" or "Question"
            if (rowIdx == 0 && (cols[0].contains("savol", true) || cols[0].contains("question", true))) continue
            val text = cols.getOrNull(0)?.trim().orEmpty()
            if (text.isBlank()) continue

            val optA = cols.getOrNull(1)?.trim().orEmpty()
            val optB = cols.getOrNull(2)?.trim().orEmpty()
            val optC = cols.getOrNull(3)?.trim().orEmpty()
            val optD = cols.getOrNull(4)?.trim().orEmpty()
            val fifthCol = cols.getOrNull(5)?.trim().orEmpty()
            val sixthCol = cols.getOrNull(6)?.trim().orEmpty()

            // Support OCHIQ row format: Savol | OCHIQ | To'g'ri javob  OR empty options with answer
            val isExplicitOpen = optA.equals("OCHIQ", ignoreCase = true) ||
                optA.equals("OPEN", ignoreCase = true) ||
                (optB.isBlank() && optC.isBlank() && optD.isBlank() && optA.isNotBlank())

            if (isExplicitOpen) {
                val openAns = if (optA.equals("OCHIQ", true) || optA.equals("OPEN", true)) optB else optA
                if (openAns.isNotBlank()) {
                    list += TestQuestion(
                        index = idx++,
                        text = text,
                        correctOption = openAns,
                        type = QuestionType.OCHIQ.name
                    )
                }
                continue
            }

            if (cols.size < 5) continue
            // Detect whether col 5 is optionE or answer key (5-col vs 6-col vs 7-col)
            val validAnswers = setOf("A", "B", "C", "D", "E")
            val hasOptE = cols.size >= 7 && fifthCol.isNotBlank() && sixthCol.uppercase().take(1) in validAnswers
            val optE = if (hasOptE) fifthCol else ""
            val rawAns = if (hasOptE) sixthCol else fifthCol
            val correct = rawAns.trim().uppercase().take(1).takeIf { it in validAnswers } ?: "A"
            val anchorId = cols.getOrNull(if (hasOptE) 7 else 6)?.trim().orEmpty()

            list += TestQuestion(
                index = idx++,
                text = text,
                optionA = optA.ifBlank { "A variant" },
                optionB = optB.ifBlank { "B variant" },
                optionC = optC.ifBlank { "C variant" },
                optionD = optD.ifBlank { "D variant" },
                optionE = optE,
                correctOption = correct,
                anchorId = anchorId,
                type = QuestionType.YOPIQ.name
            )
        }
        return list
    }

    private fun parseDocxQuestions(input: InputStream): List<TestQuestion> {
        var docXml: ByteArray? = null
        ZipInputStream(input).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (entry.name == "word/document.xml") {
                    docXml = zip.readBytes()
                    break
                }
                entry = zip.nextEntry
            }
        }
        val xmlBytes = docXml ?: return emptyList()
        val lines = mutableListOf<String>()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
        var inP = false
        val sb = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    if (parser.name == "p") {
                        inP = true
                        sb.clear()
                    } else if (inP && parser.name == "t") {
                        sb.append(parser.nextText())
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "p" && inP) {
                        val line = sb.toString().trim()
                        if (line.isNotBlank()) lines += line
                        inP = false
                    }
                }
            }
            event = parser.next()
        }
        return parseStructuredTextLines(lines)
    }

    private fun parseCsvOrTextQuestions(input: InputStream): List<TestQuestion> {
        val rawLines = input.bufferedReader().readLines().map { it.trim() }.filter { it.isNotBlank() }
        // Try CSV/semicolon table first
        val delim = if (rawLines.any { it.contains(';') }) ';' else ','
        val csvRows = rawLines.map { line -> line.split(delim).map { it.trim().trim('"') } }
        val fromTable = rowsToQuestions(csvRows)
        if (fromTable.isNotEmpty()) return fromTable
        return parseStructuredTextLines(rawLines)
    }

    private fun parseStructuredTextLines(lines: List<String>): List<TestQuestion> {
        val result = mutableListOf<TestQuestion>()
        var qText = ""
        var a = ""
        var b = ""
        var c = ""
        var d = ""
        var e = ""
        var correct = "A"
        var qType = QuestionType.YOPIQ
        var index = 1L

        fun flush() {
            if (qText.isNotBlank()) {
                result += if (qType == QuestionType.OCHIQ) {
                    TestQuestion(
                        index = index++,
                        text = qText,
                        correctOption = correct,
                        type = QuestionType.OCHIQ.name
                    )
                } else {
                    TestQuestion(
                        index = index++,
                        text = qText,
                        optionA = a.ifBlank { "A variant" },
                        optionB = b.ifBlank { "B variant" },
                        optionC = c.ifBlank { "C variant" },
                        optionD = d.ifBlank { "D variant" },
                        optionE = e,
                        correctOption = correct,
                        type = QuestionType.YOPIQ.name
                    )
                }
            }
            qText = ""; a = ""; b = ""; c = ""; d = ""; e = ""; correct = "A"; qType = QuestionType.YOPIQ
        }

        for (line in lines) {
            val clean = line.trim()
            when {
                clean.matches(Regex("^(A|a)[).:\\-]\\s*.*")) || clean.startsWith("*A", true) -> {
                    if (clean.startsWith("*")) correct = "A"
                    a = clean.removePrefix("*").substringAfter(")").substringAfter(".").trim()
                }
                clean.matches(Regex("^(B|b)[).:\\-]\\s*.*")) || clean.startsWith("*B", true) -> {
                    if (clean.startsWith("*")) correct = "B"
                    b = clean.removePrefix("*").substringAfter(")").substringAfter(".").trim()
                }
                clean.matches(Regex("^(C|c)[).:\\-]\\s*.*")) || clean.startsWith("*C", true) -> {
                    if (clean.startsWith("*")) correct = "C"
                    c = clean.removePrefix("*").substringAfter(")").substringAfter(".").trim()
                }
                clean.matches(Regex("^(D|d)[).:\\-]\\s*.*")) || clean.startsWith("*D", true) -> {
                    if (clean.startsWith("*")) correct = "D"
                    d = clean.removePrefix("*").substringAfter(")").substringAfter(".").trim()
                }
                clean.matches(Regex("^(E|e)[).:\\-]\\s*.*")) || clean.startsWith("*E", true) -> {
                    if (clean.startsWith("*")) correct = "E"
                    e = clean.removePrefix("*").substringAfter(")").substringAfter(".").trim()
                }
                clean.startsWith("OCHIQ:", true) || clean.startsWith("OPEN:", true) -> {
                    if (qText.isNotBlank() && (a.isNotBlank() || qType == QuestionType.OCHIQ)) {
                        flush()
                    }
                    qType = QuestionType.OCHIQ
                    qText = clean.substringAfter(":").trim()
                }
                clean.startsWith("Javob", true) || clean.startsWith("Answer", true) -> {
                    val rawAns = clean.substringAfter(":").trim()
                    if (a.isBlank() && b.isBlank() && c.isBlank() && d.isBlank()) {
                        qType = QuestionType.OCHIQ
                        correct = rawAns
                    } else {
                        val ans = rawAns.uppercase().take(1)
                        if (ans in listOf("A", "B", "C", "D", "E")) correct = ans
                    }
                }
                else -> {
                    if (qText.isNotBlank() && (a.isNotBlank() || b.isNotBlank() || qType == QuestionType.OCHIQ)) {
                        flush()
                    }
                    qText = clean.replace(Regex("^\\d+[).]\\s*"), "")
                }
            }
        }
        flush()
        return result
    }

    // --- 2. EXPORT PRINTABLE OMR BUBBLE ANSWER SHEET PDF (YOPIQ + OCHIQ + EVALBEE KEY) ---

    fun exportOmrAnswerSheetPdf(
        context: Context,
        test: AssessmentTest,
        studentName: String? = null,
        includePreFilledKey: Boolean = false
    ): File {
        val closed = test.closedQuestions()
        val open = test.openQuestions()
        val effectiveClosed = if (closed.isEmpty() && open.isEmpty()) {
            test.questionCount.toInt().coerceIn(1, 60)
        } else {
            closed.size.coerceIn(1, 60)
        }
        val keyList = if (includePreFilledKey) {
            closed.map { it.correctOption.trim().uppercase() }
        } else {
            emptyList()
        }
        return exportCustomOmrBlankPdf(
            context = context,
            config = OmrBlankSheetConfig(
                title = test.title.ifBlank { "OMR Test Varaqasi" },
                centerName = "Ta'lim Nazorati Markazi",
                subject = test.subject.ifBlank { "Umumiy" },
                studentName = studentName,
                closedQuestionCount = effectiveClosed,
                optionCount = test.maxOptionCount(),
                openQuestionCount = open.size.coerceIn(0, 15),
                includeVariantGrid = true,
                includeStudentCodeGrid = true,
                answerKeyPreview = keyList
            )
        )
    }

    fun exportCustomOmrBlankPdf(
        context: Context,
        config: OmrBlankSheetConfig
    ): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeTitle = config.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(26).ifBlank { "OMR_Blanka" }
        val suffix = if (config.answerKeyPreview.isNotEmpty()) "_Kalit" else ""
        val outFile = File(dir, "OMR_${safeTitle}${suffix}.pdf")

        val pageWidth = 595 // A4 72dpi
        val pageHeight = 842
        val pdf = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
        val page = pdf.startPage(pageInfo)
        val canvas = page.canvas

        val blackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; style = Paint.Style.FILL }
        val filledBubblePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            style = Paint.Style.FILL
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            style = Paint.Style.STROKE
            strokeWidth = 1.4f
        }
        val boxStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#94A3B8")
            style = Paint.Style.STROKE
            strokeWidth = 1.0f
        }
        val accentFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1565C0") }
        val softFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#EFF6FF") }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 15.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            textSize = 10f
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1565C0")
            textSize = 10.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bubbleLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 8.8f
            textAlign = Paint.Align.CENTER
        }
        val smallHintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475569")
            textSize = 8.5f
        }

        // 4 Black Fiducial Corner Squares matching OmrProcessor centroid bounds
        val margin = 28f
        val marker = 18f
        canvas.drawRect(margin, margin, margin + marker, margin + marker, blackPaint)
        canvas.drawRect(pageWidth - margin - marker, margin, pageWidth - margin, margin + marker, blackPaint)
        canvas.drawRect(margin, pageHeight - margin - marker, margin + marker, pageHeight - margin, blackPaint)
        canvas.drawRect(pageWidth - margin - marker, pageHeight - margin - marker, pageWidth - margin, pageHeight - margin, blackPaint)

        val boundsLeft = margin + marker / 2f
        val boundsTop = margin + marker / 2f
        val boundsWidth = (pageWidth - margin - marker / 2f) - boundsLeft
        val boundsHeight = (pageHeight - margin - marker / 2f) - boundsTop

        val closedCount = config.closedQuestionCount.coerceIn(1, 60)
        val openCount = config.openQuestionCount.coerceIn(0, 15)
        val optCount = config.optionCount.coerceIn(4, 5)
        val isKeySheet = config.answerKeyPreview.isNotEmpty()

        // Header Banner inside bounds
        val headerLeft = margin + marker + 12f
        val headerRight = pageWidth - margin - marker - 12f
        val mainHeadline = if (isKeySheet) {
            "${config.centerName.uppercase()} — EVALBEE KALIT VARAQASI"
        } else {
            "${config.centerName.uppercase()} — OMR JAVOB VARAQASI"
        }
        canvas.drawText(mainHeadline.take(52), headerLeft, 48f, titlePaint)
        canvas.drawText(
            "Test: ${config.title.take(30)}  |  Fan: ${config.subject.take(18)}  |  Yopiq: $closedCount ta (${OmrProcessor.optionsForCount(optCount).joinToString("/")})  |  Ochiq: $openCount ta",
            headerLeft,
            66f,
            subtitlePaint
        )

        // Student Info & Variant Row
        val studentLabel = config.studentName?.take(28) ?: "___________________________"
        canvas.drawText("F.I.Sh: $studentLabel", headerLeft, 86f, subtitlePaint)
        canvas.drawText("Guruh/Sana: ______________", headerLeft + 270f, 86f, subtitlePaint)

        if (config.includeVariantGrid) {
            canvas.drawRoundRect(headerLeft, 95f, headerLeft + 215f, 121f, 5f, 5f, softFillPaint)
            canvas.drawRoundRect(headerLeft, 95f, headerLeft + 215f, 121f, 5f, 5f, boxStrokePaint)
            canvas.drawText("Variant:", headerLeft + 8f, 112f, sectionPaint)
            listOf("A", "B", "C", "D").forEachIndexed { vIdx, vLabel ->
                val vx = headerLeft + 74f + vIdx * 34f
                val vy = 108f
                if (config.variantLabel.equals(vLabel, ignoreCase = true)) {
                    canvas.drawCircle(vx, vy, 8f, filledBubblePaint)
                } else {
                    canvas.drawCircle(vx, vy, 8f, strokePaint)
                    canvas.drawText(vLabel, vx, vy + 3f, bubbleLabelPaint)
                }
            }
        }

        if (config.includeStudentCodeGrid) {
            val codeLeft = headerLeft + 225f
            canvas.drawRoundRect(codeLeft, 95f, headerRight, 121f, 5f, 5f, boxStrokePaint)
            canvas.drawText("ID Kod:", codeLeft + 8f, 112f, sectionPaint)
            for (dIdx in 0 until 6) {
                val bx = codeLeft + 62f + dIdx * 24f
                canvas.drawRect(bx, 100f, bx + 18f, 116f, boxStrokePaint)
            }
        }

        canvas.drawRect(headerLeft, 129f, headerRight, 131f, accentFillPaint)
        val instruction = if (isKeySheet) {
            "EVALBEE KALIT: To'g'ri javoblar oldindan qoraytirildi. Skanerdan kalit sifatida foydalanishingiz mumkin."
        } else {
            "Ko'rsatma: Yopiq savollar doirachasini to'liq bo'yang. Ochiq savollar javobini pastdagi kataklarga aniq yozing."
        }
        canvas.drawText(instruction, headerLeft, 145f, smallHintPaint)

        // Synchronized Yopiq Bubble Grid
        val layout = OmrProcessor.computeSheetLayout(
            boundsLeft = boundsLeft,
            boundsTop = boundsTop,
            boundsWidth = boundsWidth,
            boundsHeight = boundsHeight,
            closedQuestionCount = closedCount,
            optionCount = optCount,
            hasOpenSection = openCount > 0
        )

        canvas.drawText(
            "1-BO'LIM. YOPIQ SAVOLLAR ($closedCount ta • ${layout.optionLabels.joinToString("/")})",
            headerLeft,
            boundsTop + boundsHeight * 0.195f,
            sectionPaint
        )

        layout.rows.forEachIndexed { idx, row ->
            canvas.drawText("${row.questionIndex}.", row.numberLabelX, row.centerY + 3.5f, subtitlePaint)
            val keyAnswer = config.answerKeyPreview.getOrNull(idx)?.trim()?.uppercase().orEmpty()
            layout.optionLabels.forEach { opt ->
                val cx = row.centerXByOption[opt] ?: return@forEach
                if (isKeySheet && keyAnswer == opt) {
                    canvas.drawCircle(cx, row.centerY, row.radius * 0.92f, filledBubblePaint)
                } else {
                    canvas.drawCircle(cx, row.centerY, row.radius, strokePaint)
                    canvas.drawText(opt, cx, row.centerY + 3f, bubbleLabelPaint)
                }
            }
        }

        // Optional Ochiq (Open Written) Questions Section at Bottom
        if (openCount > 0) {
            val secTop = layout.openSectionTopY
            val secBottom = layout.openSectionBottomY
            canvas.drawText(
                "2-BO'LIM. OCHIQ SAVOLLAR ($openCount ta — qisqa yozma / sonli javob)",
                headerLeft,
                secTop + 10f,
                sectionPaint
            )

            val cols = if (openCount > 5) 2 else 1
            val rowsPerCol = if (cols == 2) (openCount + 1) / 2 else openCount
            val gridTop = secTop + 16f
            val availH = (secBottom - gridTop).coerceAtLeast(36f)
            val rowH = (availH / rowsPerCol.coerceAtLeast(1)).coerceAtMost(26f)
            val totalSpan = headerRight - headerLeft
            val colW = if (cols == 2) (totalSpan - 12f) / 2f else totalSpan

            for (i in 0 until openCount) {
                val cIdx = if (cols == 2 && i >= rowsPerCol) 1 else 0
                val rIdx = if (cols == 2 && i >= rowsPerCol) i - rowsPerCol else i
                val x0 = headerLeft + cIdx * (colW + 12f)
                val y0 = gridTop + rIdx * rowH + 2f
                val boxH = (rowH - 4f).coerceAtLeast(15f)
                val qLabel = "${closedCount + i + 1}."
                canvas.drawText(qLabel, x0, y0 + boxH * 0.72f, subtitlePaint)
                val inputLeft = x0 + 24f
                val checkWidth = 42f
                val inputRight = (x0 + colW - checkWidth - 4f).coerceAtLeast(inputLeft + 40f)
                canvas.drawRoundRect(inputLeft, y0, inputRight, y0 + boxH, 3f, 3f, boxStrokePaint)
                // Mini teacher grade boxes for open questions: [ ✓ ] [ x ]
                val chkX = inputRight + 6f
                canvas.drawRect(chkX, y0 + 2f, chkX + 14f, y0 + boxH - 2f, boxStrokePaint)
                canvas.drawText("✓", chkX + 4f, y0 + boxH * 0.72f, smallHintPaint)
                canvas.drawRect(chkX + 18f, y0 + 2f, chkX + 32f, y0 + boxH - 2f, boxStrokePaint)
                canvas.drawText("✗", chkX + 22f, y0 + boxH * 0.72f, smallHintPaint)
            }
        }

        pdf.finishPage(page)
        FileOutputStream(outFile).use { pdf.writeTo(it) }
        pdf.close()
        return outFile
    }

    // --- 3. REPORT DATA BUILDER & EXCEL (.xlsx) + PDF EXPORTERS ---

    data class TabularReport(
        val title: String,
        val subtitle: String,
        val headers: List<String>,
        val rows: List<List<String>>,
        val footerSummary: String
    )

    fun buildReportData(
        kind: ReportKind,
        analyticsList: List<StudentAnalytics>,
        students: List<StudentRecord>,
        attendance: List<AttendanceRecord>,
        homework: List<HomeworkRecord>,
        attempts: List<TestAttempt>,
        payments: List<PaymentRecord>,
        rasch: RaschAnalysisResult?,
        monthKey: String
    ): TabularReport {
        val nf = NumberFormat.getNumberInstance(Locale("uz", "UZ"))
        return when (kind) {
            ReportKind.JURNAL -> buildJournalReportData(
                groupName = "Barcha guruhlar",
                monthKey = monthKey,
                students = students,
                analyticsList = analyticsList,
                attendance = attendance,
                homework = homework
            )

            ReportKind.OQUVCHILAR -> TabularReport(
                title = kind.titleUz,
                subtitle = "Jami o'quvchilar: ${students.size}",
                headers = listOf("Ism-familiya", "Guruh", "Fan", "Telefon", "Oylik to'lov"),
                rows = students.map {
                    listOf(it.fullName, it.groupName, it.subject, it.phone, "${nf.format(it.netMonthlyFee().toLong())} so'm")
                },
                footerSummary = "Ro'yxatdagi jami o'quvchilar: ${students.size} nafar"
            )

            ReportKind.DAVOMAT -> TabularReport(
                title = kind.titleUz,
                subtitle = "Davr: $monthKey",
                headers = listOf("O'quvchi", "Davomat %", "Keldi", "Kechikdi", "Kelmadi"),
                rows = analyticsList.map {
                    listOf(
                        it.student.fullName,
                        String.format(Locale.US, "%.1f%%", it.attendancePercent),
                        it.presentCount.toString(),
                        it.lateCount.toString(),
                        it.absentCount.toString()
                    )
                },
                footerSummary = "Jami qaydlar: ${attendance.size} ta"
            )

            ReportKind.VAZIFALAR -> TabularReport(
                title = kind.titleUz,
                subtitle = "Bajarilish va tayyorgarlik tahlili",
                headers = listOf("O'quvchi", "Bajarish %", "Tayyorgarlik", "Vazifalar soni"),
                rows = analyticsList.map { a ->
                    val count = homework.count { it.studentId == a.student.id }
                    listOf(
                        a.student.fullName,
                        String.format(Locale.US, "%.1f%%", a.homeworkCompletionPercent),
                        String.format(Locale.US, "%.0f/100", a.averageReadinessScore),
                        count.toString()
                    )
                },
                footerSummary = "Jami baholangan vazifalar: ${homework.size} ta"
            )

            ReportKind.TESTLAR -> TabularReport(
                title = kind.titleUz,
                subtitle = "Onlayn va Qog'oz (OMR) natijalari",
                headers = listOf("Test", "O'quvchi", "Usul", "To'g'ri/Xato", "Foiz"),
                rows = attempts.map { att ->
                    val name = students.firstOrNull { it.id == att.studentId }?.fullName ?: att.studentId
                    listOf(att.testTitle, name, att.modeEnum().labelUz, "${att.correctCount}/${att.wrongCount}", String.format(Locale.US, "%.1f%%", att.percentage))
                },
                footerSummary = "Jami test topshiriqlari: ${attempts.size} ta"
            )

            ReportKind.RASCH -> TabularReport(
                title = kind.titleUz,
                subtitle = rasch?.testTitle ?: "Tanlangan test",
                headers = listOf("O'quvchi", "Ball", "Theta", "SE", "Infit/Outfit"),
                rows = rasch?.persons?.map {
                    listOf(
                        it.studentName,
                        "${it.rawScore}/${it.totalItems}",
                        String.format(Locale.US, "%.2f", it.theta),
                        String.format(Locale.US, "%.2f", it.standardError),
                        String.format(Locale.US, "%.2f / %.2f", it.infitMnsq, it.outfitMnsq)
                    )
                } ?: emptyList(),
                footerSummary = if (rasch?.isReliable == true) "Statistik ishonchli (JMLE)" else "Ogohlantirish: Ma'lumot kam"
            )

            ReportKind.REYTING -> TabularReport(
                title = kind.titleUz,
                subtitle = "Umumiy rivojlanish reytingi",
                headers = listOf("#", "O'quvchi", "Test %", "Davomat %", "Vazifa %", "Reyting"),
                rows = analyticsList.sortedByDescending { it.overallRatingScore }.mapIndexed { i, a ->
                    listOf(
                        "${i + 1}",
                        a.student.fullName,
                        String.format(Locale.US, "%.1f%%", a.averageTestPercent),
                        String.format(Locale.US, "%.1f%%", a.attendancePercent),
                        String.format(Locale.US, "%.1f%%", a.homeworkCompletionPercent),
                        String.format(Locale.US, "%.1f", a.overallRatingScore)
                    )
                },
                footerSummary = "Eng yuqori ball: ${analyticsList.maxOfOrNull { it.overallRatingScore }?.let { String.format(Locale.US, "%.1f", it) } ?: "0"}"
            )

            ReportKind.OYLIK_TOLOVLAR -> {
                val monthPays = payments.filter { it.monthKey == monthKey }
                TabularReport(
                    title = kind.titleUz,
                    subtitle = "Oy: $monthKey",
                    headers = listOf("O'quvchi", "Sana", "Turi", "To'landi", "Qarzdorlik"),
                    rows = monthPays.map {
                        listOf(it.studentName, it.paymentDate, it.typeEnum().labelUz, nf.format(it.paidAmount.toLong()), nf.format(it.debtAmount.toLong()))
                    },
                    footerSummary = "Jami tushum: ${nf.format(monthPays.sumOf { it.paidAmount }.toLong())} so'm"
                )
            }

            ReportKind.QARZDORLAR -> {
                val debtors = analyticsList.filter { it.currentMonthDebt > 0.0 }
                TabularReport(
                    title = kind.titleUz,
                    subtitle = "Oy: $monthKey",
                    headers = listOf("O'quvchi", "Telefon", "Belgilangan", "To'langan", "Qarzdorlik"),
                    rows = debtors.map {
                        listOf(
                            it.student.fullName,
                            it.student.parentPhone.ifBlank { it.student.phone },
                            nf.format(it.currentMonthDue.toLong()),
                            nf.format(it.currentMonthPaid.toLong()),
                            nf.format(it.currentMonthDebt.toLong())
                        )
                    },
                    footerSummary = "Jami qarzdorlar: ${debtors.size} ta | Summa: ${nf.format(debtors.sumOf { it.currentMonthDebt }.toLong())} so'm"
                )
            }

            ReportKind.UMUMIY_MOLIYA -> {
                val totalDue = analyticsList.sumOf { it.currentMonthDue }
                val totalPaid = analyticsList.sumOf { it.currentMonthPaid }
                val totalDebt = analyticsList.sumOf { it.currentMonthDebt }
                TabularReport(
                    title = kind.titleUz,
                    subtitle = "Oy: $monthKey",
                    headers = listOf("Ko'rsatkich", "Qiymat"),
                    rows = listOf(
                        listOf("Jami kutilayotgan tushum", "${nf.format(totalDue.toLong())} so'm"),
                        listOf("To'langan summa", "${nf.format(totalPaid.toLong())} so'm"),
                        listOf("Qolgan qarzdorlik", "${nf.format(totalDebt.toLong())} so'm"),
                        listOf("Yig'im foizi", if (totalDue > 0) String.format(Locale.US, "%.1f%%", (totalPaid / totalDue) * 100.0) else "0%")
                    ),
                    footerSummary = "Moliyaviy yakun: $monthKey"
                )
            }
        }
    }

    fun buildJournalReportData(
        groupName: String,
        monthKey: String,
        students: List<StudentRecord>,
        analyticsList: List<StudentAnalytics>,
        attendance: List<AttendanceRecord>,
        homework: List<HomeworkRecord>
    ): TabularReport {
        val studentIds = students.map { it.id }.toSet()
        val monthDates = (
            attendance.filter { it.studentId in studentIds && it.date.startsWith(monthKey) }.map { it.date } +
                homework.filter { it.studentId in studentIds && it.assignedDate.startsWith(monthKey) }.map { it.assignedDate }
            ).distinct().sorted()

        val activeDates = if (monthDates.isNotEmpty()) monthDates else listOf("$monthKey-01")
        val attLookup = attendance
            .filter { it.studentId in studentIds && it.date.startsWith(monthKey) }
            .associateBy { "${it.studentId}|${it.date}" }
        val hwLookup = homework
            .filter { it.studentId in studentIds && it.assignedDate.startsWith(monthKey) }
            .groupBy { "${it.studentId}|${it.assignedDate}" }
            .mapValues { (_, list) -> list.maxByOrNull { it.updatedAtEpoch } }
        val analyticsById = analyticsList.associateBy { it.student.id }

        val headers = buildList {
            add("#")
            add("O'quvchi")
            add("Guruh")
            activeDates.forEach { d -> add(d.takeLast(5)) }
            add("O'rt. ball")
            add("Davomat %")
        }

        val rows = students.mapIndexed { idx, st ->
            val stuScores = mutableListOf<Long>()
            val dateCells = activeDates.map { d ->
                val att = attLookup["${st.id}|$d"]
                val hw = hwLookup["${st.id}|$d"]
                val attCode = when (att?.statusEnum()) {
                    AttendanceStatus.KELDI -> "K"
                    AttendanceStatus.KECHIKDI -> "Kch"
                    AttendanceStatus.KELMADI -> "Y"
                    AttendanceStatus.SABABLI -> "S"
                    null -> ""
                }
                if (hw != null) stuScores.add(hw.readinessScore)
                when {
                    attCode.isNotBlank() && hw != null -> "$attCode/${hw.readinessScore}"
                    hw != null -> "${hw.readinessScore}"
                    attCode.isNotBlank() -> attCode
                    else -> "—"
                }
            }
            val avgScore = if (stuScores.isNotEmpty()) String.format(Locale.US, "%.1f", stuScores.average()) else "—"
            val attPct = analyticsById[st.id]?.attendancePercent?.let { String.format(Locale.US, "%.0f%%", it) } ?: "—"
            listOf("${idx + 1}", st.fullName, st.groupName) + dateCells + listOf(avgScore, attPct)
        }

        return TabularReport(
            title = "Elektron jurnal ($monthKey)",
            subtitle = "Guruh: $groupName • O'quvchilar: ${students.size} • Sanalar: ${activeDates.size}",
            headers = headers,
            rows = rows,
            footerSummary = "Jami ${students.size} o'quvchi, ${activeDates.size} ta dars sanasi ($monthKey)"
        )
    }

    fun sampleTestTemplateCsv(): String = """
        Savol,A,B,C,D,Javob
        2 + 2 * 2 nechiga teng?,4,6,8,10,B
        O'zbekiston poytaxti qaysi shahar?,Samarqand,Buxoro,Toshkent,Xiva,C
        10 ning kvadrati nechiga teng?,OCHIQ,100,,,
    """.trimIndent()


    fun exportReportPdf(context: Context, report: TabularReport): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = report.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(28)
        val outFile = File(dir, "${safeName}.pdf")

        val cols = report.headers.size.coerceAtLeast(1)
        val landscape = cols > 6
        val pageWidth = if (landscape) 842 else 595
        val pageHeight = if (landscape) 595 else 842
        val pdf = PdfDocument()

        val headerBg = Paint().apply { color = Color.parseColor("#1565C0") }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#DBEAFE")
            textSize = 11f
        }
        val thBg = Paint().apply { color = Color.parseColor("#EFF6FF") }
        val thPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E3A8A")
            textSize = if (cols > 10) 8.5f else 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = if (cols > 10) 8.2f else 9.5f
        }
        val linePaint = Paint().apply { color = Color.parseColor("#CBD5E1"); strokeWidth = 0.8f }

        val colWidth = (pageWidth - 64f) / cols
        val maxChars = (colWidth / 5.4f).toInt().coerceIn(5, 22)
        val rowsPerPage = if (landscape) 18 else 26
        val chunks = if (report.rows.isEmpty()) listOf(emptyList()) else report.rows.chunked(rowsPerPage)

        chunks.forEachIndexed { pageIdx, pageRows ->
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIdx + 1).create()
            val page = pdf.startPage(pageInfo)
            val canvas: Canvas = page.canvas

            canvas.drawRect(0f, 0f, pageWidth.toFloat(), 76f, headerBg)
            canvas.drawText("TA'LIM NAZORATI — ${report.title}", 32f, 34f, titlePaint)
            canvas.drawText("${report.subtitle}   |   Sahifa ${pageIdx + 1}/${chunks.size}", 32f, 56f, subPaint)

            var y = 100f
            canvas.drawRect(32f, y - 16f, pageWidth - 32f, y + 8f, thBg)
            report.headers.forEachIndexed { cIdx, h ->
                canvas.drawText(h.take(maxChars), 34f + cIdx * colWidth, y, thPaint)
            }
            y += 22f

            pageRows.forEach { row ->
                row.forEachIndexed { cIdx, valStr ->
                    canvas.drawText(valStr.take(maxChars), 34f + cIdx * colWidth, y, cellPaint)
                }
                canvas.drawLine(32f, y + 6f, pageWidth - 32f, y + 6f, linePaint)
                y += 22f
            }

            if (pageIdx == chunks.lastIndex) {
                canvas.drawText(report.footerSummary, 32f, pageHeight - 36f, thPaint)
            }

            pdf.finishPage(page)
        }

        FileOutputStream(outFile).use { pdf.writeTo(it) }
        pdf.close()
        return outFile
    }

    /**
     * Generates a genuine OOXML .xlsx Excel workbook file.
     */
    fun exportReportXlsx(context: Context, report: TabularReport): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = report.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(28)
        val outFile = File(dir, "${safeName}.xlsx")

        val allRows = buildList {
            add(listOf(report.title, report.subtitle))
            add(report.headers)
            addAll(report.rows)
            add(listOf(report.footerSummary))
        }

        val sharedStrings = mutableListOf<String>()
        val stringIndex = mutableMapOf<String, Int>()
        fun intern(s: String): Int = stringIndex.getOrPut(s) {
            sharedStrings.add(s)
            sharedStrings.lastIndex
        }

        val sheetXml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
            allRows.forEachIndexed { rIdx, row ->
                val rNum = rIdx + 1
                append("""<row r="$rNum">""")
                row.forEachIndexed { cIdx, cell ->
                    val colLetter = toExcelColumnLetter(cIdx)
                    val sIdx = intern(cell)
                    append("""<c r="$colLetter$rNum" t="s"><v>$sIdx</v></c>""")
                }
                append("</row>")
            }
            append("</sheetData></worksheet>")
        }

        val sharedStringsXml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" count="${sharedStrings.size}" uniqueCount="${sharedStrings.size}">""")
            sharedStrings.forEach { s ->
                val esc = s
                    .replace("&", "&amp;")
                    .replace("<", "&lt;")
                    .replace(">", "&gt;")
                    .replace("\"", "&quot;")
                    .replace("'", "&apos;")
                append("<si><t>$esc</t></si>")
            }
            append("</sst>")
        }

        ZipOutputStream(FileOutputStream(outFile)).use { zip ->
            fun addEntry(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            addEntry(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                  <Default Extension="xml" ContentType="application/xml"/>
                  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
                  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
                  <Override PartName="/xl/sharedStrings.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sharedStrings+xml"/>
                </Types>""".trimIndent()
            )
            addEntry(
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
                </Relationships>""".trimIndent()
            )
            addEntry(
                "xl/workbook.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                  <sheets><sheet name="Hisobot" sheetId="1" r:id="rId1"/></sheets>
                </workbook>""".trimIndent()
            )
            addEntry(
                "xl/_rels/workbook.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
                  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/sharedStrings" Target="sharedStrings.xml"/>
                </Relationships>""".trimIndent()
            )
            addEntry("xl/sharedStrings.xml", sharedStringsXml)
            addEntry("xl/worksheets/sheet1.xml", sheetXml)
        }

        return outFile
    }

    fun toExcelColumnLetter(zeroBasedIndex: Int): String {
        var n = zeroBasedIndex + 1
        val sb = StringBuilder()
        while (n > 0) {
            val rem = (n - 1) % 26
            sb.append(('A'.code + rem).toChar())
            n = (n - 1) / 26
        }
        return sb.reverse().toString()
    }
}
