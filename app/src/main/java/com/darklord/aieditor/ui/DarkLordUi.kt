package com.darklord.aieditor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.darklord.aieditor.DarkLordViewModel
import com.darklord.aieditor.DarkLordViewModel.Companion.formatTime
import com.darklord.aieditor.FinishedClip
import com.darklord.aieditor.data.MomentCandidate
import com.darklord.aieditor.data.ShareHelper

enum class DarkLordTab(val label: String, val icon: ImageVector) {
    Home("Home", Icons.Filled.Home),
    Moments("Moments", Icons.Filled.Movie),
    Export("Export", Icons.Filled.Share),
    About("About", Icons.Filled.Info)
}

@Composable
fun DarkLordScreen(
    viewModel: DarkLordViewModel,
    tab: DarkLordTab,
    onTabChange: (DarkLordTab) -> Unit,
    onPickVideo: () -> Unit,
    onPickSticker: () -> Unit
) {
    Scaffold(
        bottomBar = {
            NavigationBar(containerColor = CardBg) {
                for (t in DarkLordTab.values()) {
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { onTabChange(t) },
                        icon = { Icon(t.icon, contentDescription = t.label) },
                        label = { Text(t.label, fontSize = 11.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = DarkRed,
                            selectedTextColor = DarkRed,
                            unselectedIconColor = MutedText,
                            unselectedTextColor = MutedText,
                            indicatorColor = Color(0xFF1F2937)
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(DarkBg)
                .padding(innerPadding)
        ) {
            when (tab) {
                DarkLordTab.Home -> HomeScreen(viewModel, onPickVideo)
                DarkLordTab.Moments -> MomentsScreen(viewModel, onPickSticker)
                DarkLordTab.Export -> ExportScreen(viewModel)
                DarkLordTab.About -> AboutScreen()
            }
        }
    }
}

@Composable
private fun ScreenColumn(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.Top
    ) {
        content()
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        color = DarkRed,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(modifier = Modifier.height(6.dp))
}

@Composable
private fun StatusBlock(viewModel: DarkLordViewModel) {
    Text(text = viewModel.status, color = LightText, fontSize = 14.sp)
    if (viewModel.isBusy) {
        Spacer(modifier = Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(color = DarkRed)
            Spacer(modifier = Modifier.width(12.dp))
            LinearProgressIndicator(
                progress = viewModel.progress / 100f,
                color = DarkRed,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Text(text = "${viewModel.progress}%", color = MutedText, fontSize = 12.sp)
    }
}

@Composable
private fun HomeScreen(viewModel: DarkLordViewModel, onPickVideo: () -> Unit) {
    ScreenColumn {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Bolt, contentDescription = null, tint = DarkRed)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "DARK LORD",
                color = DarkRed,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = "AI Editor • PUBG clips se pro Shorts",
            color = MutedText,
            fontSize = 14.sp
        )
        Text(
            text = "Lambi video do, best moments khud niklenge, pro edit ke saath Shorts banenge.",
            color = MutedText,
            fontSize = 12.sp
        )
        Spacer(modifier = Modifier.height(16.dp))

        SectionTitle("1. Video chunein / Pick a video")
        Button(
            onClick = onPickVideo,
            enabled = !viewModel.isBusy,
            colors = ButtonDefaults.buttonColors(containerColor = DarkRed, contentColor = Color.White),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Filled.VideoLibrary, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Gallery se lambi video chunein (10-20 min)", fontWeight = FontWeight.Bold)
        }
        if (viewModel.pickedName.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Video: ${viewModel.pickedName} • " +
                    "${String.format("%.1f", viewModel.pickedSizeMb)} MB • " +
                    formatTime(viewModel.durationSec),
                color = LightText,
                fontSize = 13.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Nayi video chunein (reset karein)",
                color = DarkRed,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { viewModel.resetAll() }
            )
        }
        Spacer(modifier = Modifier.height(16.dp))

        SectionTitle("2. Moments ki setting")
        Text(
            text = "Kitne moments chahiye aur har moment kitna lamba ho — " +
                "ye setting scan se pehle badli ja sakti hai.",
            color = MutedText,
            fontSize = 12.sp
        )
        Spacer(modifier = Modifier.height(8.dp))
        StepperRow(
            label = "Moments",
            value = "${viewModel.momentCount}",
            onMinus = { viewModel.updateMomentCount(viewModel.momentCount - 1) },
            onPlus = { viewModel.updateMomentCount(viewModel.momentCount + 1) },
            enabled = !viewModel.isBusy
        )
        Spacer(modifier = Modifier.height(8.dp))
        StepperRow(
            label = "Har moment ki length",
            value = "${viewModel.momentLengthSec} sec",
            onMinus = { viewModel.updateMomentLengthSec(viewModel.momentLengthSec - 5) },
            onPlus = { viewModel.updateMomentLengthSec(viewModel.momentLengthSec + 5) },
            enabled = !viewModel.isBusy
        )
        Spacer(modifier = Modifier.height(16.dp))

        SectionTitle("3. Best moments dhoondein / Scan")
        Text(
            text = "App awaaz (goli / excitement) aur scene change se best moments nikalti hai. " +
                "Ye signal hain, insani faisla nahi — is liye aap khud check karke chunte hain.",
            color = MutedText,
            fontSize = 12.sp
        )
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = { viewModel.startScan() },
            enabled = !viewModel.isBusy && viewModel.pickedName.isNotEmpty(),
            colors = ButtonDefaults.buttonColors(containerColor = DarkRed, contentColor = Color.White),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Filled.Search, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Scan karein", fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(16.dp))
        StatusBlock(viewModel)
        if (viewModel.candidates.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "${viewModel.candidates.size} moments mile — Moments tab mein dekhein.",
                color = DarkGreen,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = "Imaandaar baat: app signal se moments dhoondti hai — kuch ache moments " +
                "chhoot sakte hain, kuch kamzor bhi aa sakte hain. Is liye preview aur aap ki " +
                "pasand zaroori hai. Lambi video scan / edit karne mein waqt lagta hai.",
            color = MutedText,
            fontSize = 11.sp
        )
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun StepperRow(
    label: String,
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    enabled: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, color = LightText, fontSize = 14.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = onMinus,
                enabled = enabled,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = DarkRed)
            ) {
                Text("−", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = value,
                color = LightText,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.width(12.dp))
            OutlinedButton(
                onClick = onPlus,
                enabled = enabled,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = DarkRed)
            ) {
                Text("+", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun MomentsScreen(viewModel: DarkLordViewModel, onPickSticker: () -> Unit) {
    val context = LocalContext.current
    ScreenColumn {
        SectionTitle("Best Moments")
        if (viewModel.candidates.isEmpty()) {
            Text(
                text = "Abhi koi moments nahi hain. Pehle Home tab se video chunein aur Scan dabayein.",
                color = MutedText,
                fontSize = 14.sp
            )
            Spacer(modifier = Modifier.height(16.dp))
            StatusBlock(viewModel)
        } else {
            if (viewModel.scanResult?.usedFallback == true) {
                Text(
                    text = "Note: video mein awaaz nahi mili, is liye ye barabar waqfon " +
                        "par banaye gaye hisse hain — 'best' moments nahi.",
                    color = Color(0xFFF59E0B),
                    fontSize = 13.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${viewModel.selectedIds.size} / ${viewModel.candidates.size} chune gaye",
                    color = MutedText,
                    fontSize = 13.sp
                )
                Text(
                    text = "Sab chunein",
                    color = DarkRed,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { viewModel.selectAll() }
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            for (cand in viewModel.candidates) {
                MomentRow(
                    candidate = cand,
                    checked = viewModel.selectedIds.contains(cand.id),
                    onToggle = { viewModel.toggleSelect(cand.id) }
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = onPickSticker,
                enabled = !viewModel.isBusy,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = DarkGreen),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.Image, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    if (viewModel.customStickerPicked) "Apna sticker lag gaya ✓ (badalne ke liye dobara chunein)"
                    else "Apna sticker chunein (optional — warna funny sticker lagega)"
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = { viewModel.renderSelected(context) },
                enabled = !viewModel.isBusy && viewModel.selectedIds.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = DarkRed, contentColor = Color.White),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Edit & Export (${viewModel.selectedIds.size})", fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Har moment par: 9:16 vertical crop, colour grade, peak par zoom, " +
                    "\"BEST MOMENT\" title, funny sticker, DARK LORD watermark, " +
                    "SUBSCRIBE end card, music + whoosh + impact sound.",
                color = MutedText,
                fontSize = 12.sp
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun MomentRow(
    candidate: MomentCandidate,
    checked: Boolean,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(CardBg, RoundedCornerShape(10.dp))
            .border(1.dp, if (checked) DarkRed else Color.Transparent, RoundedCornerShape(10.dp))
            .clickable { onToggle() }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = { onToggle() },
            colors = CheckboxDefaults.colors(checkedColor = DarkRed, checkmarkColor = Color.White)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Moment ${candidate.id} • ${formatTime(candidate.startSec)} — " +
                    formatTime(candidate.startSec + candidate.durationSec),
                color = LightText,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Score: ${candidate.score}/100 • " +
                    "Peak ${String.format("%.1f", candidate.peakDb)} dB • " +
                    "Scene changes: ${candidate.sceneChanges}",
                color = MutedText,
                fontSize = 12.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .background(Color(0xFF333338), RoundedCornerShape(3.dp))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(candidate.score / 100f)
                        .height(6.dp)
                        .background(DarkRed, RoundedCornerShape(3.dp))
                )
            }
        }
        if (checked) {
            Icon(Icons.Filled.Check, contentDescription = null, tint = DarkRed)
        }
    }
}

@Composable
private fun ExportScreen(viewModel: DarkLordViewModel) {
    val context = LocalContext.current
    ScreenColumn {
        SectionTitle("Export")
        if (viewModel.currentExportLabel.isNotEmpty()) {
            Text(text = viewModel.currentExportLabel, color = LightText, fontSize = 14.sp)
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = viewModel.progress / 100f,
                color = DarkRed,
                modifier = Modifier.fillMaxWidth()
            )
            Text(text = "${viewModel.progress}%", color = MutedText, fontSize = 12.sp)
            Spacer(modifier = Modifier.height(12.dp))
        }
        if (viewModel.exportProgress.isNotEmpty()) {
            for ((id, p) in viewModel.exportProgress) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Moment $id",
                        color = LightText,
                        fontSize = 13.sp,
                        modifier = Modifier.width(90.dp)
                    )
                    LinearProgressIndicator(
                        progress = p / 100f,
                        color = DarkGreen,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = "$p%", color = MutedText, fontSize = 12.sp)
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
        if (viewModel.finishedClips.isEmpty() && viewModel.currentExportLabel.isEmpty()) {
            Text(
                text = "Abhi koi tayyar clip nahi hai. Moments tab se Edit & Export dabayein.",
                color = MutedText,
                fontSize = 14.sp
            )
        }
        if (viewModel.finishedClips.isNotEmpty()) {
            SectionTitle("Tayyar Shorts")
            Text(
                text = "Gallery mein save ho gayi hain: Movies / Dark Lord",
                color = MutedText,
                fontSize = 12.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            for (clip in viewModel.finishedClips) {
                ClipRow(clip = clip, onShare = { ShareHelper.shareVideo(context, clip.file) })
                Spacer(modifier = Modifier.height(8.dp))
            }
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = { viewModel.joinFullVideo(context) },
                enabled = !viewModel.isBusy && viewModel.finishedClips.size >= 2,
                colors = ButtonDefaults.buttonColors(containerColor = DarkGreen, contentColor = Color.Black),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.Movie, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Full Edited Video Banao (sab clips join)", fontWeight = FontWeight.Bold)
            }
        }
        if (viewModel.fullVideoFile != null) {
            Spacer(modifier = Modifier.height(12.dp))
            val full = viewModel.fullVideoFile!!
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CardBg, RoundedCornerShape(10.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Full Video • ${full.name}",
                    color = LightText,
                    fontSize = 13.sp,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = { ShareHelper.shareVideo(context, full) },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = DarkGreen)
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Share")
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        StatusBlock(viewModel)
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun ClipRow(clip: FinishedClip, onShare: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(CardBg, RoundedCornerShape(10.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = clip.file.name,
            color = LightText,
            fontSize = 13.sp,
            modifier = Modifier.weight(1f)
        )
        OutlinedButton(
            onClick = onShare,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = DarkRed)
        ) {
            Icon(Icons.Filled.Share, contentDescription = null)
            Spacer(modifier = Modifier.width(4.dp))
            Text("Share")
        }
    }
}

@Composable
private fun AboutScreen() {
    ScreenColumn {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Bolt, contentDescription = null, tint = DarkRed)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "DARK LORD AI Editor",
                color = DarkRed,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Text(text = "Version 1.0.0 • Fully offline", color = MutedText, fontSize = 13.sp)
        Spacer(modifier = Modifier.height(16.dp))
        SectionTitle("Ye app kya karti hai")
        AboutLine("• Lambi PUBG video (10-20 min) se best moments khud dhoondti hai — awaaz aur scene change se.")
        AboutLine("• Har moment ko pro edit karti hai: 9:16 vertical, colour grade, peak par zoom, title, funny sticker, watermark, SUBSCRIBE end card, music + sound effects.")
        AboutLine("• Har moment alag Short (1080x1920) banata hai, aur sab ko join karke aik full edited video bhi banata hai.")
        AboutLine("• Share dabakar TikTok ya kisi bhi app par bhejein.")
        Spacer(modifier = Modifier.height(16.dp))
        SectionTitle("Imaandaar baat")
        AboutLine("• Ye app poori tarah offline hai — koi internet, koi account, koi server nahi. Aap ki video kabhi phone se bahar nahi jati.")
        AboutLine("• Moments signal se milte hain — kuch ache moments chhoot sakte hain. Is liye aap khud chunte hain.")
        AboutLine("• AI yahan 'detection + edit' hai — koi asli dimagh nahi. Jo aap ko pasand na aaye, use hata dein.")
        AboutLine("• Lambi video scan aur edit karne mein waqt lagta hai — 1080p render phone par slow ho sakta hai.")
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "DARK LORD • PUBG Mobile clips, pro edit, no upload.",
            color = MutedText,
            fontSize = 12.sp
        )
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun AboutLine(text: String) {
    Text(text = text, color = LightText, fontSize = 14.sp)
    Spacer(modifier = Modifier.height(8.dp))
}
