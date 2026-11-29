package com.example.mania4k

import android.content.Context
import android.graphics.*
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream
import kotlin.math.abs

class MainActivity : ComponentActivity() {

    private lateinit var gameView: ManiaGameView

    private val importOszLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let { loadOszFile(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableFullScreen()

        gameView = ManiaGameView(this) {
            importOszLauncher.launch(arrayOf("*/*"))
        }
        setContentView(gameView)
    }

    private fun enableFullScreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun loadOszFile(uri: Uri) {
        try {
            val extractDir = File(cacheDir, "current_map").apply {
                deleteRecursively()
                mkdirs()
            }

            contentResolver.openInputStream(uri)?.use { inputStream ->
                ZipInputStream(inputStream).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            val outFile = File(extractDir, File(entry.name).name)
                            FileOutputStream(outFile).use { out ->
                                zip.copyTo(out)
                            }
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
            }

            val osuFiles = extractDir.listFiles { f -> f.extension.equals("osu", true) }
            if (osuFiles.isNullOrEmpty()) {
                Toast.makeText(this, "No .osu file found inside .osz!", Toast.LENGTH_SHORT).show()
                return
            }

            val parsedMaps = osuFiles.mapNotNull { OsuParser.parse(it, extractDir) }
            val chosenMap = parsedMaps.firstOrNull { it.keyCount == 4 } ?: parsedMaps.firstOrNull()

            if (chosenMap == null || !chosenMap.audioFile.exists()) {
                Toast.makeText(this, "Could not load beatmap or audio.", Toast.LENGTH_SHORT).show()
                return
            }

            gameView.startBeatmap(chosenMap)
            Toast.makeText(this, "Loaded: ${chosenMap.title}", Toast.LENGTH_SHORT).show()

        } catch (e: Exception) {
            Toast.makeText(this, "Import error: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    override fun onPause() {
        super.onPause()
        gameView.pauseGame()
    }

    override fun onDestroy() {
        super.onDestroy()
        gameView.releaseAudio()
    }
}

data class ManiaNote(
    val lane: Int,
    val timeMs: Long,
    val endTimeMs: Long,
    var hit: Boolean = false,
    var missed: Boolean = false
)

data class Beatmap(
    val title: String,
    val keyCount: Int,
    val audioFile: File,
    val notes: List<ManiaNote>
)

object OsuParser {
    fun parse(osuFile: File, dir: File): Beatmap? {
        var section = ""
        var title = osuFile.nameWithoutExtension
        var audioFilename = ""
        var keyCount = 4
        val notes = mutableListOf<ManiaNote>()

        osuFile.forEachLine { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("//")) return@forEachLine

            if (line.startsWith("[") && line.endsWith("]")) {
                section = line
                return@forEachLine
            }

            when (section) {
                "[General]" -> {
                    if (line.startsWith("AudioFilename:")) {
                        audioFilename = line.substringAfter(":").trim()
                    }
                }
                "[Metadata]" -> {
                    if (line.startsWith("Title:")) {
                        title = line.substringAfter(":").trim()
                    }
                }
                "[Difficulty]" -> {
                    if (line.startsWith("CircleSize:")) {
                        keyCount = line.substringAfter(":").trim().toFloatOrNull()?.toInt() ?: 4
                    }
                }
                "[HitObjects]" -> {
                    val parts = line.split(",")
                    if (parts.size >= 5) {
                        val x = parts[0].toIntOrNull() ?: 0
                        val time = parts[2].toLongOrNull() ?: 0L
                        val type = parts[3].toIntOrNull() ?: 1

                        val lane = ((x * 4) / 512).coerceIn(0, 3)
                        val isHold = (type and 128) != 0
                        val endTime = if (isHold && parts.size >= 6) {
                            parts[5].substringBefore(":").toLongOrNull() ?: time
                        } else {
                            time
                        }

                        notes.add(ManiaNote(lane, time, endTime))
                    }
                }
            }
        }

        if (audioFilename.isEmpty() || notes.isEmpty()) return null
        return Beatmap(title, keyCount, File(dir, audioFilename), notes.sortedBy { it.timeMs })
    }
}

class ManiaGameView(
    context: Context,
    private val onImportClicked: () -> Unit
) : View(context) {

    private var mediaPlayer: MediaPlayer? = null
    private var currentMap: Beatmap? = null
    private var score = 0
    private var combo = 0
    private var lastJudgment = ""
    private var judgmentAlpha = 0

    private val lanePressed = BooleanArray(4)
    private val scrollSpeed = 1.15f
    private val perfectWindow = 55L
    private val goodWindow = 135L
    private val missWindow = 180L

    private val importButtonRect = RectF()

    private val bgPaint = Paint().apply { color = Color.parseColor("#0F111A") }
    private val laneLinePaint = Paint().apply { color = Color.parseColor("#2A2E45"); strokeWidth = 3f }
    private val hitLinePaint = Paint().apply { color = Color.parseColor("#00E5FF"); strokeWidth = 8f }
    private val keyIdlePaint = Paint().apply { color = Color.parseColor("#1A1D2E") }
    private val keyPressedPaint = Paint().apply { color = Color.parseColor("#394263") }
    private val noteBluePaint = Paint().apply { color = Color.parseColor("#00E5FF") }
    private val noteWhitePaint = Paint().apply { color = Color.parseColor("#FFFFFF") }
    private val holdBodyPaint = Paint().apply { color = Color.parseColor("#8000E5FF") }
    private val buttonPaint = Paint().apply { color = Color.parseColor("#FF4081") }
    private val textPaint = Paint().apply { color = Color.WHITE; textSize = 44f; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true }
    private val judgmentPaint = Paint().apply { color = Color.parseColor("#FFD740"); textSize = 64f; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true }

    fun startBeatmap(map: Beatmap) {
        releaseAudio()
        currentMap = map
        score = 0
        combo = 0
        lastJudgment = ""

        mediaPlayer = MediaPlayer().apply {
            setDataSource(map.audioFile.absolutePath)
            prepare()
            start()
        }
        invalidate()
    }

    fun pauseGame() {
        if (mediaPlayer?.isPlaying == true) mediaPlayer?.pause()
    }

    fun releaseAudio() {
        mediaPlayer?.stop()
        mediaPlayer?.release()
        mediaPlayer = null
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val w = width.toFloat()
        val h = height.toFloat()
        val laneWidth = w / 4f
        val hitLineY = h * 0.80f

        canvas.drawRect(0f, 0f, w, h, bgPaint)

        for (i in 0 until 4) {
            val left = i * laneWidth
            val right = left + laneWidth

            if (lanePressed[i]) {
                canvas.drawRect(left, 0f, right, hitLineY, keyPressedPaint)
            }

            val btnPaint = if (lanePressed[i]) noteBluePaint else keyIdlePaint
            canvas.drawRect(left + 4f, hitLineY, right - 4f, h, btnPaint)
            canvas.drawLine(left, 0f, left, h, laneLinePaint)
        }

        canvas.drawLine(0f, hitLineY, w, hitLineY, hitLinePaint)

        val player = mediaPlayer
        val map = currentMap

        if (player != null && map != null) {
            val songTime = player.currentPosition.toLong()

            for (note in map.notes) {
                if (note.hit || note.missed) continue

                if (songTime - note.timeMs > missWindow) {
                    note.missed = true
                    combo = 0
                    showJudgment("MISS", Color.parseColor("#FF5252"))
                    continue
                }

                val timeDiff = note.timeMs - songTime
                val noteY = hitLineY - (timeDiff * scrollSpeed)

                if (noteY < -200f) break
                if (noteY > h + 100f) continue

                val left = note.lane * laneWidth + 10f
                val right = (note.lane + 1) * laneWidth - 10f

                if (note.endTimeMs > note.timeMs) {
                    val endDiff = note.endTimeMs - songTime
                    val endY = hitLineY - (endDiff * scrollSpeed)
                    canvas.drawRect(left + 12f, endY, right - 12f, noteY, holdBodyPaint)
                }

                val paint = if (note.lane == 0 || note.lane == 3) noteWhitePaint else noteBluePaint
                canvas.drawRoundRect(left, noteY - 28f, right, noteY + 28f, 12f, 12f, paint)
            }
        }

        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText("Score: $score", 32f, 70f, textPaint)
        canvas.drawText("Combo: ${combo}x", 32f, 130f, textPaint)

        if (judgmentAlpha > 0) {
            judgmentPaint.alpha = judgmentAlpha
            canvas.drawText(lastJudgment, w / 2f, hitLineY - 140f, judgmentPaint)
            judgmentAlpha = (judgmentAlpha - 8).coerceAtLeast(0)
        }

        importButtonRect.set(w - 310f, 30f, w - 30f, 110f)
        canvas.drawRoundRect(importButtonRect, 16f, 16f, buttonPaint)
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.textSize = 34f
        canvas.drawText("IMPORT .OSZ", importButtonRect.centerX(), importButtonRect.centerY() + 12f, textPaint)
        textPaint.textSize = 44f

        postInvalidateOnAnimation()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val laneWidth = width / 4f

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val idx = event.actionIndex
                val x = event.getX(idx)
                val y = event.getY(idx)

                if (importButtonRect.contains(x, y)) {
                    onImportClicked()
                    return true
                }

                val lane = (x / laneWidth).toInt().coerceIn(0, 3)
                lanePressed[lane] = true
                checkHit(lane)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> {
                lanePressed.fill(false)
                if (event.actionMasked != MotionEvent.ACTION_CANCEL) {
                    val liftedIndex = event.actionIndex
                    for (i in 0 until event.pointerCount) {
                        if (i == liftedIndex) continue
                        val lane = (event.getX(i) / laneWidth).toInt().coerceIn(0, 3)
                        lanePressed[lane] = true
                    }
                }
            }
        }
        return true
    }

    private fun checkHit(lane: Int) {
        val player = mediaPlayer ?: return
        val map = currentMap ?: return
        val songTime = player.currentPosition.toLong()

        val target = map.notes.firstOrNull {
            !it.hit && !it.missed && it.lane == lane && abs(it.timeMs - songTime) <= goodWindow
        } ?: return

        target.hit = true
        val diff = abs(target.timeMs - songTime)

        if (diff <= perfectWindow) {
            score += 300
            combo++
            showJudgment("PERFECT", Color.parseColor("#00E5FF"))
        } else {
            score += 100
            combo++
            showJudgment("GOOD", Color.parseColor("#69F0AE"))
        }
    }

    private fun showJudgment(text: String, color: Int) {
        lastJudgment = text
        judgmentPaint.color = color
        judgmentAlpha = 255
    }
}
