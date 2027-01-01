package com.dpx.breeze.ui.screens

import com.dpx.breeze.R
import com.dpx.breeze.uiText

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import coil.imageLoader
import coil.request.ImageRequest
import com.dpx.breeze.data.ListeningRanks
import com.dpx.breeze.data.WrappedPeriodStats
import com.dpx.breeze.data.WrappedScope
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal enum class Edition(val label: String, val tint: Int) {
    TIME("Listening time", 0xFFB3A4FF.toInt()),
    SONGS("Top songs", 0xFF83F4CD.toInt()),
    ARTISTS("Top artists", 0xFFFFA480.toInt()),
    SIGNATURE("Listening signature", 0xFFFFAAD2.toInt()),
    PASS("Sound Pass", 0xFFFFDC81.toInt());

    fun summary(stats: WrappedPeriodStats): String = with(stats) {
        val minutes = ListeningRanks.formatMinutes(minutesListened) + (" " + uiText(R.string.ui_minutes))
        val song = topTracks.firstOrNull()
        val artist = topArtists.firstOrNull()
        val level = rankProgress.current
        when (this@Edition) {
            TIME -> "$minutes, $hoursLabel hours, $totalStreams streams"
            SONGS -> topTracks.mapIndexed { i, t -> "" + (i + 1) + ". " + t.cleanTitle + " \u2014 " + t.cleanArtist }.joinToString("\n")
            ARTISTS -> topArtists.mapIndexed { i, a -> "" + (i + 1) + ". " + a.name }.joinToString("\n")
            SIGNATURE -> archetype.title + " \u00b7 Level " + level.level + " \u00b7 " + level.title
            PASS -> listOfNotNull(
                "$minutes, $totalStreams streams", archetype.title,
                song?.let { "Top song \u00b7 " + it.cleanTitle + (" " + uiText(R.string.ui_by) + " ") + it.cleanArtist },
                artist?.let { "Top artist \u00b7 " + it.name }
            ).joinToString("\n")
        }
    }
}

// The pager and the share intent use the same 4:5 print. Render once off the UI thread.
internal suspend fun renderEdition(context: Context, stats: WrappedPeriodStats, edition: Edition): Bitmap =
    withContext(Dispatchers.Default) {
        val track = stats.topTracks.firstOrNull()?.item?.artUri
        val artist = stats.topArtists.firstOrNull()?.sampleArtUri
        val uri = when (edition) {
            Edition.SIGNATURE -> null
            Edition.ARTISTS -> artist
            else -> track ?: artist
        }
        val art = if (uri.isNullOrBlank()) null else withTimeoutOrNull(1200L) {
            val request = ImageRequest.Builder(context).data(uri).size(720, 720).allowHardware(false).build()
            (context.imageLoader.execute(request).drawable as? BitmapDrawable)?.bitmap
        }
        val bitmap = Bitmap.createBitmap(1080, 1350, Bitmap.Config.ARGB_8888)
        Poster(Canvas(bitmap), stats, edition, art).draw()
        bitmap.prepareToDraw()
        bitmap
    }

private class Poster(
    val canvas: Canvas,
    val stats: WrappedPeriodStats,
    val edition: Edition,
    val art: Bitmap?
) {
    private val black = 0xFF111019.toInt()
    private val cream = 0xFFFFF6E5.toInt()
    private val accent = edition.tint
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val type = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }
    private val ink = when (edition) {
        Edition.SIGNATURE, Edition.SONGS -> cream
        else -> black
    }
    private val track = stats.topTracks.firstOrNull()
    private val artist = stats.topArtists.firstOrNull()
    private val minutes = ListeningRanks.formatMinutes(stats.minutesListened)
    private val rank = stats.rankProgress.current

    private fun text(value: String, x: Int, y: Int, size: Int, width: Int, color: Int = ink, right: Boolean = false) {
        val single = value.replace('\n', ' ').replace('\r', ' ')
        type.color = color
        type.textAlign = if (right) Paint.Align.RIGHT else Paint.Align.LEFT
        type.textSize = size.toFloat()
        type.letterSpacing = if (size >= 70) -0.045f else if (size <= 26) 0.08f else 0f
        val length = type.measureText(single)
        if (length > width) type.textSize *= (width / length).coerceAtLeast(0.6f)
        val line = TextUtils.ellipsize(single, type, width.toFloat(), TextUtils.TruncateAt.END)
        canvas.drawText(line.toString(), x.toFloat(), y.toFloat(), type)
    }

    private fun block(x: Int, y: Int, w: Int, h: Int, color: Int, radius: Float = 0f) {
        paint.color = color
        canvas.drawRoundRect(x.toFloat(), y.toFloat(), (x+w).toFloat(), (y+h).toFloat(), radius, radius, paint)
    }

    private fun disc(x: Int, y: Int, radius: Int, color: Int) {
        paint.color = color
        canvas.drawCircle(x.toFloat(), y.toFloat(), radius.toFloat(), paint)
    }

    private fun cover(x: Int, y: Int, side: Int, radius: Float) {
        val box = RectF(x.toFloat(), y.toFloat(), (x+side).toFloat(), (y+side).toFloat())
        canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(box, radius, radius, Path.Direction.CW) })
        if (art != null) {
            val d = minOf(art.width, art.height)
            val left = (art.width-d)/2
            val top = (art.height-d)/2
            paint.alpha = 255
            canvas.drawBitmap(art, Rect(left, top, left+d, top+d), box, paint)
        } else {
            block(x, y, side, side, black)
            repeat(12) { i -> disc(x+side/3, y+side, side*(13-i)/10, if (i%2 == 0) accent else black) }
        }
        canvas.restore()
    }

    fun draw() {
        val bg = when (edition) {
            Edition.SONGS, Edition.SIGNATURE -> black
            Edition.PASS -> cream
            else -> accent
        }
        canvas.drawColor(bg)
        val period = if (stats.scope == WrappedScope.WEEKLY) stats.periodSubtitle else stats.periodLabel
        text("Breeze Wrapped", 62, 94, 46, 465)
        text(period.uppercase(Locale.US), 1018, 91, 25, 455, right = true)
        block(62, 132, 956, 3, ink)
        when (edition) {
            Edition.TIME -> time()
            Edition.SONGS -> chart(false)
            Edition.ARTISTS -> chart(true)
            Edition.SIGNATURE -> signature()
            Edition.PASS -> pass()
        }
    }

    private fun time() {
        text(uiText(R.string.ui_minutes_listened), 62, 225, 26, 940)
        text(minutes, 48, 470, 270, 975)
        disc(812, 1060, 515, black)
        repeat(24) { i ->
            val radius = 494-i*11
            disc(812, 1060, radius, 0xFF373444.toInt())
            disc(812, 1060, radius-3, black)
        }
        disc(812, 1060, 221, cream)
        cover(603, 851, 418, 209f)
        disc(812, 1060, 13, black)
        text(stats.hoursLabel, 62, 678, 87, 305)
        text(uiText(R.string.ui_hours), 62, 724, 24, 290)
        text(stats.totalStreams.toString(), 62, 855, 78, 245)
        text(uiText(R.string.ui_streams), 62, 900, 24, 214)
        text("01 / 05", 62, 1270, 25, 210)
    }

    private fun chart(artists: Boolean) {
        val highlight = if (artists) black else accent
        text(if (artists) uiText(R.string.ui_top_artists) else uiText(R.string.ui_top_songs), 56, 270, 116, 950, highlight)
        if (artists) {
            repeat(5) { i -> disc(258, 548, 212-i*10, if (i%2 == 0) black else accent) }
            cover(96, 386, 324, 162f)
        } else {
            canvas.save()
            canvas.rotate(-7f, 266f, 547f)
            block(79, 360, 374, 374, accent, 22f)
            canvas.restore()
            cover(79, 360, 374, 22f)
        }
        text("01", 514, 462, 130, 440, highlight)
        text(if (artists) artist?.name.orEmpty() else track?.cleanTitle.orEmpty(), 520, 555, 68, 493)
        text(if (artists) "" + artist?.sharePercent + "% of plays" else track?.cleanArtist.orEmpty(), 520, 620, 36, 493)
        val plays = if (artists) artist?.playCount else track?.playCount
        text(if (plays == 1) uiText(R.string.ui_1_play) else uiText(R.string.ui_x1_plays, plays), 520, 693, 38, 490, highlight)
        val count = if (artists) stats.topArtists.size else stats.topTracks.size
        for (i in 1 until count.coerceAtMost(5)) {
            val y = 815 + (i-1)*111
            block(62, y, 956, 2, if (artists) 0x40000000 else 0x40FFFFFF)
            text("0" + (i+1), 62, y+68, 31, 80, highlight)
            if (artists) {
                val row = stats.topArtists[i]
                text(row.name, 168, y+71, 47, 650)
                text(row.playCount.toString(), 1018, y+68, 36, 176, right = true)
            } else {
                val row = stats.topTracks[i]
                text(row.cleanTitle, 168, y+48, 40, 659)
                text(row.cleanArtist, 168, y+86, 28, 659, 0xFFBFBCCA.toInt())
                text(row.playCount.toString(), 1018, y+68, 36, 176, accent, true)
            }
        }
        text(if (artists) "03 / 05" else "02 / 05", 62, 1300, 23, 230, highlight)
        text(uiText(R.string.ui_plays_alt), 1018, 1300, 23, 230, highlight, true)
    }

    private fun signature() {
        val petals = 9 + (stats.archetype.code.hashCode() and 7)
        paint.shader = LinearGradient(150f, 140f, 840f, 825f, accent, 0xFF9382FF.toInt(), Shader.TileMode.CLAMP)
        canvas.save()
        repeat(petals) {
            canvas.drawOval(462f, 176f, 618f, 560f, paint)
            canvas.rotate(360f/petals, 540f, 513f)
        }
        canvas.restore()
        paint.shader = null
        disc(540, 513, 128, black)
        text("LVL", 504, 485, 26, 80, accent)
        text(rank.level.toString().padStart(2, '0'), 477, 585, 112, 135, cream)
        text(uiText(R.string.ui_my_listening_signature), 62, 933, 26, 955, accent)
        text(stats.archetype.title, 55, 1068, 112, 960)
        text(stats.archetype.tags.joinToString("  /  "), 62, 1148, 38, 948)
        block(62, 1210, 956, 3, accent)
        text("04 / 05", 62, 1287, 25, 240, accent)
        text(rank.title, 1018, 1287, 38, 698, accent, true)
    }

    private fun pass() {
        text(uiText(R.string.ui_sound_pass), 56, 275, 119, 965)
        block(62, 329, 956, 435, black, 34f)
        cover(84, 351, 391, 19f)
        text(uiText(R.string.ui_minutes_alt), 526, 425, 25, 432, accent)
        text(minutes, 521, 525, 98, 452, cream)
        text(uiText(R.string.ui_streams), 526, 611, 25, 440, accent)
        text(stats.totalStreams.toString(), 521, 701, 87, 452, cream)
        text(uiText(R.string.ui_top_song), 62, 847, 25, 455)
        text(uiText(R.string.ui_top_artist), 558, 847, 25, 455)
        text(track?.cleanTitle ?: "\u2014", 62, 922, 54, 447)
        text(artist?.name ?: "\u2014", 558, 922, 54, 450)
        text(track?.cleanArtist.orEmpty(), 62, 978, 32, 447)
        text(artist?.let { "" + it.sharePercent + "% of plays" }.orEmpty(), 558, 978, 32, 450)
        repeat(44) { block(62+it*22, 1035, 12, 3, black) }
        disc(0, 1035, 29, black)
        disc(1080, 1035, 29, black)
        text(stats.archetype.title, 62, 1140, 74, 945)
        text("LVL " + rank.level + "  /  " + rank.title, 62, 1215, 32, 930)
        repeat(88) { i ->
            val h = 10 + ((i*37 + stats.totalStreams) and 47)
            block(62+i*11, 1281-h/2, 6, h, black, 3f)
        }
    }
}

internal suspend fun shareEdition(context: Context, edition: Edition, stats: WrappedPeriodStats, bitmap: Bitmap) {
    val uri = withContext(Dispatchers.IO) {
        try {
            val dir = File(context.cacheDir, "shared").apply { mkdirs() }
            // A receiving app may read the previous URI after another share.
            val cutoff = System.currentTimeMillis() - 24L * 60 * 60 * 1000
            dir.listFiles()?.filter { it.name.startsWith("breeze_wrapped_") && it.lastModified() < cutoff }
                ?.forEach { it.delete() }
            val file = File.createTempFile("breeze_wrapped_", ".png", dir)
            file.outputStream().buffered().use {
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) return@withContext null
            }
            FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        } catch (_: java.io.IOException) {
            null
        }
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = if (uri == null) "text/plain" else "image/png"
        putExtra(Intent.EXTRA_TEXT, "Breeze Wrapped \u00b7 " + stats.badgeLabel + "\n" + edition.summary(stats))
        if (uri != null) {
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
    context.startActivity(Intent.createChooser(intent, (uiText(R.string.ui_share) + " ") + edition.label))
}
