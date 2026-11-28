package com.darklord.aieditor.data

import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFprobeKit
import java.io.File
import kotlin.math.max
import kotlin.math.min

/**
 * Auto highlight detection — on-device, signal-based, NO human judgment.
 *
 * Two signals, one ffmpeg pass each:
 * 1) Audio RMS per frame (astats metadata print) — gunfire / excitement
 *    is loud; lobby / waiting is quiet. One pass over the audio only (-vn).
 * 2) Scene-change timestamps (select='gt(scene,0.4)' + showinfo) — fast
 *    action cuts the scene often. Best effort; skipped on very long videos.
 *
 * HONEST LIMIT (ye app ke rules hain, bug nahi): a loud second is only a
 * *candidate*. A good moment can be quiet (a silent clutch), and a loud
 * window can be unimportant (lobby noise, a plane). That is why the app
 * always shows the candidates with their score and the user picks — the
 * app never cuts without the user's tap.
 *
 * If the video has NO audio at all (or RMS could not be read), the scan
 * falls back to evenly-spaced segments and says so honestly — it does NOT
 * pretend those are "best" moments.
 *
 * All work here runs on a background thread (called from Dispatchers.IO
 * in the ViewModel). Never call these functions on the UI thread.
 */
data class MomentCandidate(
    val id: Int,
    val startSec: Double,
    val durationSec: Double,
    val peakDb: Double,
    val score: Int, // 0-100, loudness + scene changes
    val sceneChanges: Int
)

data class ScanResult(
    val durationSec: Double,
    val candidates: List<MomentCandidate>,
    val note: String,
    val usedFallback: Boolean
)

object MomentDetector {

    private val rmsRegex = Regex("RMS_level=(-inf|-?[0-9.]+)")
    private val ptsTimeRegex = Regex("pts_time:([0-9.]+)")

    fun getDurationSec(file: File): Double {
        return try {
            val info = FFprobeKit.getMediaInformation(file.absolutePath)
            info.mediaInformation?.duration?.toDoubleOrNull() ?: 0.0
        } catch (e: Exception) {
            0.0
        }
    }

    fun hasAudio(file: File): Boolean {
        return try {
            val info = FFprobeKit.getMediaInformation(file.absolutePath)
            info.mediaInformation?.streams?.any { it.type == "audio" } ?: false
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Per-second mean RMS (dB) for the whole file, one audio-only pass.
     * Returns a list of (second, meanDb). Empty if audio could not be read.
     */
    private fun perSecondRms(file: File): List<Pair<Int, Double>> {
        return try {
            val session = FFmpegKit.execute(
                "-vn -i \"${file.absolutePath}\" " +
                    "-af astats=metadata=1:reset=1," +
                    "ametadata=print:key=lavfi.astats.Overall.RMS_level -f null -"
            )
            val logs = session.allLogsAsString ?: ""
            // ametadata prints "frame:N pts:X pts_time:T" then the RMS line.
            val perFrame = mutableListOf<Pair<Double, Double>>()
            var currentTime = 0.0
            for (line in logs.lines()) {
                val t = ptsTimeRegex.find(line)?.groupValues?.get(1)?.toDoubleOrNull()
                if (t != null) currentTime = t
                val m = rmsRegex.find(line)
                if (m != null) {
                    val raw = m.groupValues[1]
                    val db = if (raw == "-inf") -70.0 else raw.toDoubleOrNull() ?: -70.0
                    perFrame.add(currentTime to db)
                }
            }
            if (perFrame.isEmpty()) return emptyList()
            // Average into 1-second bins.
            val bins = sortedMapOf<Int, MutableList<Double>>()
            for ((time, db) in perFrame) {
                bins.getOrPut(time.toInt()) { mutableListOf() }.add(db)
            }
            bins.map { (sec, values) -> sec to values.average() }
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Scene-change times (seconds) for the whole file — best effort, may be empty. */
    private fun sceneChangeTimes(file: File, durationSec: Double): List<Double> {
        // A full scene pass on a very long video is slow, so skip it there.
        if (durationSec > 1800.0) return emptyList()
        return try {
            val session = FFmpegKit.execute(
                "-i \"${file.absolutePath}\" " +
                    "-vf \"select='gt(scene,0.4)',showinfo\" -f null -"
            )
            val logs = session.allLogsAsString ?: ""
            ptsTimeRegex.findAll(logs)
                .mapNotNull { it.groupValues.get(1).toDoubleOrNull() }
                .toList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Evenly-spaced moments — the honest fallback when there is no audio signal. */
    private fun evenlySpaced(
        durationSec: Double,
        count: Int,
        lengthSec: Double
    ): List<MomentCandidate> {
        val len = min(lengthSec, durationSec)
        if (durationSec <= 0.0 || len <= 0.0) return emptyList()
        val n = min(count, max(1, (durationSec / len).toInt()))
        val step = durationSec / n
        val out = mutableListOf<MomentCandidate>()
        for (i in 0 until n) {
            val center = i * step + step / 2.0
            val start = (center - len / 2.0).coerceIn(0.0, max(0.0, durationSec - len))
            out.add(
                MomentCandidate(
                    id = i + 1,
                    startSec = start,
                    durationSec = len,
                    peakDb = 0.0,
                    score = 0,
                    sceneChanges = 0
                )
            )
        }
        return out
    }

    /**
     * Scan the video and return up to [count] candidate moments of
     * [lengthSec] seconds each. onProgress(0..100, note) is called from
     * the background thread.
     */
    fun scan(
        file: File,
        count: Int,
        lengthSec: Double,
        onProgress: (Int, String) -> Unit
    ): ScanResult {
        val durationSec = getDurationSec(file)
        if (durationSec <= 0.0) {
            return ScanResult(0.0, emptyList(), "Video ki length nahi mili.", true)
        }
        val len = min(lengthSec, durationSec)

        onProgress(10, "Awaaz check ho rahi hai...")
        val rms = perSecondRms(file)
        if (rms.isEmpty()) {
            onProgress(100, "Scan mukammal.")
            return ScanResult(
                durationSec,
                evenlySpaced(durationSec, count, len),
                "Video mein awaaz nahi mili — is liye barabar waqfon par moments " +
                    "banaye gaye hain. Ye 'best' moments nahi hain, sirf barabar hisse hain.",
                true
            )
        }

        onProgress(60, "Scene check ho raha hai...")
        val sceneTimes = sceneChangeTimes(file, durationSec)

        // 1-second loudness score: mean_volume -45 dB (quiet) -> 0, -5 dB (loud) -> 100.
        val loudBySec = rms.associate { (sec, db) ->
            sec to ((db + 45.0) / 40.0 * 100.0).toInt().coerceIn(0, 100)
        }
        val dbBySec = rms.toMap()
        val totalSecs = durationSec.toInt().coerceAtLeast(1)

        data class CenterScore(val center: Double, val score: Int, val peakDb: Double, val scenes: Int)
        val centers = mutableListOf<CenterScore>()
        var c = len / 2.0
        while (c <= durationSec - len / 2.0 + 0.001) {
            val winStart = c - len / 2.0
            val winEnd = c + len / 2.0
            var sum = 0
            var n = 0
            var peak = -70.0
            for (s in winStart.toInt()..winEnd.toInt()) {
                val v = loudBySec[s]
                if (v != null) {
                    sum += v
                    n++
                }
                val db = dbBySec[s]
                if (db != null && db > peak) peak = db
            }
            val meanLoud = if (n > 0) sum / n else 0
            val scenes = sceneTimes.count { it >= winStart && it < winEnd }
            val score = (meanLoud + min(20, scenes * 4)).coerceIn(0, 100)
            centers.add(CenterScore(c, score, peak, scenes))
            c += 1.0
        }
        if (centers.isEmpty()) {
            onProgress(100, "Scan mukammal.")
            return ScanResult(
                durationSec,
                evenlySpaced(durationSec, count, len),
                "Moments nahi mile — barabar waqfon par hisse banaye gaye hain.",
                true
            )
        }

        // Top N non-overlapping: centres at least `len` apart.
        val picked = mutableListOf<MomentCandidate>()
        var id = 1
        for (center in centers.sortedByDescending { it.score }) {
            if (picked.size >= count) break
            val overlaps = picked.any { p ->
                val pCenter = p.startSec + p.durationSec / 2.0
                kotlin.math.abs(center.center - pCenter) < len
            }
            if (overlaps) continue
            val start = (center.center - len / 2.0)
                .coerceIn(0.0, max(0.0, durationSec - len))
            picked.add(
                MomentCandidate(
                    id = id++,
                    startSec = start,
                    durationSec = len,
                    peakDb = center.peakDb,
                    score = center.score,
                    sceneChanges = center.scenes
                )
            )
        }

        onProgress(100, "Scan mukammal.")
        val sorted = picked.sortedByDescending { it.score }
        // Re-number ids by rank so the list shows 1..N in score order.
        val ranked = sorted.mapIndexed { index, m -> m.copy(id = index + 1) }
        return ScanResult(
            durationSec,
            ranked,
            "${ranked.size} best moments mile (awaaz + scene change se).",
            false
        )
    }
}
