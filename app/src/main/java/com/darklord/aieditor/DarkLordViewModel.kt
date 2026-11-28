package com.darklord.aieditor

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.darklord.aieditor.data.AssetHelper
import com.darklord.aieditor.data.MomentCandidate
import com.darklord.aieditor.data.MomentDetector
import com.darklord.aieditor.data.ProEditor
import com.darklord.aieditor.data.RenderRequest
import com.darklord.aieditor.data.ScanResult
import com.darklord.aieditor.data.ShareHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class FinishedClip(val file: File, val momentNumber: Int)

/**
 * App state. Every heavy step (copy, scan, render, join) runs on
 * Dispatchers.IO — standing rule: no heavy work on the UI thread.
 * A double-tap render guard (isRendering) stops a second render run
 * from starting while one is already going.
 */
class DarkLordViewModel : ViewModel() {

    var pickedName by mutableStateOf("")
        private set
    var pickedSizeMb by mutableStateOf(0.0)
        private set
    var durationSec by mutableStateOf(0.0)
        private set

    var status by mutableStateOf("Video chunein — lambi PUBG recording (10-20 min).")
        private set
    var isBusy by mutableStateOf(false)
        private set
    var progress by mutableStateOf(0)
        private set

    // Scan settings — user sets these BEFORE scanning / editing.
    var momentCount by mutableStateOf(6)
        private set
    var momentLengthSec by mutableStateOf(20)
        private set

    var scanResult by mutableStateOf<ScanResult?>(null)
        private set
    var candidates by mutableStateOf<List<MomentCandidate>>(emptyList())
        private set
    var selectedIds by mutableStateOf<Set<Int>>(emptySet())
        private set

    var customStickerPicked by mutableStateOf(false)
        private set

    var exportProgress by mutableStateOf<Map<Int, Int>>(emptyMap())
        private set
    var currentExportLabel by mutableStateOf("")
        private set
    var finishedClips by mutableStateOf<List<FinishedClip>>(emptyList())
        private set
    var fullVideoFile by mutableStateOf<File?>(null)
        private set

    private var inputFile: File? = null
    private var videoHasAudio: Boolean = false

    // Double-tap render guard.
    private var isRendering: Boolean = false

    fun updateMomentCount(count: Int) {
        momentCount = count.coerceIn(3, 8)
    }

    fun updateMomentLengthSec(seconds: Int) {
        momentLengthSec = seconds.coerceIn(15, 30)
    }

    fun toggleSelect(id: Int) {
        selectedIds = if (selectedIds.contains(id)) selectedIds - id else selectedIds + id
    }

    fun selectAll() {
        selectedIds = candidates.map { it.id }.toSet()
    }

    fun onVideoPicked(context: Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) {
                isBusy = true
                progress = 0
                status = "Video copy ho rahi hai... (lambi video mein waqt lag sakta hai)"
                candidates = emptyList()
                selectedIds = emptySet()
                finishedClips = emptyList()
                fullVideoFile = null
                scanResult = null
            }
            val file = AssetHelper.copyUriToFile(context, uri, "input.mp4")
            withContext(Dispatchers.Main) {
                if (file == null) {
                    isBusy = false
                    status = "Video copy nahi hui. Dobara chunein."
                    return@withContext
                }
                inputFile = file
                pickedName = uri.lastPathSegment ?: "video.mp4"
                pickedSizeMb = file.length() / 1024.0 / 1024.0
                durationSec = MomentDetector.getDurationSec(file)
                videoHasAudio = MomentDetector.hasAudio(file)
                isBusy = false
                status = "Video mil gayi: ${formatTime(durationSec)} lambi. " +
                    "Moments ki tadaad aur length chunein, phir Scan dabayein."
            }
        }
    }

    fun onStickerPicked(context: Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val file = AssetHelper.copyUriToFile(context, uri, "custom_sticker.png")
            withContext(Dispatchers.Main) {
                if (file != null) {
                    customStickerPicked = true
                    status = "Apna sticker lag gaya — ab yehi sticker har moment par aayega."
                } else {
                    status = "Sticker copy nahi hua. Dobara chunein."
                }
            }
        }
    }

    fun startScan() {
        val file = inputFile ?: return
        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) {
                isBusy = true
                progress = 0
                status = "Scan shuru..."
                candidates = emptyList()
                selectedIds = emptySet()
                scanResult = null
            }
            val result = MomentDetector.scan(
                file, momentCount, momentLengthSec.toDouble()
            ) { p, note ->
                progress = p
                status = note
            }
            withContext(Dispatchers.Main) {
                isBusy = false
                durationSec = result.durationSec
                scanResult = result
                if (result.candidates.isEmpty()) {
                    status = "Koi moment nahi mila. Video bohat chhoti ho sakti hai."
                } else {
                    candidates = result.candidates
                    selectedIds = result.candidates.map { it.id }.toSet()
                    status = result.note +
                        " Jin ko rakhna hai, un par tick karein, phir Edit & Export dabayein."
                }
            }
        }
    }

    /** Render every selected moment into its own pro-edited vertical Short. */
    fun renderSelected(context: Context) {
        if (isRendering) return // double-tap guard
        val file = inputFile ?: return
        val chosen = candidates.filter { selectedIds.contains(it.id) }.sortedBy { it.id }
        if (chosen.isEmpty()) {
            status = "Pehle kam az kam aik moment chunein."
            return
        }
        isRendering = true
        viewModelScope.launch(Dispatchers.IO) {
            val outDir = File(context.filesDir, "darklord").apply { mkdirs() }
            val done = mutableListOf<FinishedClip>()
            // Bundled assets once, not per moment.
            val music = AssetHelper.musicBedFile(context)
            val whoosh = AssetHelper.whooshFile(context)
            val impact = AssetHelper.impactFile(context)
            val font = AssetHelper.fontFile(context)
            val customSticker = AssetHelper.customStickerFile(context)
            for ((index, cand) in chosen.withIndex()) {
                withContext(Dispatchers.Main) {
                    isBusy = true
                    exportProgress = emptyMap()
                    currentExportLabel = "Moment ${cand.id} ban raha hai... (${index + 1}/${chosen.size})"
                    status = currentExportLabel
                }
                val titleFile = AssetHelper.writeTextFile(
                    context, "title_${cand.id}.txt", "BEST MOMENT #${cand.id}"
                )
                val sticker = customSticker
                    ?: AssetHelper.stickerFile(context, cand.id)
                val req = RenderRequest(
                    video = file,
                    moment = cand,
                    momentNumber = cand.id,
                    music = music,
                    whoosh = whoosh,
                    impact = impact,
                    sticker = sticker,
                    font = font,
                    titleFile = titleFile,
                    videoHasAudio = videoHasAudio
                )
                val outFile = File(outDir, "dark-lord-moment-${cand.id}.mp4")
                val ok = renderOne(req, outFile, cand.id)
                if (ok) {
                    ShareHelper.saveToGallery(
                        context, outFile, "DarkLord_Moment_${cand.id}.mp4"
                    )
                    done.add(FinishedClip(outFile, cand.id))
                }
            }
            withContext(Dispatchers.Main) {
                isBusy = false
                isRendering = false
                exportProgress = emptyMap()
                currentExportLabel = ""
                finishedClips = done
                status = if (done.size == chosen.size) {
                    "${done.size} Shorts tayyar hain — Gallery (Movies / Dark Lord) mein save ho gayi hain. Share dabakar TikTok par bhejein."
                } else {
                    "${done.size}/${chosen.size} Shorts bani. Jo nahi bani, un ko dobara koshish karein."
                }
            }
        }
    }

    /** Join all finished clips into one full edited video. */
    fun joinFullVideo(context: Context) {
        if (isRendering) return // double-tap guard
        val files = finishedClips.sortedBy { it.momentNumber }.map { it.file }
        if (files.size < 2) {
            status = "Full video ke liye kam az kam 2 clips chahiye."
            return
        }
        isRendering = true
        viewModelScope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) {
                isBusy = true
                progress = 0
                currentExportLabel = "Full video join ho rahi hai..."
                status = currentExportLabel
            }
            val outDir = File(context.filesDir, "darklord").apply { mkdirs() }
            val outFile = File(outDir, "dark-lord-full-video.mp4")
            val ok = joinOne(files, outFile)
            withContext(Dispatchers.Main) {
                isBusy = false
                isRendering = false
                progress = 100
                currentExportLabel = ""
                if (ok) {
                    fullVideoFile = outFile
                    ShareHelper.saveToGallery(
                        context, outFile, "DarkLord_FullVideo.mp4"
                    )
                    status = "Full edited video tayyar hai — Gallery mein save ho gayi."
                } else {
                    status = "Full video join fail ho gayi. Dobara koshish karein."
                }
            }
        }
    }

    /** Suspends until the join finishes (same async-callback wait as renderOne). */
    private suspend fun joinOne(files: List<File>, out: File): Boolean {
        return withContext(Dispatchers.IO) {
            var result: Boolean? = null
            ProEditor.joinFullVideo(
                files, out,
                onProgress = { p -> progress = p },
                onDone = { ok, _ -> result = ok }
            )
            var waited = 0
            while (result == null && waited < 900_000) {
                Thread.sleep(200)
                waited += 200
            }
            result == true
        }
    }

    /** Suspends until one ffmpeg render finishes. */
    private suspend fun renderOne(req: RenderRequest, out: File, momentId: Int): Boolean {
        return withContext(Dispatchers.IO) {
            var result: Boolean? = null
            ProEditor.renderMoment(
                req, out,
                onProgress = { p ->
                    exportProgress = exportProgress + (momentId to p)
                    progress = p
                },
                onDone = { ok, _ -> result = ok }
            )
            // Wait for the async ffmpeg callback (polling is cheap here;
            // the work itself is async inside ffmpeg-kit).
            var waited = 0
            while (result == null && waited < 900_000) {
                Thread.sleep(200)
                waited += 200
            }
            result == true
        }
    }

    fun resetAll() {
        pickedName = ""
        pickedSizeMb = 0.0
        durationSec = 0.0
        status = "Video chunein — lambi PUBG recording (10-20 min)."
        isBusy = false
        progress = 0
        candidates = emptyList()
        selectedIds = emptySet()
        customStickerPicked = false
        exportProgress = emptyMap()
        currentExportLabel = ""
        finishedClips = emptyList()
        fullVideoFile = null
        scanResult = null
        inputFile = null
    }

    companion object {
        fun formatTime(totalSec: Double): String {
            val s = totalSec.toInt()
            val m = s / 60
            val r = s % 60
            return if (m > 0) "$m min $r sec" else "$r sec"
        }
    }
}
