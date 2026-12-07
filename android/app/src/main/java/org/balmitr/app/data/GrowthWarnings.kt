package org.balmitr.app.data

import org.balmitr.app.data.local.MeasurementEntity
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** Non-diagnostic warnings matching the current backend checks, not clinical thresholds. */
internal fun growthWarnings(draft: MeasurementDraft, birth: String, existing: List<MeasurementEntity>): Set<String> {
    if (!validMeasurementDraft(draft, birth)) return emptySet()
    val warnings = mutableSetOf<String>()
    if (existing.any { it.measurementDate == draft.measurementDate }) warnings.add("same_day_measurement")
    val format = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
    val born = format.parse(birth) ?: return emptySet()
    val measured = format.parse(draft.measurementDate) ?: return emptySet()
    val secondBirthday = Calendar.getInstance().apply { time = born; add(Calendar.YEAR, 2) }.time
    val expected = if (measured.before(secondBirthday)) "lying" else "standing"
    if (draft.position != expected) warnings.add("position_differs_from_age_guidance")
    val earlier = existing.filter { it.measurementDate < draft.measurementDate }
    val previousDate = earlier.maxOfOrNull { it.measurementDate }
    val previous = earlier.filter { it.measurementDate == previousDate }.singleOrNull()
    if (previous != null && previous.position == draft.position) {
        val oldHeight = previous.lengthHeightCm.toBigDecimalOrNull()
        val newHeight = draft.lengthHeightCm.toBigDecimalOrNull()
        if (oldHeight != null && newHeight != null && newHeight < oldHeight && oldHeight > BigDecimal.ZERO)
            warnings.add("length_height_lower_than_previous_same_method")
    }
    return warnings
}
