package com.ryanbond.tuner212.data

import android.content.Context
import com.ryanbond.tuner212.dsp.EngineMode
import com.ryanbond.tuner212.dsp.guide.CarbJetProfile
import com.ryanbond.tuner212.dsp.guide.JetScale
import com.ryanbond.tuner212.dsp.guide.MixtureScrewKind
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("tuner212", Context.MODE_PRIVATE)

    fun load(): TuneSettings {
        val learned = when (prefs.getInt("learnedClockwiseLeans", -1)) {
            1 -> true
            0 -> false
            else -> null
        }
        val mainJet = prefs.getString("mainJet", "")?.toDoubleOrNull()
        val pilotJet = prefs.getString("pilotJet", "")?.toDoubleOrNull()
        return TuneSettings(
            engineMode = if (prefs.getBoolean("twoStroke", false)) EngineMode.TWO_STROKE else EngineMode.FOUR_STROKE,
            minRpm = prefs.getFloat("minRpm", 1200f),
            maxRpm = prefs.getFloat("maxRpm", 4200f),
            carbType = CarbType.entries.getOrElse(prefs.getInt("carbType", CarbType.UNKNOWN.ordinal)) { CarbType.UNKNOWN },
            demoMode = prefs.getBoolean("demoMode", false),
            governedWotRpm = prefs.getFloat("governedWot", 3600f),
            mixtureScrewKind = MixtureScrewKind.entries.getOrElse(
                prefs.getInt("mixtureScrewKind", MixtureScrewKind.UNKNOWN.ordinal),
            ) { MixtureScrewKind.UNKNOWN },
            learnedClockwiseLeans = learned,
            jetProfile = CarbJetProfile(
                mainJet = mainJet,
                scale = JetScale.entries.getOrElse(prefs.getInt("jetScale", JetScale.CLONE_NUMBER.ordinal)) { JetScale.CLONE_NUMBER },
                pilotJet = pilotJet,
                airFilterRemoved = prefs.getBoolean("airFilterRemoved", false),
                exhaustMod = prefs.getBoolean("exhaustMod", false),
                governorRemoved = prefs.getBoolean("governorRemoved", false),
                altitudeFt = prefs.getInt("altitudeFt", 0),
            ),
            profileName = prefs.getString("profileName", "Default carb") ?: "Default carb",
        )
    }

    fun save(settings: TuneSettings) {
        prefs.edit()
            .putBoolean("twoStroke", settings.engineMode == EngineMode.TWO_STROKE)
            .putFloat("minRpm", settings.minRpm)
            .putFloat("maxRpm", settings.maxRpm)
            .putInt("carbType", settings.carbType.ordinal)
            .putBoolean("demoMode", settings.demoMode)
            .putFloat("governedWot", settings.governedWotRpm)
            .putInt("mixtureScrewKind", settings.mixtureScrewKind.ordinal)
            .putInt(
                "learnedClockwiseLeans",
                when (settings.learnedClockwiseLeans) {
                    true -> 1
                    false -> 0
                    null -> -1
                },
            )
            .putString("mainJet", settings.jetProfile.mainJet?.toString() ?: "")
            .putString("pilotJet", settings.jetProfile.pilotJet?.toString() ?: "")
            .putInt("jetScale", settings.jetProfile.scale.ordinal)
            .putBoolean("airFilterRemoved", settings.jetProfile.airFilterRemoved)
            .putBoolean("exhaustMod", settings.jetProfile.exhaustMod)
            .putBoolean("governorRemoved", settings.jetProfile.governorRemoved)
            .putInt("altitudeFt", settings.jetProfile.altitudeFt)
            .putString("profileName", settings.profileName)
            .apply()
    }
}

class SessionStore(context: Context) {
    private val file = File(context.filesDir, "sessions.json")

    fun load(): List<Session> {
        if (!file.exists()) return emptyList()
        return try {
            val root = JSONArray(file.readText())
            buildList {
                for (i in 0 until root.length()) {
                    add(sessionFromJson(root.getJSONObject(i)))
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun save(sessions: List<Session>) {
        val root = JSONArray()
        sessions.forEach { root.put(sessionToJson(it)) }
        file.writeText(root.toString())
    }

    private fun sessionToJson(session: Session): JSONObject = JSONObject().apply {
        put("id", session.id)
        put("startedAtMs", session.startedAtMs)
        put("title", session.title)
        val readings = JSONArray()
        session.readings.forEach { r ->
            readings.put(
                JSONObject().apply {
                    put("timestampMs", r.timestampMs)
                    put("rpm", r.rpm ?: JSONObject.NULL)
                    put("firingHz", r.firingHz ?: JSONObject.NULL)
                    put("stabilityScore", r.stabilityScore)
                    put("stabilityLabel", r.stabilityLabel)
                    put("note", r.note)
                },
            )
        }
        put("readings", readings)
        val jets = JSONArray()
        session.jetChanges.forEach { j ->
            jets.put(
                JSONObject().apply {
                    put("timestampMs", j.timestampMs)
                    put("fromLabel", j.fromLabel)
                    put("toLabel", j.toLabel)
                    put("rpmBefore", j.rpmBefore ?: JSONObject.NULL)
                    put("stabilityBefore", j.stabilityBefore)
                    put("rpmAfter", j.rpmAfter ?: JSONObject.NULL)
                    put("stabilityAfter", j.stabilityAfter ?: JSONObject.NULL)
                    put("note", j.note)
                },
            )
        }
        put("jetChanges", jets)
        val turns = JSONArray()
        session.turns.forEach { t ->
            turns.put(
                JSONObject().apply {
                    put("timestampMs", t.timestampMs)
                    put("clockwiseEighths", t.clockwiseEighths)
                    put("source", t.source)
                    put("confidence", t.confidence.toDouble())
                    put("rpmBefore", t.rpmBefore ?: JSONObject.NULL)
                    put("stabilityBefore", t.stabilityBefore)
                    put("rpmAfter", t.rpmAfter ?: JSONObject.NULL)
                    put("stabilityAfter", t.stabilityAfter ?: JSONObject.NULL)
                },
            )
        }
        put("turns", turns)
    }

    private fun sessionFromJson(obj: JSONObject): Session {
        val readingsJson = obj.optJSONArray("readings") ?: JSONArray()
        val readings = buildList {
            for (i in 0 until readingsJson.length()) {
                val r = readingsJson.getJSONObject(i)
                add(
                    Reading(
                        timestampMs = r.getLong("timestampMs"),
                        rpm = if (r.isNull("rpm")) null else r.getDouble("rpm"),
                        firingHz = if (r.isNull("firingHz")) null else r.getDouble("firingHz"),
                        stabilityScore = r.optInt("stabilityScore"),
                        stabilityLabel = r.optString("stabilityLabel"),
                        note = r.optString("note"),
                    ),
                )
            }
        }
        val jetsJson = obj.optJSONArray("jetChanges") ?: JSONArray()
        val jets = buildList {
            for (i in 0 until jetsJson.length()) {
                val j = jetsJson.getJSONObject(i)
                add(
                    JetChangeLog(
                        timestampMs = j.getLong("timestampMs"),
                        fromLabel = j.optString("fromLabel"),
                        toLabel = j.optString("toLabel"),
                        rpmBefore = if (j.isNull("rpmBefore")) null else j.optDouble("rpmBefore"),
                        stabilityBefore = j.optInt("stabilityBefore"),
                        rpmAfter = if (j.isNull("rpmAfter")) null else j.optDouble("rpmAfter"),
                        stabilityAfter = if (j.isNull("stabilityAfter")) null else j.optInt("stabilityAfter"),
                        note = j.optString("note"),
                    ),
                )
            }
        }
        val turnsJson = obj.optJSONArray("turns") ?: JSONArray()
        val turns = buildList {
            for (i in 0 until turnsJson.length()) {
                val t = turnsJson.getJSONObject(i)
                add(
                    TurnLog(
                        timestampMs = t.getLong("timestampMs"),
                        clockwiseEighths = t.optDouble("clockwiseEighths"),
                        source = t.optString("source"),
                        confidence = t.optDouble("confidence").toFloat(),
                        rpmBefore = if (t.isNull("rpmBefore")) null else t.optDouble("rpmBefore"),
                        stabilityBefore = t.optInt("stabilityBefore"),
                        rpmAfter = if (t.isNull("rpmAfter")) null else t.optDouble("rpmAfter"),
                        stabilityAfter = if (t.isNull("stabilityAfter")) null else t.optInt("stabilityAfter"),
                    ),
                )
            }
        }
        return Session(
            id = obj.getString("id"),
            startedAtMs = obj.getLong("startedAtMs"),
            title = obj.optString("title", "Session"),
            readings = readings,
            jetChanges = jets,
            turns = turns,
        )
    }
}
