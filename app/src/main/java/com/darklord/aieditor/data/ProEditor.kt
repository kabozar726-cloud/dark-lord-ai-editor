package com.darklord.aieditor.data

import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import java.io.File

/**
 * Pro edit pipeline — one ffmpeg command per moment, on-device.
 *
 * What one moment gets (all in a single filter graph):
 * - 9:16 vertical: centre-crop to 9:16, scale 1080x1920, setsar=1
 *   (a crop changes SAR — setsar=1 after every scale that follows a crop).
 * - Colour grade: eq saturation 1.15 / contrast 1.08 / brightness 0.02
 *   + gentle luma sharpen (unsharp).
 * - Punch-in zoom on the peak second: the moment is cut into 3 segments
 *   (before peak / peak 1s at 1.15x zoom / after peak) and concatenated.
 *   (A timed crop effect is done as separate sub-segments, never with a
 *   timeline `enable` on crop — crop does NOT support timeline enable.)
 * - Title "BEST MOMENT #N" for the first 1.5s (drawtext via textfile —
 *   inline text with apostrophes renders EMPTY, textfile is the only way).
 * - Sticker overlay at the peak for 1.5s (bundled sticker, or the user's
 *   own image). The sticker input carries -itsoffset so its timestamps
 *   start at the peak — no enable expression needed.
 * - "DARK LORD" watermark bottom-right for the whole clip.
 * - "SUBSCRIBE" end card for the last 1.5s.
 * - Audio: game audio + looped music bed at 0.3 + whoosh at clip start
 *   + impact SFX at the peak, mixed with amix. A -stream_loop'd bed gets
 *   atrim + asetpts=PTS-STARTPTS on its branch (looped timestamps jump
 *   back otherwise and the mix truncates).
 * - Output: 1080x1920, H.264 + AAC 256k, faststart.
 *
 * Every chain ends with format=yuv420p before the output.
 * All rendering runs off the UI thread via FFmpegKit.executeAsync.
 */
data class RenderRequest(
    val video: File,
    val moment: MomentCandidate,
    val momentNumber: Int,
    val music: File?,
    val whoosh: File?,
    val impact: File?,
    val sticker: File?,
    val font: File?,
    val titleFile: File?,
    val videoHasAudio: Boolean
)

object ProEditor {

    private fun gradeChain(): String {
        return "eq=saturation=1.15:contrast=1.08:brightness=0.02," +
            "unsharp=5:5:0.8:5:5:0.0"
    }

    /** Centre-crop to 9:16 + scale to 1080x1920. zoom > 1.0 = punch-in. */
    private fun verticalChain(zoom: Double): String {
        val base = "crop=ih*9/16:ih:(iw-ih*9/16)/2:0,scale=1080:1920,setsar=1"
        return if (zoom <= 1.0) {
            "$base,${gradeChain()}"
        } else {
            // Zoom: scale bigger, then centre-crop back to 1080x1920.
            val w = (1080 * zoom).toInt()
            val h = (1920 * zoom).toInt()
            "crop=ih*9/16:ih:(iw-ih*9/16)/2:0,scale=$w:$h,setsar=1," +
                "crop=1080:1920:(in_w-1080)/2:(in_h-1920)/2,setsar=1,${gradeChain()}"
        }
    }

    private fun drawtext(
        font: File?,
        text: String?,
        textFile: File?,
        size: Int,
        color: String,
        x: String,
        y: String,
        enable: String?
    ): String {
        val sb = StringBuilder("drawtext=")
        if (font != null) sb.append("fontfile='${font.absolutePath}':")
        if (textFile != null) {
            sb.append("textfile='${textFile.absolutePath}':")
        } else if (text != null) {
            val safe = text.replace("\\", "\\\\").replace("'", "\\'").replace(":", "\\:")
            sb.append("text='$safe':")
        }
        sb.append("fontsize=$size:fontcolor=$color:borderw=3:bordercolor=black")
        sb.append(":x=$x:y=$y")
        if (enable != null) sb.append(":enable='$enable'")
        return sb.toString()
    }

    fun buildCommand(req: RenderRequest, outFile: File): Triple<String, Long, String> {
        val moment = req.moment
        val dur = moment.durationSec
        val start = moment.startSec
        val peakOff = dur / 2.0 // peak second starts at the middle of the moment
        val preLen = peakOff
        val peakLen = 1.0
        val postLen = (dur - preLen - peakLen).coerceAtLeast(0.5)
        val totalMs = (dur * 1000).toLong()
        val peakMs = (peakOff * 1000).toInt()

        val cmd = StringBuilder()
        cmd.append("ffmpeg -y ")
        // Three segments of the same video: before / peak / after.
        cmd.append("-ss $start -t $preLen -i \"${req.video.absolutePath}\" ")
        cmd.append("-ss ${start + preLen} -t $peakLen -i \"${req.video.absolutePath}\" ")
        cmd.append("-ss ${start + preLen + peakLen} -t $postLen -i \"${req.video.absolutePath}\" ")
        var nextIndex = 3
        val musicIndex: Int?
        if (req.music != null) {
            cmd.append("-stream_loop -1 -i \"${req.music.absolutePath}\" ")
            musicIndex = nextIndex++
        } else {
            musicIndex = null
        }
        val whooshIndex: Int?
        if (req.whoosh != null) {
            cmd.append("-i \"${req.whoosh.absolutePath}\" ")
            whooshIndex = nextIndex++
        } else {
            whooshIndex = null
        }
        val impactIndex: Int?
        if (req.impact != null) {
            cmd.append("-i \"${req.impact.absolutePath}\" ")
            impactIndex = nextIndex++
        } else {
            impactIndex = null
        }
        val stickerIndex: Int?
        if (req.sticker != null) {
            // -itsoffset puts the sticker's timestamps at the peak, so a plain
            // overlay (no enable) shows it for exactly its 1.5s length.
            cmd.append("-itsoffset $peakOff -loop 1 -framerate 30 -t 1.5 -i \"${req.sticker.absolutePath}\" ")
            stickerIndex = nextIndex++
        } else {
            stickerIndex = null
        }

        val filters = mutableListOf<String>()
        filters.add("[0:v]${verticalChain(1.0)}[v0]")
        filters.add("[1:v]${verticalChain(1.15)}[v1]")
        filters.add("[2:v]${verticalChain(1.0)}[v2]")

        var videoLabel = "[vcat]"
        if (req.videoHasAudio) {
            // concat inputs MUST be interleaved per segment: v0,a0,v1,a1,v2,a2.
            // Grouped order ([v0][v1][v2][0:a][1:a][2:a]) would feed video
            // streams into the audio slots and the filter would fail.
            filters.add("[v0][0:a][v1][1:a][v2][2:a]concat=n=3:v=1:a=1[vcat][acat]")
        } else {
            filters.add("[v0][v1][v2]concat=n=3:v=1:a=0[vcat]")
        }

        // Title for the first 1.5s.
        if (req.titleFile != null) {
            filters.add(
                "$videoLabel" + drawtext(
                    req.font, null, req.titleFile, 84, "white",
                    "(w-text_w)/2", "120", "between(t,0,1.5)"
                ) + "[vt]"
            )
            videoLabel = "[vt]"
        }
        // Watermark for the whole clip.
        filters.add(
            "$videoLabel" + drawtext(
                req.font, "DARK LORD", null, 36, "white@0.75",
                "w-text_w-30", "h-70", null
            ) + "[vw]"
        )
        videoLabel = "[vw]"
        // SUBSCRIBE end card for the last 1.5s.
        val endStart = (dur - 1.5).coerceAtLeast(0.0)
        filters.add(
            "$videoLabel" + drawtext(
                req.font, "SUBSCRIBE", null, 96, "0xEF4444",
                "(w-text_w)/2", "(h-text_h)/2", "between(t,$endStart,$dur)"
            ) + "[vs]"
        )
        videoLabel = "[vs]"

        // Sticker overlay at the peak.
        if (stickerIndex != null) {
            filters.add("[$stickerIndex:v]scale=360:-1[stk]")
            filters.add("$videoLabel[stk]overlay=(W-w)/2:H*0.62[vout]")
            videoLabel = "[vout]"
        }
        filters.add("$videoLabel" + "format=yuv420p[vfinal]")

        // Audio chain.
        var audioMap: String? = null
        val mixInputs = mutableListOf<String>()
        if (req.videoHasAudio) mixInputs.add("[acat]")
        if (musicIndex != null) {
            filters.add(
                "[$musicIndex:a]atrim=0:$dur,asetpts=PTS-STARTPTS,volume=0.3[mus]"
            )
            mixInputs.add("[mus]")
        }
        if (whooshIndex != null) {
            filters.add("[$whooshIndex:a]adelay=0:all=1[who]")
            mixInputs.add("[who]")
        }
        if (impactIndex != null) {
            filters.add("[$impactIndex:a]adelay=$peakMs:all=1[imp]")
            mixInputs.add("[imp]")
        }
        if (mixInputs.size == 1) {
            audioMap = mixInputs[0]
        } else if (mixInputs.size > 1) {
            filters.add(
                "${mixInputs.joinToString("")}amix=inputs=${mixInputs.size}" +
                    ":duration=first:normalize=0[aout]"
            )
            audioMap = "[aout]"
        }

        cmd.append("-filter_complex \"${filters.joinToString(";")}\" ")
        cmd.append("-map [vfinal] ")
        if (audioMap != null) cmd.append("-map $audioMap ")
        cmd.append(
            "-c:v libx264 -preset veryfast -crf 23 " +
                "-c:a aac -b:a 256k -movflags +faststart " +
                "\"${outFile.absolutePath}\""
        )
        return Triple(cmd.toString(), totalMs, "")
    }

    fun renderMoment(
        req: RenderRequest,
        outFile: File,
        onProgress: (Int) -> Unit,
        onDone: (Boolean, String) -> Unit
    ) {
        try {
            val (cmd, totalMs, _) = buildCommand(req, outFile)
            FFmpegKit.executeAsync(
                cmd,
                { session ->
                    val ok = ReturnCode.isSuccess(session.returnCode)
                    onDone(ok, if (ok) "" else "Moment ${req.momentNumber} fail ho gaya. Dobara koshish karein.")
                },
                { },
                { stats ->
                    if (totalMs > 0) {
                        val p = ((stats.time * 100) / totalMs).toInt().coerceIn(0, 100)
                        onProgress(p)
                    }
                }
            )
        } catch (e: Exception) {
            onDone(false, "Render start nahi hua: ${e.message}")
        }
    }

    /**
     * Join finished moment clips into one full edited video (re-encode concat).
     * All moment files are 1080x1920 with audio, so the concat filter is safe.
     */
    fun joinFullVideo(
        files: List<File>,
        outFile: File,
        onProgress: (Int) -> Unit,
        onDone: (Boolean, String) -> Unit
    ) {
        try {
            if (files.isEmpty()) {
                onDone(false, "Join karne ke liye koi clip nahi hai.")
                return
            }
            val cmd = StringBuilder()
            cmd.append("ffmpeg -y ")
            for (f in files) cmd.append("-i \"${f.absolutePath}\" ")
            val inputs = StringBuilder()
            for (i in files.indices) inputs.append("[$i:v][$i:a]")
            val totalMs = files.size * 20_000L // estimate; progress is approximate
            cmd.append(
                "-filter_complex \"${inputs}concat=n=${files.size}:v=1:a=1[vout][aout]," +
                    "[vout]format=yuv420p[vfinal]\" " +
                    "-map [vfinal] -map [aout] " +
                    "-c:v libx264 -preset veryfast -crf 23 " +
                    "-c:a aac -b:a 256k -movflags +faststart " +
                    "\"${outFile.absolutePath}\""
            )
            FFmpegKit.executeAsync(
                cmd.toString(),
                { session ->
                    val ok = ReturnCode.isSuccess(session.returnCode)
                    onDone(ok, if (ok) "" else "Full video join fail ho gaya.")
                },
                { },
                { stats ->
                    if (totalMs > 0) {
                        val p = ((stats.time * 100) / totalMs).toInt().coerceIn(0, 100)
                        onProgress(p)
                    }
                }
            )
        } catch (e: Exception) {
            onDone(false, "Join start nahi hua: ${e.message}")
        }
    }
}
