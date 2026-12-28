package com.example.data

import android.content.Context
import android.util.Log
import com.example.core.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Atomic, versioned JSON save repository with backup file and per-field recovery.
 * Never overwrites a valid save with corrupt/partial state and never stores secrets.
 */
class SaveRepository(private val context: Context) {

    private val primaryFile: File get() = File(context.filesDir, "aeroworld_save_v1.json")
    private val tempFile: File get() = File(context.filesDir, "aeroworld_save_v1.json.tmp")
    private val backupFile: File get() = File(context.filesDir, "aeroworld_save_v1.bak.json")

    var lastStatusMessage: String = "Save ready"
        private set

    fun load(): SaveDataV1 {
        val loaded = readAndValidate(primaryFile) ?: run {
            val recovered = readAndValidate(backupFile)
            if (recovered != null) {
                lastStatusMessage = "Recovered progress from backup save."
                recovered
            } else {
                lastStatusMessage = "Fresh pilot profile initialized."
                SaveDataV1()
            }
        }
        return loaded
    }

    fun save(data: SaveDataV1): Boolean {
        return try {
            val json = encodeSave(data).toString()
            if (json.length < 20) return false
            tempFile.writeText(json, Charsets.UTF_8)
            if (primaryFile.exists()) {
                runCatching { primaryFile.copyTo(backupFile, overwrite = true) }
            }
            val renamed = tempFile.renameTo(primaryFile)
            if (!renamed) {
                primaryFile.writeText(json, Charsets.UTF_8)
                tempFile.delete()
            }
            lastStatusMessage = "Progress saved."
            true
        } catch (e: Exception) {
            Log.e("SaveRepository", "Failed to write save file", e)
            lastStatusMessage = "Save unavailable: ${e.message ?: "storage error"}"
            runCatching { tempFile.delete() }
            false
        }
    }

    fun reset(): SaveDataV1 {
        runCatching { primaryFile.delete() }
        runCatching { backupFile.delete() }
        runCatching { tempFile.delete() }
        val fresh = SaveDataV1()
        save(fresh)
        lastStatusMessage = "Progress reset to defaults."
        return fresh
    }

    private fun readAndValidate(file: File): SaveDataV1? {
        if (!file.exists()) return null
        return try {
            val text = file.readText(Charsets.UTF_8)
            if (text.isBlank()) return null
            val obj = JSONObject(text)
            val version = obj.optInt("schemaVersion", 1)
            decodeSave(obj, version)
        } catch (e: Exception) {
            Log.w("SaveRepository", "Could not parse ${file.name}", e)
            null
        }
    }

    private fun encodeSave(d: SaveDataV1): JSONObject {
        return JSONObject().apply {
            put("schemaVersion", 1)
            put("xp", d.xp.coerceAtLeast(0))
            put("coins", d.coins.coerceAtLeast(0))
            put("totalFlightMinutes", d.totalFlightMinutes.coerceAtLeast(0))
            put("totalLandings", d.totalLandings.coerceAtLeast(0))
            put("selectedAircraftId", d.selectedAircraftId)
            put("selectedLiveryId", d.selectedLiveryId)
            put("selectedOutfitId", d.selectedOutfitId)
            put("selectedDepCode", d.selectedDepCode)
            put("selectedArrCode", d.selectedArrCode)
            put("completedMissionIds", JSONArray(d.completedMissionIds.distinct()))
            put("achievements", JSONArray(d.achievements.distinct()))

            val condObj = JSONObject()
            d.aircraftConditions.forEach { (id, c) ->
                condObj.put(id, JSONObject().apply {
                    put("airframePct", c.airframePct.toDouble())
                    put("enginePct", c.enginePct.toDouble())
                    put("hydraulicsPct", c.hydraulicsPct.toDouble())
                    put("needsInspection", c.needsInspection)
                })
            }
            put("aircraftConditions", condObj)

            val histArr = JSONArray()
            d.flightHistory.take(12).forEach { rec ->
                histArr.put(JSONObject().apply {
                    put("id", rec.id)
                    put("timestampMs", rec.timestampMs)
                    put("aircraftId", rec.aircraftId)
                    put("depCode", rec.depCode)
                    put("arrCode", rec.arrCode)
                    put("durationSec", rec.durationSec.toDouble())
                    put("landingFpm", rec.landingFpm.toDouble())
                    put("grade", rec.grade)
                    put("missionId", rec.missionId ?: JSONObject.NULL)
                    val framesArr = JSONArray()
                    rec.frames.take(240).forEach { f ->
                        framesArr.put(JSONArray().apply {
                            put(f.t.toDouble()); put(f.px.toDouble()); put(f.py.toDouble()); put(f.pz.toDouble())
                            put(f.yaw.toDouble()); put(f.pitch.toDouble()); put(f.roll.toDouble())
                            put(f.speedKnots.toDouble()); put(f.altFt.toDouble()); put(f.gear.toDouble()); put(f.flap.toDouble())
                            put(f.phase)
                        })
                    }
                    put("frames", framesArr)
                })
            }
            put("flightHistory", histArr)

            val s = d.settings
            put("settings", JSONObject().apply {
                put("graphicsQuality", s.graphicsQuality.name)
                put("masterVolume", s.masterVolume.toDouble())
                put("engineVolume", s.engineVolume.toDouble())
                put("environmentVolume", s.environmentVolume.toDouble())
                put("voiceVolume", s.voiceVolume.toDouble())
                put("alertVolume", s.alertVolume.toDouble())
                put("subtitlesEnabled", s.subtitlesEnabled)
                put("language", s.language)
                put("controlLayout", s.controlLayout.name)
                put("leftHanded", s.leftHanded)
                put("controlSizeScale", s.controlSizeScale.toDouble())
                put("controlOpacity", s.controlOpacity.toDouble())
                put("sensitivity", s.sensitivity.toDouble())
                put("invertPitch", s.invertPitch)
                put("reducedCameraShake", s.reducedCameraShake)
                put("uiScale", s.uiScale.toDouble())
            })
        }
    }

    private fun decodeSave(obj: JSONObject, version: Int): SaveDataV1 {
        val xp = obj.optInt("xp", 0).coerceIn(0, 10_000_000)
        val coins = obj.optInt("coins", 2500).coerceIn(0, 50_000_000)
        val acId = obj.optString("selectedAircraftId", "a320neo")
        val validAcId = GameCatalogData.aircraftFleet.firstOrNull { it.id == acId }?.id ?: "a320neo"
        val livId = obj.optString("selectedLiveryId", "sky_pulse")
        val validLivId = GameCatalogData.liveries.firstOrNull { it.id == livId }?.id ?: "sky_pulse"
        val outfitId = obj.optString("selectedOutfitId", "captain")
        val validOutfit = PlayerOutfit.entries.firstOrNull { it.id == outfitId }?.id ?: "captain"
        val depCode = obj.optString("selectedDepCode", "DEL")
        val validDep = GameCatalogData.airports.firstOrNull { it.code == depCode }?.code ?: "DEL"
        val arrCode = obj.optString("selectedArrCode", "BOM")
        val validArr = GameCatalogData.airports.firstOrNull { it.code == arrCode && it.code != validDep }?.code
            ?: if (validDep == "BOM") "DEL" else "BOM"

        val completed = mutableListOf<String>()
        obj.optJSONArray("completedMissionIds")?.let { arr ->
            for (i in 0 until arr.length()) {
                val id = arr.optString(i)
                if (id.isNotBlank() && !completed.contains(id)) completed.add(id)
            }
        }

        val ach = mutableListOf<String>()
        obj.optJSONArray("achievements")?.let { arr ->
            for (i in 0 until arr.length()) {
                val id = arr.optString(i)
                if (id.isNotBlank() && !ach.contains(id)) ach.add(id)
            }
        }

        val conds = mutableMapOf<String, AircraftCondition>()
        obj.optJSONObject("aircraftConditions")?.let { cObj ->
            val keys = cObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val co = cObj.optJSONObject(key) ?: continue
                conds[key] = AircraftCondition(
                    airframePct = co.optDouble("airframePct", 100.0).toFloat().coerceIn(0f, 100f),
                    enginePct = co.optDouble("enginePct", 100.0).toFloat().coerceIn(0f, 100f),
                    hydraulicsPct = co.optDouble("hydraulicsPct", 100.0).toFloat().coerceIn(0f, 100f),
                    needsInspection = co.optBoolean("needsInspection", false)
                )
            }
        }

        val history = mutableListOf<FlightRecord>()
        obj.optJSONArray("flightHistory")?.let { hArr ->
            for (i in 0 until hArr.length()) {
                val ro = hArr.optJSONObject(i) ?: continue
                val frames = mutableListOf<ReplayFrame>()
                ro.optJSONArray("frames")?.let { fArr ->
                    for (j in 0 until fArr.length()) {
                        val fa = fArr.optJSONArray(j) ?: continue
                        if (fa.length() >= 12) {
                            frames.add(
                                ReplayFrame(
                                    t = fa.optDouble(0, 0.0).toFloat(),
                                    px = fa.optDouble(1, 0.0).toFloat(),
                                    py = fa.optDouble(2, 0.0).toFloat(),
                                    pz = fa.optDouble(3, 0.0).toFloat(),
                                    yaw = fa.optDouble(4, 0.0).toFloat(),
                                    pitch = fa.optDouble(5, 0.0).toFloat(),
                                    roll = fa.optDouble(6, 0.0).toFloat(),
                                    speedKnots = fa.optDouble(7, 0.0).toFloat(),
                                    altFt = fa.optDouble(8, 0.0).toFloat(),
                                    gear = fa.optDouble(9, 1.0).toFloat(),
                                    flap = fa.optDouble(10, 0.0).toFloat(),
                                    phase = fa.optString(11, "CRUISE")
                                )
                            )
                        }
                    }
                }
                history.add(
                    FlightRecord(
                        id = ro.optString("id", "rec_$i"),
                        timestampMs = ro.optLong("timestampMs", 0L),
                        aircraftId = ro.optString("aircraftId", "a320neo"),
                        depCode = ro.optString("depCode", "DEL"),
                        arrCode = ro.optString("arrCode", "BOM"),
                        durationSec = ro.optDouble("durationSec", 0.0).toFloat().coerceAtLeast(0f),
                        landingFpm = ro.optDouble("landingFpm", 0.0).toFloat(),
                        grade = ro.optString("grade", "Completed"),
                        missionId = if (ro.isNull("missionId")) null else ro.optString("missionId"),
                        frames = frames
                    )
                )
            }
        }

        val sObj = obj.optJSONObject("settings")
        val settings = if (sObj != null) {
            GameSettings(
                graphicsQuality = runCatching { GraphicsQuality.valueOf(sObj.optString("graphicsQuality")) }.getOrDefault(GraphicsQuality.HIGH),
                masterVolume = sObj.optDouble("masterVolume", 0.8).toFloat().coerceIn(0f, 1f),
                engineVolume = sObj.optDouble("engineVolume", 0.75).toFloat().coerceIn(0f, 1f),
                environmentVolume = sObj.optDouble("environmentVolume", 0.65).toFloat().coerceIn(0f, 1f),
                voiceVolume = sObj.optDouble("voiceVolume", 0.85).toFloat().coerceIn(0f, 1f),
                alertVolume = sObj.optDouble("alertVolume", 0.85).toFloat().coerceIn(0f, 1f),
                subtitlesEnabled = sObj.optBoolean("subtitlesEnabled", true),
                language = if (sObj.optString("language") == "HI") "HI" else "EN",
                controlLayout = runCatching { ControlLayoutPreset.valueOf(sObj.optString("controlLayout")) }.getOrDefault(ControlLayoutPreset.STANDARD),
                leftHanded = sObj.optBoolean("leftHanded", false),
                controlSizeScale = sObj.optDouble("controlSizeScale", 1.0).toFloat().coerceIn(0.75f, 1.3f),
                controlOpacity = sObj.optDouble("controlOpacity", 0.82).toFloat().coerceIn(0.35f, 1.0f),
                sensitivity = sObj.optDouble("sensitivity", 1.0).toFloat().coerceIn(0.5f, 1.8f),
                invertPitch = sObj.optBoolean("invertPitch", false),
                reducedCameraShake = sObj.optBoolean("reducedCameraShake", false),
                uiScale = sObj.optDouble("uiScale", 1.0).toFloat().coerceIn(0.85f, 1.2f)
            )
        } else GameSettings()

        // Future schema migrations can run when version < 1
        return SaveDataV1(
            schemaVersion = maxOf(1, version),
            xp = xp,
            coins = coins,
            completedMissionIds = completed,
            achievements = ach,
            aircraftConditions = conds,
            flightHistory = history,
            selectedAircraftId = validAcId,
            selectedLiveryId = validLivId,
            selectedOutfitId = validOutfit,
            selectedDepCode = validDep,
            selectedArrCode = validArr,
            totalFlightMinutes = obj.optInt("totalFlightMinutes", 0).coerceAtLeast(0),
            totalLandings = obj.optInt("totalLandings", 0).coerceAtLeast(0),
            settings = settings
        )
    }
}
