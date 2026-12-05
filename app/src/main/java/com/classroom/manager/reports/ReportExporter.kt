package com.classroom.manager.reports

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.classroom.manager.data.StudentReportSummary
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter

object ReportExporter {

    private fun escapeCsv(value: String): String {
        val cleaned = value.replace("\"", "\"\"")
        return "\"$cleaned\""
    }

    fun exportClassReportCsv(
        context: Context,
        classroomName: String,
        dateRange: DateRange,
        reports: List<StudentReportSummary>
    ): File {
        val exportDir = File(context.cacheDir, "reports").apply { mkdirs() }
        val safeClassName = classroomName.replace(Regex("[^\\p{L}\\p{N}_-]"), "_")
        val fileName = "تقرير_${safeClassName}_${dateRange.startDate}_الى_${dateRange.endDate}.csv"
        val file = File(exportDir, fileName)

        FileOutputStream(file).use { fos ->
            fos.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
            OutputStreamWriter(fos, Charsets.UTF_8).use { writer ->
                writer.appendLine("الفصل,من تاريخ,إلى تاريخ,اسم الطالب,أيام الحضور,أيام الغياب,مرات التأخر,مشاركات/سلوك إيجابي,ملاحظات سلبية,إجمالي النقاط,تفاصيل السلوكيات")
                reports.forEach { item ->
                    val detailsText = if (item.behaviorDetails.isEmpty()) {
                        "لا يوجد"
                    } else {
                        item.behaviorDetails.joinToString(" | ") { d ->
                            val sign = if (d.isPositive) {
                                if (d.points >= 0) "+${d.points}" else d.points.toString()
                            } else {
                                if (d.points > 0) "-${d.points}" else d.points.toString()
                            }
                            "${d.title} ($sign) [${d.date}]"
                        }
                    }
                    val line = listOf(
                        escapeCsv(classroomName),
                        escapeCsv(dateRange.startDate),
                        escapeCsv(dateRange.endDate),
                        escapeCsv(item.fullName),
                        item.presentCount.toString(),
                        item.absentCount.toString(),
                        item.lateCount.toString(),
                        item.positiveCount.toString(),
                        item.negativeCount.toString(),
                        item.totalPoints.toString(),
                        escapeCsv(detailsText)
                    ).joinToString(",")
                    writer.appendLine(line)
                }
                writer.flush()
            }
        }
        return file
    }

    fun shareCsvFile(context: Context, file: File): Boolean {
        return try {
            val authority = "${context.packageName}.fileprovider"
            val uri = FileProvider.getUriForFile(context, authority, file)

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, file.name)
                clipData = ClipData.newUri(context.contentResolver, file.name, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            val chooser = Intent.createChooser(shareIntent, "مشاركة ملف التقرير (CSV)").apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(chooser)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun buildStudentSummaryText(
        classroomName: String,
        dateRange: DateRange,
        student: StudentReportSummary
    ): String {
        val positiveItems = student.behaviorDetails.filter { it.isPositive }
        val negativeItems = student.behaviorDetails.filter { !it.isPositive }

        val positiveSection = if (positiveItems.isEmpty()) {
            "- السلوك الإيجابي والمشاركة (${student.positiveCount}): لا يوجد"
        } else {
            val lines = positiveItems.joinToString("\n") { entry ->
                val sign = if (entry.points >= 0) "+" else ""
                val notePart = if (entry.note.isNotBlank()) " (${entry.note})" else ""
                "  • ${entry.title}: $sign${entry.points} نقطة - ${entry.date}$notePart"
            }
            "- السلوك الإيجابي والمشاركة (${student.positiveCount}):\n$lines"
        }

        val negativeSection = if (negativeItems.isEmpty()) {
            "- الملاحظات السلبية (${student.negativeCount}): لا يوجد"
        } else {
            val lines = negativeItems.joinToString("\n") { entry ->
                val formattedPts = if (entry.points > 0) "-${entry.points}" else entry.points.toString()
                val notePart = if (entry.note.isNotBlank()) " (${entry.note})" else ""
                "  • ${entry.title}: $formattedPts نقطة - ${entry.date}$notePart"
            }
            "- الملاحظات السلبية (${student.negativeCount}):\n$lines"
        }

        return """
            تقرير متابعة طالب
            الفصل: $classroomName
            الفترة: من ${dateRange.startDate} إلى ${dateRange.endDate}
            الطالب: ${student.fullName}
            - الحضور: ${student.presentCount} | الغياب: ${student.absentCount} | التأخر: ${student.lateCount}
            $positiveSection
            $negativeSection
            - إجمالي النقاط: ${student.totalPoints}
        """.trimIndent()
    }

    fun shareTextSummary(context: Context, text: String, title: String = "مشاركة التقرير"): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            val chooser = Intent.createChooser(intent, title)
            context.startActivity(chooser)
            true
        } catch (_: Exception) {
            false
        }
    }
}
