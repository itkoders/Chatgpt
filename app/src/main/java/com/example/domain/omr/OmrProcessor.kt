package com.example.domain.omr

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import com.example.domain.model.OmrNormalizedBounds
import com.example.domain.model.OmrQuestionDetection
import com.example.domain.model.OmrScanResult
import kotlin.math.max
import kotlin.math.min

/**
 * Optical Mark Recognition (OMR) & EvalBee-style Answer Key engine.
 * Single source of truth for A4 OMR Blanka bubble coordinates (A-D or A-E, up to 60 Yopiq
 * + optional Ochiq written boxes), fiducial corner alignment, and normalized UI overlay geometry.
 */
object OmrProcessor {

    private val ALL_OPTIONS = listOf("A", "B", "C", "D", "E")

    data class OmrBubbleRowGeometry(
        val questionIndex: Int,
        val centerXByOption: Map<String, Float>,
        val numberLabelX: Float,
        val centerY: Float,
        val radius: Float
    )

    data class OmrSheetLayout(
        val rows: List<OmrBubbleRowGeometry>,
        val optionLabels: List<String>,
        val twoColumns: Boolean,
        val rowsPerColumn: Int,
        val openSectionTopY: Float,
        val openSectionBottomY: Float
    )

    fun optionsForCount(optionCount: Int): List<String> =
        ALL_OPTIONS.take(optionCount.coerceIn(4, 5))

    /**
     * Computes exact bubble centers inside the fiducial-bounded sheet rectangle.
     * Both [DocumentImportExportEngine] (PDF generator) and [OmrProcessor] (scanner)
     * use this method so print & scan geometry match identically.
     */
    fun computeSheetLayout(
        boundsLeft: Float,
        boundsTop: Float,
        boundsWidth: Float,
        boundsHeight: Float,
        closedQuestionCount: Int,
        optionCount: Int = 4,
        hasOpenSection: Boolean = false
    ): OmrSheetLayout {
        val safeQuestions = closedQuestionCount.coerceIn(1, 60)
        val safeOptions = optionsForCount(optionCount)
        val twoColumns = safeQuestions > 20
        val rowsPerCol = if (twoColumns) (safeQuestions + 1) / 2 else safeQuestions

        val gridTop = boundsTop + boundsHeight * 0.21f
        val gridHeight = if (hasOpenSection) boundsHeight * 0.54f else boundsHeight * 0.72f
        val rowStep = gridHeight / max(rowsPerCol, 1)

        val rows = ArrayList<OmrBubbleRowGeometry>(safeQuestions)
        for (qIdx in 0 until safeQuestions) {
            val col = if (twoColumns && qIdx >= rowsPerCol) 1 else 0
            val row = if (twoColumns && qIdx >= rowsPerCol) qIdx - rowsPerCol else qIdx

            val colStartX = if (!twoColumns) {
                boundsLeft + boundsWidth * 0.22f
            } else if (col == 0) {
                boundsLeft + boundsWidth * 0.11f
            } else {
                boundsLeft + boundsWidth * 0.56f
            }
            val colSpanX = if (!twoColumns) boundsWidth * 0.58f else boundsWidth * 0.35f
            val cy = gridTop + (row + 0.5f) * rowStep
            val radius = minOf(
                rowStep * 0.34f,
                colSpanX / (safeOptions.size * 3.05f)
            ).coerceAtLeast(3.5f)

            val centers = LinkedHashMap<String, Float>(safeOptions.size)
            safeOptions.forEachIndexed { optIdx, label ->
                centers[label] = colStartX + (optIdx + 0.5f) * (colSpanX / safeOptions.size.toFloat())
            }
            val labelX = colStartX - radius * 2.2f
            rows += OmrBubbleRowGeometry(
                questionIndex = qIdx + 1,
                centerXByOption = centers,
                numberLabelX = labelX,
                centerY = cy,
                radius = radius
            )
        }

        return OmrSheetLayout(
            rows = rows,
            optionLabels = safeOptions,
            twoColumns = twoColumns,
            rowsPerColumn = rowsPerCol,
            openSectionTopY = boundsTop + boundsHeight * 0.77f,
            openSectionBottomY = boundsTop + boundsHeight * 0.96f
        )
    }

    fun processBitmap(
        bitmap: Bitmap,
        questionCount: Int,
        optionCount: Int = 4,
        hasOpenSection: Boolean = false
    ): OmrScanResult {
        val safeQuestions = questionCount.coerceIn(1, 60)
        val safeOptCount = optionCount.coerceIn(4, 5)
        val scaledWidth = 640
        val scaledHeight = ((bitmap.height.toFloat() / bitmap.width.coerceAtLeast(1)) * scaledWidth)
            .toInt().coerceIn(480, 1280)
        val working = Bitmap.createScaledBitmap(bitmap, scaledWidth, scaledHeight, true)

        val pixels = IntArray(scaledWidth * scaledHeight)
        working.getPixels(pixels, 0, scaledWidth, 0, 0, scaledWidth, scaledHeight)

        val gray = FloatArray(pixels.size) { idx ->
            val c = pixels[idx]
            0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)
        }

        return processLuminance(
            gray = gray,
            scaledWidth = scaledWidth,
            scaledHeight = scaledHeight,
            questionCount = safeQuestions,
            optionCount = safeOptCount,
            hasOpenSection = hasOpenSection
        )
    }

    internal fun processLuminance(
        gray: FloatArray,
        scaledWidth: Int,
        scaledHeight: Int,
        questionCount: Int,
        optionCount: Int = 4,
        hasOpenSection: Boolean = false
    ): OmrScanResult {
        val safeQuestions = questionCount.coerceIn(1, 60)
        val safeOptCount = optionCount.coerceIn(4, 5)
        val bounds = detectSheetBounds(gray, scaledWidth, scaledHeight)
        val layout = computeSheetLayout(
            boundsLeft = bounds.left,
            boundsTop = bounds.top,
            boundsWidth = bounds.width,
            boundsHeight = bounds.height,
            closedQuestionCount = safeQuestions,
            optionCount = safeOptCount,
            hasOpenSection = hasOpenSection
        )

        val detections = mutableListOf<OmrQuestionDetection>()

        for (rowGeom in layout.rows) {
            val centerY = rowGeom.centerY.toInt().coerceIn(2, scaledHeight - 3)
            val radius = max(4, rowGeom.radius.toInt())

            // Measure clean white paper luma just right of the last option bubble and between rows
            val lastX = rowGeom.centerXByOption.values.maxOrNull() ?: (bounds.left + bounds.width * 0.5f)
            val rightBgX = (lastX + radius * 2.1f).toInt().coerceIn(2, scaledWidth - 3)
            val upperBgY = (centerY - radius * 1.8f).toInt().coerceIn(2, scaledHeight - 3)
            val lumaRight = sampleRegionMean(gray, scaledWidth, scaledHeight, rightBgX, centerY, radius)
            val lumaUp = sampleRegionMean(gray, scaledWidth, scaledHeight, rightBgX, upperBgY, radius)
            val bgLuma = max(lumaRight, lumaUp).coerceAtLeast(90f)

            val scores = LinkedHashMap<String, Float>(layout.optionLabels.size)
            val normXs = LinkedHashMap<String, Float>(layout.optionLabels.size)

            layout.optionLabels.forEach { label ->
                val rawBx = rowGeom.centerXByOption[label] ?: 0f
                val bx = rawBx.toInt().coerceIn(2, scaledWidth - 3)
                val bubbleLuma = sampleRegionMean(gray, scaledWidth, scaledHeight, bx, centerY, radius)
                val darkness = ((bgLuma - bubbleLuma) / bgLuma).coerceIn(0f, 1f)
                scores[label] = darkness
                normXs[label] = (rawBx / scaledWidth.toFloat()).coerceIn(0f, 1f)
            }

            val sorted = scores.entries.sortedByDescending { it.value }
            val top1 = sorted[0]
            val top2 = sorted.getOrNull(1)

            val fillThreshold = 0.17f
            val ambiguityMargin = 0.065f

            val (detected, uncertain, reason) = when {
                top1.value < fillThreshold -> Triple(
                    null,
                    true,
                    "Belgi aniqlanmadi (bo'sh yoki xira)"
                )
                top2 != null && top2.value >= fillThreshold && (top1.value - top2.value) < ambiguityMargin -> Triple(
                    top1.key,
                    true,
                    "Ikki variant belgilangan yoki noaniq (${top1.key}/${top2.key})"
                )
                else -> Triple(
                    top1.key,
                    false,
                    "Aniq belgilangan (${(top1.value * 100).toInt()}%)"
                )
            }

            detections += OmrQuestionDetection(
                questionIndex = rowGeom.questionIndex,
                detectedOption = detected,
                optionConfidences = scores,
                uncertain = uncertain,
                reasonUz = reason,
                rowNormalizedY = (rowGeom.centerY / scaledHeight.toFloat()).coerceIn(0f, 1f),
                optionNormalizedXs = normXs,
                radiusNormalized = (rowGeom.radius / scaledWidth.toFloat()).coerceIn(0.008f, 0.06f)
            )
        }

        val uncertainCount = detections.count { it.uncertain }
        val summary = if (uncertainCount == 0) {
            "Barcha $safeQuestions ta yopiq savol (${layout.optionLabels.joinToString("/")}) aniq o'qildi."
        } else {
            "$safeQuestions ta savoldan $uncertainCount tasida noaniq belgi topildi. Tasdiqlang."
        }

        return OmrScanResult(
            detections = detections,
            uncertainCount = uncertainCount,
            previewSummaryUz = summary,
            optionCount = safeOptCount,
            sheetBounds = OmrNormalizedBounds(
                left = (bounds.left / scaledWidth.toFloat()).coerceIn(0f, 1f),
                top = (bounds.top / scaledHeight.toFloat()).coerceIn(0f, 1f),
                width = (bounds.width / scaledWidth.toFloat()).coerceIn(0f, 1f),
                height = (bounds.height / scaledHeight.toFloat()).coerceIn(0f, 1f)
            ),
            imageWidth = scaledWidth,
            imageHeight = scaledHeight
        )
    }

    /**
     * Parses pasted EvalBee-style answer keys such as:
     * "ABCDA..." or "1-A, 2-B, 3-C" or "1. A\n2. B"
     */
    fun parseAnswerKeyString(
        raw: String,
        expectedCount: Int,
        optionCount: Int = 4
    ): List<String> {
        val allowed = optionsForCount(optionCount).toSet()
        val cleaned = raw.trim().uppercase()
        if (cleaned.isEmpty()) return List(expectedCount.coerceAtLeast(1)) { "A" }

        // Check if format contains numbered pairs like "1-A", "2:B", "3.C"
        val numberedMatches = Regex("(\\d+)\\s*[-.:)]\\s*([A-E])").findAll(cleaned).toList()
        if (numberedMatches.isNotEmpty()) {
            val map = mutableMapOf<Int, String>()
            numberedMatches.forEach { m ->
                val qNum = m.groupValues[1].toIntOrNull()
                val letter = m.groupValues[2]
                if (qNum != null && letter in allowed) {
                    map[qNum] = letter
                }
            }
            val size = maxOf(expectedCount, map.keys.maxOrNull() ?: expectedCount).coerceIn(1, 60)
            return (1..size).map { idx -> map[idx] ?: "A" }
        }

        // Otherwise extract all valid letters A..E in sequence
        val letters = cleaned.mapNotNull { ch ->
            val s = ch.toString()
            if (s in allowed) s else null
        }
        val size = expectedCount.coerceIn(1, 60)
        return (0 until size).map { idx -> letters.getOrNull(idx) ?: "A" }
    }

    /**
     * Generates a realistic filled A4-proportioned OMR bitmap for instant in-app EvalBee scanner demo/testing.
     */
    fun generateSampleFilledBitmap(
        questionCount: Int,
        optionCount: Int = 4,
        selectedAnswers: List<String>,
        hasOpenSection: Boolean = false
    ): Bitmap {
        val w = 720
        val h = 1018
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)

        val blackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; style = Paint.Style.FILL }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            style = Paint.Style.STROKE
            strokeWidth = 2.2f
        }
        val fillBubblePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            style = Paint.Style.FILL
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            textSize = 14f
        }
        val bubbleLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            textSize = 11f
            textAlign = Paint.Align.CENTER
        }

        val margin = 34f
        val marker = 22f
        canvas.drawRect(margin, margin, margin + marker, margin + marker, blackPaint)
        canvas.drawRect(w - margin - marker, margin, w - margin, margin + marker, blackPaint)
        canvas.drawRect(margin, h - margin - marker, margin + marker, h - margin, blackPaint)
        canvas.drawRect(w - margin - marker, h - margin - marker, w - margin, h - margin, blackPaint)

        val boundsLeft = margin + marker / 2f
        val boundsTop = margin + marker / 2f
        val boundsWidth = (w - margin - marker / 2f) - boundsLeft
        val boundsHeight = (h - margin - marker / 2f) - boundsTop

        canvas.drawText("EVALBEE NAMUNA OMR VARAQA", boundsLeft + 34f, boundsTop + 28f, textPaint)
        canvas.drawText("Yopiq savollar: $questionCount ta (${optionsForCount(optionCount).joinToString("/")})", boundsLeft + 34f, boundsTop + 54f, labelPaint)

        val layout = computeSheetLayout(
            boundsLeft = boundsLeft,
            boundsTop = boundsTop,
            boundsWidth = boundsWidth,
            boundsHeight = boundsHeight,
            closedQuestionCount = questionCount,
            optionCount = optionCount,
            hasOpenSection = hasOpenSection
        )

        layout.rows.forEachIndexed { idx, row ->
            canvas.drawText("${row.questionIndex}.", row.numberLabelX - 18f, row.centerY + 4f, labelPaint)
            val chosen = selectedAnswers.getOrNull(idx)?.trim()?.uppercase().orEmpty()
            layout.optionLabels.forEach { opt ->
                val cx = row.centerXByOption[opt] ?: return@forEach
                if (chosen == opt) {
                    canvas.drawCircle(cx, row.centerY, row.radius * 0.92f, fillBubblePaint)
                } else {
                    canvas.drawCircle(cx, row.centerY, row.radius, strokePaint)
                    canvas.drawText(opt, cx, row.centerY + 4f, bubbleLabelPaint)
                }
            }
        }

        return bmp
    }

    private data class SheetBounds(
        val left: Float,
        val top: Float,
        val width: Float,
        val height: Float
    )

    private fun detectSheetBounds(gray: FloatArray, w: Int, h: Int): SheetBounds {
        val qW = (w * 0.25f).toInt()
        val qH = (h * 0.22f).toInt()
        val tl = findDarkestCentroid(gray, w, h, 0, 0, qW, qH)
        val tr = findDarkestCentroid(gray, w, h, w - qW, 0, w, qH)
        val bl = findDarkestCentroid(gray, w, h, 0, h - qH, qW, h)
        val br = findDarkestCentroid(gray, w, h, w - qW, h - qH, w, h)

        val left = min(tl.first, bl.first).coerceIn(0f, w * 0.25f)
        val right = max(tr.first, br.first).coerceIn(w * 0.75f, w.toFloat())
        val top = min(tl.second, tr.second).coerceIn(0f, h * 0.22f)
        val bottom = max(bl.second, br.second).coerceIn(h * 0.78f, h.toFloat())

        val width = (right - left).coerceAtLeast(w * 0.6f)
        val height = (bottom - top).coerceAtLeast(h * 0.6f)
        return SheetBounds(left, top, width, height)
    }

    private fun findDarkestCentroid(
        gray: FloatArray,
        w: Int,
        h: Int,
        x0: Int,
        y0: Int,
        x1: Int,
        y1: Int
    ): Pair<Float, Float> {
        var sumX = 0L
        var sumY = 0L
        var count = 0
        val step = 2
        for (y in y0.coerceIn(0, h - 1) until y1.coerceIn(0, h) step step) {
            for (x in x0.coerceIn(0, w - 1) until x1.coerceIn(0, w) step step) {
                if (gray[y * w + x] < 90f) {
                    sumX += x
                    sumY += y
                    count++
                }
            }
        }
        return if (count >= 12) {
            (sumX.toFloat() / count) to (sumY.toFloat() / count)
        } else {
            ((x0 + x1) / 2f) to ((y0 + y1) / 2f)
        }
    }

    private fun sampleRegionMean(
        gray: FloatArray,
        w: Int,
        h: Int,
        cx: Int,
        cy: Int,
        r: Int
    ): Float {
        var sum = 0f
        var count = 0
        val rSq = r * r
        val minY = (cy - r).coerceIn(0, h - 1)
        val maxY = (cy + r).coerceIn(0, h - 1)
        val minX = (cx - r).coerceIn(0, w - 1)
        val maxX = (cx + r).coerceIn(0, w - 1)

        for (y in minY..maxY) {
            val dy = y - cy
            for (x in minX..maxX) {
                val dx = x - cx
                if (dx * dx + dy * dy <= rSq) {
                    sum += gray[y * w + x]
                    count++
                }
            }
        }
        return if (count > 0) sum / count else 255f
    }
}
