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
