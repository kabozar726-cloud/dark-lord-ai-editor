package com.darklord.aieditor.data

import android.content.Context
import android.net.Uri
import java.io.File

/**
 * Bundled assets + file helpers. Everything is copied from the APK assets
 * into app filesDir on first use, so ffmpeg can read real file paths.
 * All bundled audio is copyright-safe (synthesised / original beds).
 */
object AssetHelper {

    const val MUSIC_BED_ASSET = "music-bed.mp3"
    const val WHOOSH_ASSET = "whoosh.mp3"
    const val IMPACT_ASSET = "impact.mp3"
    const val FONT_ASSET = "DejaVuSans-Bold.ttf"

    /** Bundled funny stickers — original drawn text shapes, no copyrighted memes. */
    val STICKER_ASSETS = listOf(
        "stickers/sticker_lol.png",
        "stickers/sticker_haha.png",
        "stickers/sticker_wow.png",
        "stickers/sticker_boom.png"
    )

    // Gallery URIs are not file paths: copy the picked file where ffmpeg can read it.
    // For a long video this copy takes a while — the UI says so honestly.
    fun copyUriToFile(context: Context, uri: Uri, name: String): File? {
        return try {
            val out = File(context.filesDir, name)
            context.contentResolver.openInputStream(uri)?.use { input ->
                out.outputStream().use { output -> input.copyTo(output) }
            }
            if (out.exists() && out.length() > 0) out else null
        } catch (e: Exception) {
            null
        }
    }

    /** Copy one bundled asset into filesDir (once) and return the file. */
    fun assetFile(context: Context, assetName: String): File? {
        return try {
            val out = File(context.filesDir, assetName.substringAfterLast("/"))
            if (!out.exists() || out.length() == 0L) {
                context.assets.open(assetName).use { input ->
                    out.outputStream().use { output -> input.copyTo(output) }
                }
            }
            if (out.exists() && out.length() > 0) out else null
        } catch (e: Exception) {
            null
        }
    }

    fun fontFile(context: Context): File? {
        return assetFile(context, FONT_ASSET)
    }

    fun musicBedFile(context: Context): File? {
        return assetFile(context, MUSIC_BED_ASSET)
    }

    fun whooshFile(context: Context): File? {
        return assetFile(context, WHOOSH_ASSET)
    }

    fun impactFile(context: Context): File? {
        return assetFile(context, IMPACT_ASSET)
    }

    /** Bundled sticker for moment number N (cycles LOL / HAHA / WOW / BOOM). */
    fun stickerFile(context: Context, momentNumber: Int): File? {
        val name = STICKER_ASSETS[(momentNumber - 1).mod(STICKER_ASSETS.size)]
        return assetFile(context, name)
    }

    /** The user's own sticker image, if they picked one (else null). */
    fun customStickerFile(context: Context): File? {
        val f = File(context.filesDir, "custom_sticker.png")
        return if (f.exists() && f.length() > 0) f else null
    }

    /**
     * Write text to a .txt file for drawtext textfile=.
     * Apostrophes in drawtext=text='...' render EMPTY (the commonly suggested
     * '\'' escape parses but shows nothing) — textfile is the only safe way.
     */
    fun writeTextFile(context: Context, name: String, text: String): File? {
        return try {
            val out = File(context.filesDir, name)
            out.writeText(text)
            out
        } catch (e: Exception) {
            null
        }
    }
}
