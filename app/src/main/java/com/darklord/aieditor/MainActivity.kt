package com.darklord.aieditor

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.darklord.aieditor.ui.DarkLordScreen
import com.darklord.aieditor.ui.DarkLordTab
import com.darklord.aieditor.ui.DarkLordTheme

class MainActivity : ComponentActivity() {

    private val viewModel: DarkLordViewModel by viewModels()

    private var currentTab by mutableStateOf(DarkLordTab.Home)

    private val pickVideo = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            currentTab = DarkLordTab.Home
            viewModel.onVideoPicked(this, uri)
        }
    }

    private val pickSticker = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) viewModel.onStickerPicked(this, uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            DarkLordTheme {
                DarkLordScreen(
                    viewModel = viewModel,
                    tab = currentTab,
                    onTabChange = { currentTab = it },
                    onPickVideo = { pickVideo.launch("video/*") },
                    onPickSticker = { pickSticker.launch("image/*") }
                )
            }
        }
    }
}
