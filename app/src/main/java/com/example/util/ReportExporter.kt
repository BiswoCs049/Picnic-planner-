package com.example.util

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.model.Expense
import com.example.data.model.ParticipantSummary
import com.example.data.model.Payment
import com.example.data.model.PaymentStatus
import com.example.data.model.PlanFinancialSummary
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class ReportType(val label: String, val description: String) {
    PARTICIPANT_LIST("Participant List", "All registered participants with balances"),
    PAID_PARTICIPANTS("Paid Participants", "Participants whose balances are fully settled"),
    PENDING_PARTICIPANTS("Pending & Partial", "Participants with outstanding balances"),
    PAYMENT_COLLECTION("Payment Collection", "Detailed ledger of collected payments"),
    EXPENSE_REPORT("Expense Report", "Categorized picnic expenses and payees"),
    PICNIC_SUMMARY("Picnic Financial Summary", "Per-picnic collection, expenses, and net fund")
}

enum class ExportFormat(val label: String, val extension: String, val mimeType: String) {
    PDF("PDF", "pdf", "application/pdf"),
    EXCEL("Excel (.xlsx)", "xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
    CSV("CSV", "csv", "text/csv")
}

data class ReportTable(
    val title: String,
    val subtitle: String,
    val headers: List<String>,
    val rows: List<List<String>>,
    val summaryLines: List<Pair<String, String>>
)

object ReportExporter {

    private val amountFormat = DecimalFormat("#,##0.00")

    fun formatMoney(currency: String, value: Double): String =
        "$currency${amountFormat.format(value)}"

    fun buildReportTable(
        type: ReportType,
        currency: String,
        workspaceName: String,
        picnicLabel: String,
        dateRangeLabel: String,
        participants: List<ParticipantSummary>,
        payments: List<Payment>,
        expenses: List<Expense>,
        planSummaries: List<PlanFinancialSummary>
    ): ReportTable {
        val subtitle = "$workspaceName • $picnicLabel • $dateRangeLabel"
        return when (type) {
            ReportType.PARTICIPANT_LIST -> {
                val totalPay = participants.sumOf { it.totalPayable }
                val totalPaid = participants.sumOf { it.totalPaid }
                val totalRem = participants.sumOf { it.remainingBalance }
                ReportTable(
                    title = "Participant Directory Report",
                    subtitle = subtitle,
                    headers = listOf("Name", "Phone", "Registered", "Payable", "Paid", "Balance", "Status"),
                    rows = participants.map { s ->
                        listOf(
                            s.participant.fullName,
                            s.participant.phone.ifBlank { "-" },
                            s.participant.registrationDate,
                            formatMoney(currency, s.totalPayable),
                            formatMoney(currency, s.totalPaid),
                            formatMoney(currency, s.remainingBalance),
                            s.aggregateStatus.label
                        )
                    },
                    summaryLines = listOf(
                        "Total Participants" to participants.size.toString(),
                        "Total Payable" to formatMoney(currency, totalPay),
                        "Total Collected" to formatMoney(currency, totalPaid),
                        "Total Pending" to formatMoney(currency, totalRem)
                    )
                )
            }

            ReportType.PAID_PARTICIPANTS -> {
                val paid = participants.filter { it.aggregateStatus == PaymentStatus.PAID && it.totalPayable > 0 }
                ReportTable(
                    title = "Settled / Paid Participants Report",
                    subtitle = subtitle,
                    headers = listOf("Name", "Phone", "Plans", "Total Paid", "Status"),
                    rows = paid.map { s ->
                        listOf(
                            s.participant.fullName,
                            s.participant.phone.ifBlank { "-" },
                            s.registrations.count { it.active }.toString(),
                            formatMoney(currency, s.totalPaid),
                            s.aggregateStatus.label
                        )
                    },
                    summaryLines = listOf(
                        "Paid Participants" to paid.size.toString(),
                        "Total Collected" to formatMoney(currency, paid.sumOf { it.totalPaid })
                    )
                )
            }

            ReportType.PENDING_PARTICIPANTS -> {
                val pending = participants.filter { it.remainingBalance > 0.009 }
                ReportTable(
                    title = "Pending & Partial Payments Report",
                    subtitle = subtitle,
                    headers = listOf("Name", "Phone", "Payable", "Paid", "Outstanding", "Status"),
                    rows = pending.map { s ->
                        listOf(
                            s.participant.fullName,
                            s.participant.phone.ifBlank { "-" },
                            formatMoney(currency, s.totalPayable),
                            formatMoney(currency, s.totalPaid),
                            formatMoney(currency, s.remainingBalance),
                            s.aggregateStatus.label
                        )
                    },
                    summaryLines = listOf(
                        "Pending Participants" to pending.size.toString(),
                        "Total Outstanding" to formatMoney(currency, pending.sumOf { it.remainingBalance })
                    )
                )
            }

            ReportType.PAYMENT_COLLECTION -> {
                val valid = payments.filter { !it.voided }
                ReportTable(
                    title = "Payment Collection Report",
                    subtitle = subtitle,
                    headers = listOf("Txn ID", "Date", "Participant", "Picnic Plan", "Method", "Amount", "Admin"),
                    rows = valid.map { p ->
                        listOf(
                            p.transactionCode,
                            p.paymentDate,
                            p.participantName,
                            p.picnicPlanName,
                            p.methodEnum.label,
                            formatMoney(currency, p.amount),
                            p.recordedByUsername
                        )
                    },
                    summaryLines = listOf(
                        "Transactions" to valid.size.toString(),
                        "Total Collection" to formatMoney(currency, valid.sumOf { it.amount })
                    )
                )
            }

            ReportType.EXPENSE_REPORT -> {
                ReportTable(
                    title = "Picnic Expense Report",
                    subtitle = subtitle,
                    headers = listOf("Date", "Title", "Category", "Picnic Plan", "Paid To", "Amount", "Admin"),
                    rows = expenses.map { e ->
                        listOf(
                            e.expenseDate,
                            e.title,
                            e.categoryEnum.label,
                            e.picnicPlanName,
                            e.paidTo.ifBlank { "-" },
                            formatMoney(currency, e.amount),
                            e.addedByUsername
                        )
                    },
                    summaryLines = listOf(
                        "Expense Entries" to expenses.size.toString(),
                        "Total Expenses" to formatMoney(currency, expenses.sumOf { it.amount })
                    )
                )
            }

            ReportType.PICNIC_SUMMARY -> {
                val col = planSummaries.sumOf { it.totalCollected }
                val exp = planSummaries.sumOf { it.totalExpenses }
                ReportTable(
                    title = "Picnic-Wise Financial Summary",
                    subtitle = subtitle,
                    headers = listOf("Picnic Plan", "Date", "Status", "People", "Collected", "Pending", "Expenses", "Net Fund"),
                    rows = planSummaries.map { s ->
                        listOf(
                            s.plan.name,
                            s.plan.picnicDate,
                            s.plan.statusEnum.label,
                            s.registrations.count { it.active }.toString(),
                            formatMoney(currency, s.totalCollected),
                            formatMoney(currency, s.totalPending),
                            formatMoney(currency, s.totalExpenses),
                            formatMoney(currency, s.remainingFund)
                        )
                    },
                    summaryLines = listOf(
                        "Picnic Plans" to planSummaries.size.toString(),
                        "Total Collected" to formatMoney(currency, col),
                        "Total Expenses" to formatMoney(currency, exp),
                        "Net Remaining Fund" to formatMoney(currency, col - exp)
                    )
                )
            }
        }
    }

    fun writeCsv(table: ReportTable, output: OutputStream) {
        val sb = StringBuilder()
        sb.appendLine(csvRow(listOf(table.title)))
        sb.appendLine(csvRow(listOf(table.subtitle)))
        sb.appendLine()
        sb.appendLine(csvRow(table.headers))
        table.rows.forEach { row -> sb.appendLine(csvRow(row)) }
        if (table.summaryLines.isNotEmpty()) {
            sb.appendLine()
            table.summaryLines.forEach { (k, v) -> sb.appendLine(csvRow(listOf(k, v))) }
        }
        output.write(sb.toString().toByteArray(Charsets.UTF_8))
        output.flush()
    }

    private fun csvRow(cells: List<String>): String =
        cells.joinToString(",") { cell ->
            val escaped = cell.replace("\"", "\"\"")
            "\"$escaped\""
        }

    fun writePdf(table: ReportTable, output: OutputStream) {
        val doc = PdfDocument()
        val pageWidth = 842
        val pageHeight = 595
        val margin = 36f
        val usableWidth = pageWidth - margin * 2

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(27, 67, 50)
            textSize = 18f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(82, 99, 88)
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val headerBgPaint = Paint().apply {
            color = Color.rgb(45, 106, 79)
            style = Paint.Style.FILL
        }
        val headerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val rowTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(26, 36, 30)
            textSize = 9f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val altRowPaint = Paint().apply {
            color = Color.rgb(245, 242, 234)
            style = Paint.Style.FILL
        }
        val dividerPaint = Paint().apply {
            color = Color.rgb(217, 212, 199)
            strokeWidth = 0.8f
        }
        val summaryLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(27, 67, 50)
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        val colCount = table.headers.size.coerceAtLeast(1)
        val colWidth = usableWidth / colCount
        val rowHeight = 22f
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas
        var y = margin + 16f

        fun drawPageHeader() {
            canvas.drawText(table.title, margin, y, titlePaint)
            y += 16f
            canvas.drawText(table.subtitle, margin, y, subtitlePaint)
            y += 10f
            canvas.drawText(
                "Generated ${SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())}",
                margin,
                y + 8f,
                subtitlePaint
            )
            y += 22f
            canvas.drawRect(margin, y, pageWidth - margin, y + rowHeight, headerBgPaint)
            table.headers.forEachIndexed { i, h ->
                val x = margin + i * colWidth + 4f
                canvas.drawText(truncateText(h, colWidth - 8f, headerTextPaint), x, y + 15f, headerTextPaint)
            }
            y += rowHeight
        }

        drawPageHeader()

        table.rows.forEachIndexed { idx, row ->
            if (y + rowHeight > pageHeight - margin - 40f) {
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = margin + 16f
                drawPageHeader()
            }
            if (idx % 2 == 1) {
                canvas.drawRect(margin, y, pageWidth - margin, y + rowHeight, altRowPaint)
            }
            row.forEachIndexed { i, cell ->
                val x = margin + i * colWidth + 4f
                canvas.drawText(truncateText(cell, colWidth - 8f, rowTextPaint), x, y + 14f, rowTextPaint)
            }
            canvas.drawLine(margin, y + rowHeight, pageWidth - margin, y + rowHeight, dividerPaint)
            y += rowHeight
        }

        if (table.summaryLines.isNotEmpty()) {
            y += 16f
            if (y + table.summaryLines.size * 18f > pageHeight - margin) {
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = margin + 20f
            }
            table.summaryLines.forEach { (k, v) ->
                canvas.drawText("$k: $v", margin, y, summaryLabelPaint)
                y += 16f
            }
        }

        doc.finishPage(page)
        doc.writeTo(output)
        doc.close()
        output.flush()
    }

    fun writeReceiptPdf(
        payment: Payment,
        workspaceName: String,
        currency: String,
        output: OutputStream
    ) {
        val doc = PdfDocument()
        val pageWidth = 420
        val pageHeight = 560
        val page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create())
        val canvas = page.canvas
        val margin = 28f

        val headerBg = Paint().apply {
            color = Color.rgb(27, 67, 50)
            style = Paint.Style.FILL
        }
        val whiteTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 18f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val whiteSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(216, 243, 220)
            textSize = 10.5f
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(82, 99, 88)
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(26, 36, 30)
            textSize = 12f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val amountPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(21, 128, 61)
            textSize = 24f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val divider = Paint().apply {
            color = Color.rgb(217, 212, 199)
            strokeWidth = 1f
        }

        canvas.drawRect(0f, 0f, pageWidth.toFloat(), 96f, headerBg)
        canvas.drawText(workspaceName, margin, 42f, whiteTitle)
        canvas.drawText("OFFICIAL PAYMENT RECEIPT", margin, 64f, whiteSub)
        canvas.drawText("Receipt #${payment.transactionCode}", margin, 80f, whiteSub)

        var y = 132f
        canvas.drawText("AMOUNT RECEIVED", margin, y, labelPaint)
        y += 28f
        canvas.drawText(formatMoney(currency, payment.amount), margin, y, amountPaint)
        y += 18f
        canvas.drawLine(margin, y, pageWidth - margin, y, divider)
        y += 24f

        val pairs = listOf(
            "Participant" to payment.participantName,
            "Picnic Plan" to payment.picnicPlanName,
            "Payment Date" to payment.paymentDate,
            "Payment Method" to payment.methodEnum.label,
            "Reference" to payment.reference.ifBlank { "N/A" },
            "Recorded By Admin" to payment.recordedByUsername,
            "Notes" to payment.description.ifBlank { "Picnic contribution payment" }
        )

        pairs.forEach { (k, v) ->
            canvas.drawText(k.uppercase(Locale.US), margin, y, labelPaint)
            y += 16f
            canvas.drawText(truncateText(v, pageWidth - margin * 2, valuePaint), margin, y, valuePaint)
            y += 24f
        }

        canvas.drawLine(margin, y, pageWidth - margin, y, divider)
        y += 22f
        canvas.drawText("Verified & recorded in Picnic Planner ledger.", margin, y, labelPaint)

        doc.finishPage(page)
        doc.writeTo(output)
        doc.close()
        output.flush()
    }

    /**
     * Generates a valid OOXML Excel (.xlsx) workbook using pure Kotlin ZipOutputStream.
     */
    fun writeXlsx(table: ReportTable, output: OutputStream) {
        val allRows = buildList {
            add(listOf(table.title))
            add(listOf(table.subtitle))
            add(emptyList())
            add(table.headers)
            addAll(table.rows)
            if (table.summaryLines.isNotEmpty()) {
                add(emptyList())
                table.summaryLines.forEach { (k, v) -> add(listOf(k, v)) }
            }
        }

        val sheetXml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
            append("<sheetData>")
            allRows.forEachIndexed { rIdx, row ->
                val rowNum = rIdx + 1
                append("""<row r="$rowNum">""")
                row.forEachIndexed { cIdx, cellVal ->
                    val colRef = columnRef(cIdx) + rowNum
                    val escaped = xmlEscape(cellVal)
                    val styleAttr = if (rIdx == 0 || rIdx == 3) """ s="1"""" else ""
                    append("""<c r="$colRef" t="inlineStr"$styleAttr><is><t>$escaped</t></is></c>""")
                }
                append("</row>")
            }
            append("</sheetData></worksheet>")
        }

        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>"""

        val rootRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

        val workbook = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets><sheet name="Report" sheetId="1" r:id="rId1"/></sheets>
</workbook>"""

        val workbookRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

        val styles = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="2">
    <font><sz val="11"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FF1B4332"/><name val="Calibri"/></font>
  </fonts>
  <fills count="2">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
  </fills>
  <borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="2">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/>
  </cellXfs>
</styleSheet>"""

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            fun addEntry(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            addEntry("[Content_Types].xml", contentTypes)
            addEntry("_rels/.rels", rootRels)
            addEntry("xl/workbook.xml", workbook)
            addEntry("xl/_rels/workbook.xml.rels", workbookRels)
            addEntry("xl/styles.xml", styles)
            addEntry("xl/worksheets/sheet1.xml", sheetXml)
        }
        output.write(baos.toByteArray())
        output.flush()
    }

    fun createShareableCacheFile(
        context: Context,
        filename: String,
        writer: (OutputStream) -> Unit
    ): Uri {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, filename)
        FileOutputStream(file).use(writer)
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    private fun columnRef(index: Int): String {
        var n = index
        val sb = StringBuilder()
        while (n >= 0) {
            sb.insert(0, ('A' + (n % 26)))
            n = n / 26 - 1
        }
        return sb.toString()
    }

    private fun xmlEscape(text: String): String =
        text.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

    private fun truncateText(text: String, maxWidth: Float, paint: Paint): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "...") > maxWidth) {
            end--
        }
        return text.substring(0, end) + "..."
    }
}
