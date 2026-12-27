package ru.nya.nyeios.data.export

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import ru.nya.nyeios.data.AppLocale
import ru.nya.nyeios.data.model.WeekSchedule
import java.io.ByteArrayOutputStream

/**
 * Рендер расписания в A4 landscape PDF: шапка с группой и датами, таблица
 * «время × дни недели», перенос длинных строк, повтор заголовка таблицы и
 * пагинация строк при переполнении страницы.
 */
object SchedulePdfRenderer {

    private const val PAGE_WIDTH = 842
    private const val PAGE_HEIGHT = 595
    private const val MARGIN = 24f
    private const val TIME_COLUMN_WIDTH = 78f
    private const val TABLE_HEADER_HEIGHT = 30f
    private const val CELL_PADDING = 4f
    private const val SECTION_GAP = 1.5f
    private const val LESSON_GAP = 3f
    private const val FOOTER_HEIGHT = 14f

    private class LessonLayouts(
        val subject: StaticLayout,
        val details: StaticLayout?,
        val teacher: StaticLayout?
    )

    private class RowLayout(
        val time: StaticLayout,
        val cells: List<List<LessonLayouts>>,
        val height: Float
    )

    fun render(schedule: WeekSchedule): ByteArray {
        val table = SchedulePdfTableBuilder.build(schedule)
        val dayCount = table.dayColumns.size
        val contentWidth = PAGE_WIDTH - 2 * MARGIN
        val dayColWidth = if (dayCount > 0) {
            (contentWidth - TIME_COLUMN_WIDTH) / dayCount
        } else {
            contentWidth - TIME_COLUMN_WIDTH
        }

        val titlePaint = textPaint(17f, Typeface.BOLD, Color.BLACK)
        val subtitlePaint = textPaint(9.5f, Typeface.NORMAL, Color.rgb(70, 80, 95))
        val headerTextPaint = textPaint(8.5f, Typeface.BOLD, Color.WHITE)
        val headerDatePaint = textPaint(7.5f, Typeface.NORMAL, Color.rgb(214, 223, 235))
        val timeTextPaint = textPaint(7.5f, Typeface.BOLD, Color.rgb(25, 32, 44))
        val subjectPaint = textPaint(8f, Typeface.BOLD, Color.BLACK)
        val detailsPaint = textPaint(7f, Typeface.NORMAL, Color.rgb(45, 55, 70))
        val teacherPaint = textPaint(7f, Typeface.ITALIC, Color.rgb(55, 65, 80))
        val emptyPaint = textPaint(10f, Typeface.NORMAL, Color.rgb(110, 118, 128))
        val footerPaint = textPaint(7.5f, Typeface.NORMAL, Color.rgb(120, 128, 138))

        val headerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.rgb(38, 51, 69)
        }
        val timeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.rgb(240, 243, 247)
        }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.75f
            color = Color.rgb(155, 165, 178)
        }

        val rows = table.rows.map { row ->
            buildRowLayout(
                row = row,
                dayColWidth = dayColWidth,
                timeTextPaint = timeTextPaint,
                subjectPaint = subjectPaint,
                detailsPaint = detailsPaint,
                teacherPaint = teacherPaint
            )
        }

        val document = PdfDocument()
        try {
            val out = ByteArrayOutputStream()
            var pageNumber = 1
            var currentPage: PdfDocument.Page? = null
            var y = 0f
            var tableTop = 0f
            val bottomLimit = PAGE_HEIGHT - MARGIN - FOOTER_HEIGHT

            fun drawPageHeader(canvas: Canvas) {
                canvas.drawText(table.title, MARGIN, MARGIN + titlePaint.textSize, titlePaint)
                val subtitleBaseline = MARGIN + titlePaint.textSize + 13f
                if (table.subtitle.isNotEmpty()) {
                    canvas.drawText(table.subtitle, MARGIN, subtitleBaseline, subtitlePaint)
                }
                val headerTop = subtitleBaseline + 9f
                tableTop = headerTop
                canvas.drawRect(
                    MARGIN, headerTop,
                    MARGIN + contentWidth, headerTop + TABLE_HEADER_HEIGHT,
                    headerBgPaint
                )
                val headerCenterY = headerTop + TABLE_HEADER_HEIGHT / 2f
                val timeHeaderWidth = headerTextPaint.measureText(table.timeHeader)
                canvas.drawText(
                    table.timeHeader,
                    MARGIN + (TIME_COLUMN_WIDTH - timeHeaderWidth) / 2f,
                    headerCenterY + 3f,
                    headerTextPaint
                )
                table.dayColumns.forEachIndexed { index, column ->
                    val colLeft = MARGIN + TIME_COLUMN_WIDTH + index * dayColWidth
                    val colCenter = colLeft + dayColWidth / 2f
                    val titleWidth = headerTextPaint.measureText(column.title)
                    canvas.drawText(
                        column.title,
                        colCenter - titleWidth / 2f,
                        headerTop + 12f,
                        headerTextPaint
                    )
                    val dateWidth = headerDatePaint.measureText(column.date)
                    canvas.drawText(
                        column.date,
                        colCenter - dateWidth / 2f,
                        headerTop + 23f,
                        headerDatePaint
                    )
                }
                canvas.drawRect(
                    MARGIN, headerTop,
                    MARGIN + contentWidth, headerTop + TABLE_HEADER_HEIGHT,
                    linePaint
                )
                if (dayCount > 0) {
                    val timeRight = MARGIN + TIME_COLUMN_WIDTH
                    canvas.drawLine(timeRight, headerTop, timeRight, headerTop + TABLE_HEADER_HEIGHT, linePaint)
                    for (index in 1 until dayCount) {
                        val x = timeRight + index * dayColWidth
                        canvas.drawLine(x, headerTop, x, headerTop + TABLE_HEADER_HEIGHT, linePaint)
                    }
                }
                y = headerTop + TABLE_HEADER_HEIGHT
            }

            fun startPage() {
                val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
                val page = document.startPage(pageInfo)
                currentPage = page
                drawPageHeader(page.canvas)
            }

            fun finishPage() {
                val page = currentPage ?: return
                val footer = "${AppLocale.pick("Стр.", "Page")} $pageNumber"
                page.canvas.drawText(
                    footer,
                    PAGE_WIDTH - MARGIN - footerPaint.measureText(footer),
                    PAGE_HEIGHT - 12f,
                    footerPaint
                )
                document.finishPage(page)
                currentPage = null
                pageNumber++
            }

            startPage()
            if (table.rows.isEmpty()) {
                val canvas = currentPage!!.canvas
                val messageHeight = 34f
                canvas.drawRect(MARGIN, y, MARGIN + contentWidth, y + messageHeight, linePaint)
                val messageWidth = emptyPaint.measureText(table.emptyText)
                canvas.drawText(
                    table.emptyText,
                    MARGIN + (contentWidth - messageWidth) / 2f,
                    y + 21f,
                    emptyPaint
                )
            } else {
                for (row in rows) {
                    if (y + row.height > bottomLimit && y > tableTop + TABLE_HEADER_HEIGHT + 0.5f) {
                        finishPage()
                        startPage()
                    }
                    drawRow(
                        canvas = currentPage!!.canvas,
                        row = row,
                        rowTop = y,
                        rowHeight = row.height,
                        dayCount = dayCount,
                        dayColWidth = dayColWidth,
                        contentWidth = contentWidth,
                        timeBgPaint = timeBgPaint,
                        linePaint = linePaint
                    )
                    y += row.height
                }
            }
            finishPage()
            document.writeTo(out)
            return out.toByteArray()
        } finally {
            document.close()
        }
    }

    private fun buildRowLayout(
        row: SchedulePdfRow,
        dayColWidth: Float,
        timeTextPaint: TextPaint,
        subjectPaint: TextPaint,
        detailsPaint: TextPaint,
        teacherPaint: TextPaint
    ): RowLayout {
        val timeLayout = buildLayout(
            text = row.time,
            paint = timeTextPaint,
            width = TIME_COLUMN_WIDTH - 2 * CELL_PADDING
        )
        val cellLayouts = row.cells.map { lessons ->
            lessons.map { lesson ->
                LessonLayouts(
                    subject = buildLayout(
                        text = lesson.subject,
                        paint = subjectPaint,
                        width = dayColWidth - 2 * CELL_PADDING
                    ),
                    details = lesson.details.takeIf { it.isNotEmpty() }?.let { details ->
                        buildLayout(
                            text = details,
                            paint = detailsPaint,
                            width = dayColWidth - 2 * CELL_PADDING
                        )
                    },
                    teacher = lesson.teacher.takeIf { it.isNotEmpty() }?.let { teacher ->
                        buildLayout(
                            text = teacher,
                            paint = teacherPaint,
                            width = dayColWidth - 2 * CELL_PADDING
                        )
                    }
                )
            }
        }
        val maxCellHeight = cellLayouts.maxOfOrNull { lessons ->
            if (lessons.isEmpty()) 0f else {
                lessons.sumOf { lessonHeight(it).toDouble() }.toFloat() +
                    LESSON_GAP * (lessons.size - 1)
            }
        } ?: 0f
        val contentHeight = maxOf(timeLayout.height.toFloat(), maxCellHeight)
        return RowLayout(
            time = timeLayout,
            cells = cellLayouts,
            height = (contentHeight + 2 * CELL_PADDING).coerceAtLeast(18f)
        )
    }

    private fun lessonHeight(lesson: LessonLayouts): Float {
        var height = lesson.subject.height.toFloat()
        lesson.details?.let { height += SECTION_GAP + it.height }
        lesson.teacher?.let { height += SECTION_GAP + it.height }
        return height
    }

    private fun drawRow(
        canvas: Canvas,
        row: RowLayout,
        rowTop: Float,
        rowHeight: Float,
        dayCount: Int,
        dayColWidth: Float,
        contentWidth: Float,
        timeBgPaint: Paint,
        linePaint: Paint
    ) {
        val rowBottom = rowTop + rowHeight
        val timeRight = MARGIN + TIME_COLUMN_WIDTH
        canvas.drawRect(MARGIN, rowTop, timeRight, rowBottom, timeBgPaint)

        val timeY = rowTop + maxOf(CELL_PADDING, (rowHeight - row.time.height) / 2f)
        drawClippedLayout(
            canvas,
            row.time,
            MARGIN,
            rowTop,
            timeRight,
            rowBottom,
            MARGIN + CELL_PADDING,
            timeY
        )

        for (dayIndex in 0 until dayCount) {
            val cellLeft = timeRight + dayIndex * dayColWidth
            val cellRight = cellLeft + dayColWidth
            var cursor = rowTop + CELL_PADDING
            val lessons = row.cells.getOrNull(dayIndex).orEmpty()
            for ((index, lesson) in lessons.withIndex()) {
                if (index > 0) cursor += LESSON_GAP
                drawClippedLayout(
                    canvas = canvas,
                    layout = lesson.subject,
                    clipLeft = cellLeft,
                    clipTop = rowTop,
                    clipRight = cellRight,
                    clipBottom = rowBottom,
                    x = cellLeft + CELL_PADDING,
                    y = cursor
                )
                cursor += lesson.subject.height
                lesson.details?.let { details ->
                    cursor += SECTION_GAP
                    drawClippedLayout(canvas, details, cellLeft, rowTop, cellRight, rowBottom, cellLeft + CELL_PADDING, cursor)
                    cursor += details.height
                }
                lesson.teacher?.let { teacher ->
                    cursor += SECTION_GAP
                    drawClippedLayout(canvas, teacher, cellLeft, rowTop, cellRight, rowBottom, cellLeft + CELL_PADDING, cursor)
                    cursor += teacher.height
                }
            }
        }

        canvas.drawRect(MARGIN, rowTop, MARGIN + contentWidth, rowBottom, linePaint)
        if (dayCount > 0) {
            canvas.drawLine(timeRight, rowTop, timeRight, rowBottom, linePaint)
            for (index in 1 until dayCount) {
                val x = timeRight + index * dayColWidth
                canvas.drawLine(x, rowTop, x, rowBottom, linePaint)
            }
        }
    }

    private fun drawClippedLayout(
        canvas: Canvas,
        layout: StaticLayout,
        clipLeft: Float,
        clipTop: Float,
        clipRight: Float,
        clipBottom: Float,
        x: Float,
        y: Float
    ) {
        canvas.save()
        canvas.clipRect(clipLeft + 0.5f, clipTop + 0.5f, clipRight - 0.5f, clipBottom - 0.5f)
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun buildLayout(text: String, paint: TextPaint, width: Float): StaticLayout =
        StaticLayout.Builder.obtain(
            text,
            0,
            text.length,
            paint,
            width.toInt().coerceAtLeast(1)
        )
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(false)
            .setLineSpacing(0f, 1f)
            .build()

    private fun textPaint(size: Float, style: Int, color: Int): TextPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            typeface = Typeface.create("sans-serif", style)
            this.color = color
        }
}
