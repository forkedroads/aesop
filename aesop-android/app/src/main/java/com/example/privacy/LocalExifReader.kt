package com.example.privacy

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.example.model.CoarseLatLng
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.round

data class LocalExifMetadata(
    val captureTimeMillis: Long?,
    val dayLevelDate: String?,
    val coarseLatLng: CoarseLatLng?
)

object LocalExifReader {

    private val exifDateFormats = listOf(
        SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US),
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    )
    private val monthYearFormat = SimpleDateFormat("MMM yyyy", Locale.US)

    fun readOnDevice(context: Context, uri: Uri): LocalExifMetadata {
        var captureMillis: Long? = null
        var coarseCoords: CoarseLatLng? = null

        try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                val dateStr = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                    ?: exif.getAttribute(ExifInterface.TAG_DATETIME_DIGITIZED)
                    ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
                if (!dateStr.isNullOrBlank()) {
                    captureMillis = parseExifDate(dateStr)
                }

                val latLong = exif.latLong
                if (latLong != null && latLong.size == 2) {
                    val latRounded = roundTo3Decimals(latLong[0])
                    val lngRounded = roundTo3Decimals(latLong[1])
                    if (latRounded != 0.0 || lngRounded != 0.0) {
                        coarseCoords = CoarseLatLng(latRounded, lngRounded)
                    }
                }
            }
        } catch (_: Exception) {
            // Missing or unreadable EXIF never blocks the story flow
        }

        if (captureMillis == null) {
            captureMillis = queryMediaStoreDateTaken(context, uri)
        }

        val dayLevel = captureMillis?.let { millis ->
            monthYearFormat.format(Date(millis))
        }

        return LocalExifMetadata(
            captureTimeMillis = captureMillis,
            dayLevelDate = dayLevel,
            coarseLatLng = coarseCoords
        )
    }

    private fun parseExifDate(raw: String): Long? {
        for (format in exifDateFormats) {
            try {
                val parsed = format.parse(raw.trim())
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
                // Try next format
            }
        }
        return null
    }

    private fun queryMediaStoreDateTaken(context: Context, uri: Uri): Long? {
        return try {
            val projection = arrayOf(MediaStore.Images.Media.DATE_TAKEN)
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(MediaStore.Images.Media.DATE_TAKEN)
                    if (idx >= 0) {
                        val value = cursor.getLong(idx)
                        if (value > 0L) value else null
                    } else null
                } else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun roundTo3Decimals(value: Double): Double =
        round(value * 1000.0) / 1000.0
}
