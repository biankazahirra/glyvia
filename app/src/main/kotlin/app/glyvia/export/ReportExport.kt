package app.glyvia.export

import android.content.Context
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import app.glyvia.data.EventEntity
import app.glyvia.data.PenEntity
import app.glyvia.domain.DoseRecord
import app.glyvia.domain.EventType
import app.glyvia.domain.GlucoseEntry
import app.glyvia.domain.eventType
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object ReportExport {
  private val iso = DateTimeFormatter.ISO_OFFSET_DATE_TIME

  fun csv(
    entries: List<GlucoseEntry>,
    doses: List<DoseRecord>,
    events: List<EventEntity>,
    pens: List<PenEntity>,
    zone: ZoneId = ZoneId.systemDefault(),
  ): String {
    val penNames = pens.associate { it.id to it.name }
    val out = StringBuilder()
    out.appendLine("section,timestamp,value,unit,status,source,detail")
    entries.filter { !it.isControl }.forEach { entry ->
      out.appendLine(
        listOf(
          "reading",
          iso.format(Instant.ofEpochMilli(entry.measuredAt).atZone(zone)),
          entry.mgDl?.toString() ?: entry.status.name,
          "mg/dL",
          statusText(entry),
          if (entry.isManual) "Manual" else "Meter",
          "",
        ).joinToString(",") { escape(it) },
      )
    }
    doses.filter { !it.voided }.forEach { dose ->
      val penName = penNames[dose.penId] ?: "Pen"
      out.appendLine(
        listOf(
          "insulin",
          iso.format(Instant.ofEpochMilli(dose.takenAt).atZone(zone)),
          formatNumber(dose.units),
          "U",
          dose.penKind.name,
          penName,
          dose.purpose.name,
        ).joinToString(",") { escape(it) },
      )
    }
    events.filter { it.voidedAt == null }.forEach { event ->
      val type = event.eventType()
      val value = when (type) {
        EventType.NOTE -> event.text ?: ""
        else -> event.value?.let { formatNumber(it) } ?: ""
      }
      val unit = when (type) {
        EventType.NOTE -> ""
        EventType.KETONE -> event.unit ?: ""
        EventType.CARBS -> "g"
        EventType.HBA1C -> "%"
      }
      val detail = buildList {
        if (event.tags.isNotBlank()) add("tags=${event.tags}")
        if (event.shared) add("shared=true")
        if (event.text != null && type != EventType.NOTE) add(event.text)
      }.joinToString("; ")
      out.appendLine(
        listOf(
          "event",
          iso.format(Instant.ofEpochMilli(event.occurredAt).atZone(zone)),
          value,
          unit,
          type.name,
          "Owner",
          detail,
        ).joinToString(",") { escape(it) },
      )
    }
    return out.toString()
  }

  fun writePdf(
    context: Context,
    uri: Uri,
    title: String,
    entries: List<GlucoseEntry>,
    doses: List<DoseRecord>,
    events: List<EventEntity>,
    pens: List<PenEntity>,
    zone: ZoneId = ZoneId.systemDefault(),
  ) {
    val lines = buildPdfLines(title, entries, doses, events, pens, zone)
    val document = PdfDocument()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      textSize = 11f
      color = android.graphics.Color.rgb(20, 33, 61)
    }
    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      textSize = 18f
      color = android.graphics.Color.rgb(20, 33, 61)
      isFakeBoldText = true
    }
    val pageWidth = 595
    val pageHeight = 842
    val margin = 40f
    val lineHeight = 16f
    var pageNumber = 1
    var page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
    var y = margin + 6f
    page.canvas.drawText(title, margin, y, titlePaint)
    y += 28f
    val maxLinesPerPage = ((pageHeight - margin - y) / lineHeight).toInt()
    var used = 0
    lines.forEach { line ->
      if (used >= maxLinesPerPage) {
        document.finishPage(page)
        pageNumber += 1
        page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        y = margin + 14f
        used = 0
      }
      page.canvas.drawText(line.take(105), margin, y, paint)
      y += lineHeight
      used += 1
    }
    document.finishPage(page)
    (context.contentResolver.openOutputStream(uri) ?: error("Could not open file")).use { output ->
      document.writeTo(output)
    }
    document.close()
  }

  private fun buildPdfLines(
    title: String,
    entries: List<GlucoseEntry>,
    doses: List<DoseRecord>,
    events: List<EventEntity>,
    pens: List<PenEntity>,
    zone: ZoneId,
  ): List<String> {
    val penNames = pens.associate { it.id to it.name }
    val active = entries.filter { !it.isControl && it.mgDl != null }
    val average = active.mapNotNull { it.mgDl }.takeIf { it.isNotEmpty() }?.average()
    val lines = mutableListOf<String>()
    lines += "Generated: ${iso.format(Instant.now().atZone(zone))}"
    lines += "Readings: ${entries.count { !it.isControl }}, average: ${average?.let { "%.0f".format(it) } ?: "--"} mg/dL"
    lines += "Low readings (<70): ${entries.count { !it.isControl && it.isLow }}"
    lines += ""
    lines += "READINGS"
    entries.filter { !it.isControl }.take(150).forEach { entry ->
      lines += "${iso.format(Instant.ofEpochMilli(entry.measuredAt).atZone(zone))}  ${valueText(entry)} mg/dL  ${statusText(entry)}  ${if (entry.isManual) "Manual" else "Meter"}"
    }
    lines += ""
    lines += "INSULIN"
    doses.filter { !it.voided }.take(150).forEach { dose ->
      lines += "${iso.format(Instant.ofEpochMilli(dose.takenAt).atZone(zone))}  ${formatNumber(dose.units)} U  ${dose.penKind.name}  ${penNames[dose.penId] ?: "Pen"}  ${dose.purpose.name}"
    }
    lines += ""
    lines += "EVENTS"
    events.filter { it.voidedAt == null }.take(150).forEach { event ->
      val value = event.value?.let { formatNumber(it) } ?: event.text.orEmpty()
      lines += "${iso.format(Instant.ofEpochMilli(event.occurredAt).atZone(zone))}  ${event.eventType().name}  $value  ${event.unit.orEmpty()}  ${event.tags}"
    }
    lines += ""
    lines += "If something isn't logged, it doesn't mean it didn't happen."
    return lines
  }

  private fun escape(value: String): String {
    val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
    val escaped = value.replace("\"", "\"\"")
    return if (needsQuotes) "\"$escaped\"" else escaped
  }

  private fun formatNumber(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString() else "%.1f".format(value)
}

private fun statusText(entry: GlucoseEntry): String = when {
  entry.isLow -> "Low"
  entry.status == app.glyvia.ble.ReadingStatus.HIGH -> "High"
  entry.status == app.glyvia.ble.ReadingStatus.LOW -> "Low"
  else -> "In range"
}

private fun valueText(entry: GlucoseEntry): String = when (entry.status) {
  app.glyvia.ble.ReadingStatus.HIGH -> "HI"
  app.glyvia.ble.ReadingStatus.LOW -> "LO"
  app.glyvia.ble.ReadingStatus.OK -> entry.mgDl?.toString() ?: "--"
}

