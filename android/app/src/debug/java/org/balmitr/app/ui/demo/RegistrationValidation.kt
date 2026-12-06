package org.balmitr.app.ui.demo

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

data class DemoRegistration(
    val name: String = "",
    val dob: String = "",
    val sex: String = "",
    val guardian: String = "",
    val address: String = "",
    val consent: Boolean = false,
)

/** Local preview rules. Server validation and consent authorization remain authoritative. */
fun validateDemoRegistration(draft: DemoRegistration, todayMillis: Long = System.currentTimeMillis()): Set<String> {
    val errors = mutableSetOf<String>()
    if (draft.name.isBlank() || draft.name.trim().length > 200) errors += "name"
    if (draft.guardian.isBlank() || draft.guardian.trim().length > 200) errors += "guardian"
    if (draft.address.isBlank() || draft.address.trim().length > 200) errors += "address"
    if (draft.sex !in setOf("F", "M")) errors += "sex"
    if (!draft.consent) errors += "consent"
    val utc = TimeZone.getTimeZone("UTC")
    val format = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false; timeZone = utc }
    val date = try { format.parse(draft.dob)?.takeIf { format.format(it) == draft.dob } } catch (_: Exception) { null }
    val today = Calendar.getInstance(utc).apply {
        timeInMillis = todayMillis
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }
    val cutoff = (today.clone() as Calendar).apply { add(Calendar.YEAR, -6) }
    if (date == null || date.after(today.time) || date.before(cutoff.time)) errors += "dob"
    return errors
}

fun validateDemoPassword(current: String, replacement: String, confirmation: String): Set<String> {
    val errors = mutableSetOf<String>()
    if (current.isBlank()) errors += "current"
    if (replacement.length < 8) errors += "replacement"
    if (confirmation != replacement || confirmation.isBlank()) errors += "confirmation"
    return errors
}

fun validateDemoPin(current: String, replacement: String, confirmation: String): Set<String> {
    val errors = mutableSetOf<String>()
    if (!current.matches(Regex("[0-9]{4,6}"))) errors += "current"
    if (!replacement.matches(Regex("[0-9]{4,6}"))) errors += "replacement"
    if (confirmation != replacement || confirmation.isBlank()) errors += "confirmation"
    return errors
}
