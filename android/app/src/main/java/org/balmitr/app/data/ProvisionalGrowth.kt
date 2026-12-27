package org.balmitr.app.data

import android.content.res.AssetManager
import org.balmitr.app.data.local.ChildEntity
import org.balmitr.app.data.local.MeasurementEntity
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.math.*

internal class OfflineLms(data: JSONObject) {
    private val scale = data.getDouble("scale")
    private val tables = data.getJSONObject("tables")

    init {
        require(data.getInt("schema") == 1 && data.getBoolean("provisional") && scale == 100000.0)
    }

    fun score(table: String, key: Int, x: Double): Double {
        require(x.isFinite() && x > 0)
        val series = tables.getJSONObject(table)
        val values = series.getJSONArray("lms")
        val offset = key.toLong() - series.getInt("start")
        require(offset >= 0 && offset < values.length() / 3)
        val index = offset.toInt() * 3
        val l = values.getDouble(index) / scale
        val m = values.getDouble(index + 1) / scale
        val s = values.getDouble(index + 2) / scale
        require(m > 0 && s > 0)
        val raw = if (l == 0.0) ln(x / m) / s else ((x / m).pow(l) - 1) / (l * s)
        fun sd(k: Int) = if (l == 0.0) m * exp(k * s) else m * (1 + k * l * s).pow(1 / l)
        val z = when {
            !series.getBoolean("tails") -> raw
            raw > 3 -> 3 + (x - sd(3)) / (sd(3) - sd(2))
            raw < -3 -> -3 + (x - sd(-3)) / (sd(-2) - sd(-3))
            else -> raw
        }
        return z.also { require(it.isFinite()) }
    }

    fun assess(child: ChildEntity, visit: MeasurementEntity): LocalScores {
        require(child.clientUuid == visit.childClientUuid && child.consentStatus == "recorded")
        require(!visit.oedema && visit.position in setOf("standing", "lying"))
        val format = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            isLenient = false
            timeZone = TimeZone.getTimeZone("UTC")
        }
        fun millis(value: String) = requireNotNull(format.parse(value)).also { require(format.format(it) == value) }.time
        val days = ((millis(visit.measurementDate) - millis(child.dateOfBirth)) / 86400000L).toInt()
        require(days >= 0 && days / 30.4375 <= 72)
        val young = days <= 1856
        val key = if (young) days else (days / 30.4375).toInt()
        val source = if (young) "who2006" else "who2007"
        val sex = when (child.sex) { "F" -> "girls"; "M" -> "boys"; else -> error("sex") }
        val height = visit.lengthHeightCm.toDouble() + when {
            days < 731 && visit.position == "standing" -> 0.7
            days >= 731 && visit.position == "lying" -> -0.7
            else -> 0.0
        }
        val weight = visit.weightKg.toDouble()
        fun z(kind: String, value: Double, at: Int = key) = score("$source/${kind}_$sex", at, value)
        val whz = if (young) z(if (days < 731) "wfl" else "wfh", weight, round(height * 10).toInt()) else null
        return LocalScores(z("wfa", weight), z(if (young) "lhfa" else "hfa", height),
            z("bfa", weight / (height / 100).pow(2)), whz)
    }

    companion object {
        private var loaded: OfflineLms? = null
        @Synchronized fun load(assets: AssetManager): OfflineLms = loaded ?: assets.open("growth/lms.json")
            .bufferedReader().use { OfflineLms(JSONObject(it.readText())) }.also { loaded = it }
    }
}

internal data class LocalScores(val waz: Double, val haz: Double, val baz: Double, val whz: Double?)
