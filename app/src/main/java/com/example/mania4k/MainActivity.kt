package com.example.mania4k

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.DynamicColors
import com.google.android.material.color.MaterialColors
import com.google.android.material.slider.Slider
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream
import kotlin.math.abs

class MainActivity : AppCompatActivity() {

    private lateinit var rootContainer: FrameLayout
    private var activeGameView: ManiaGameView? = null
    private lateinit var themePalette: AppPalette

    private val googleSansRegular: Typeface by lazy {
        Typeface.create("google-sans", Typeface.NORMAL)
    }
    private val googleSansBold: Typeface by lazy {
        Typeface.create("google-sans-medium", Typeface.BOLD)
    }

    private val importOszLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let { importOszToLibrary(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        DynamicColors.applyToActivityIfAvailable(this)
        super.onCreate(savedInstanceState)
        enableFullScreen()

        themePalette = extractMaterial3Palette()
        rootContainer = FrameLayout(this).apply {
            setBackgroundColor(themePalette.surface)
        }
        setContentView(rootContainer)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (activeGameView != null) {
                    exitGameplayToMenu()
                } else {
                    finish()
                }
            }
        })

        showMainMenu()
    }

    private fun enableFullScreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun extractMaterial3Palette(): AppPalette {
        val primary = MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimary, Color.parseColor("#6750A4"))
        val onPrimary = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnPrimary, Color.WHITE)
        val primaryContainer = MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimaryContainer, Color.parseColor("#EADDFF"))
        val onPrimaryContainer = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnPrimaryContainer, Color.parseColor("#21005D"))
        val secondaryContainer = MaterialColors.getColor(this, com.google.android.material.R.attr.colorSecondaryContainer, Color.parseColor("#E8DEF8"))
        val onSecondaryContainer = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSecondaryContainer, Color.parseColor("#1D192B"))
        val tertiary = MaterialColors.getColor(this, com.google.android.material.R.attr.colorTertiary, Color.parseColor("#7D5260"))
        val surface = MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurface, Color.parseColor("#141218"))
        val surfaceContainer = MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurfaceContainerHigh, Color.parseColor("#2B2930"))
        val onSurface = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, Color.parseColor("#E6E0E9"))
        val onSurfaceVariant = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.parseColor("#CAC4D0"))
        val outline = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutline, Color.parseColor("#938F99"))

        return AppPalette(
            primary, onPrimary, primaryContainer, onPrimaryContainer,
            secondaryContainer, onSecondaryContainer, tertiary,
            surface, surfaceContainer, onSurface, onSurfaceVariant, outline
        )
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

    private fun showMainMenu() {
        activeGameView?.releaseAudio()
        activeGameView = null
        rootContainer.removeAllViews()

        val mainLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(36), dp(20), dp(20))
            setBackgroundColor(themePalette.surface)
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(16) }
        }

        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val appTitle = TextView(this).apply {
            text = "4K Mania"
            textSize = 32f
            typeface = googleSansBold
            setTextColor(themePalette.onSurface)
        }

        val appSubtitle = TextView(this).apply {
            text = "Select a beatmap or import .osz"
            textSize = 14f
            typeface = googleSansRegular
            setTextColor(themePalette.onSurfaceVariant)
        }
        titleCol.addView(appTitle)
        titleCol.addView(appSubtitle)

        val settingsBtn = MaterialButton(this).apply {
            text = "Settings"
            typeface = googleSansBold
            cornerRadius = dp(24)
            backgroundTintList = ColorStateList.valueOf(themePalette.secondaryContainer)
            setTextColor(themePalette.onSecondaryContainer)
            setPadding(dp(18), dp(12), dp(18), dp(12))
            setOnClickListener { showSettingsScreen() }
        }

        headerRow.addView(titleCol)
        headerRow.addView(settingsBtn)
        mainLayout.addView(headerRow)

        val importBtn = MaterialButton(this).apply {
            text = "+  Import Beatmap (.osz)"
            textSize = 16f
            typeface = googleSansBold
            cornerRadius = dp(28)
            backgroundTintList = ColorStateList.valueOf(themePalette.primary)
            setTextColor(themePalette.onPrimary)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(60)
            ).apply { bottomMargin = dp(20) }
            setOnClickListener { importOszLauncher.launch(arrayOf("*/*")) }
        }
        mainLayout.addView(importBtn)

        val scrollView = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            isVerticalScrollBarEnabled = false
        }

        val songListContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val savedBeatmaps = loadSavedBeatmaps()
        if (savedBeatmaps.isEmpty()) {
            val emptyCard = MaterialCardView(this).apply {
                radius = dp(24).toFloat()
                cardElevation = 0f
                setCardBackgroundColor(themePalette.surfaceContainer)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(24) }
            }
            val emptyText = TextView(this).apply {
                text = "No songs imported yet.\nTap the button above to load an osu!mania .osz file!"
                textSize = 15f
                typeface = googleSansRegular
                gravity = Gravity.CENTER
                setTextColor(themePalette.onSurfaceVariant)
                setPadding(dp(24), dp(36), dp(24), dp(36))
            }
            emptyCard.addView(emptyText)
            songListContainer.addView(emptyCard)
        } else {
            for (map in savedBeatmaps) {
                songListContainer.addView(createSongCard(map))
            }
        }

        scrollView.addView(songListContainer)
        mainLayout.addView(scrollView)
        rootContainer.addView(mainLayout)
    }

    private fun createSongCard(map: Beatmap): View {
        val card = MaterialCardView(this).apply {
            radius = dp(22).toFloat()
            cardElevation = 0f
            strokeWidth = dp(1)
            strokeColor = ColorUtils.setAlphaComponent(themePalette.outline, 60)
            setCardBackgroundColor(themePalette.surfaceContainer)
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
            setOnClickListener { startGameplay(map) }
        }

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(16))
        }

        val infoCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val titleText = TextView(this).apply {
            text = map.title
            textSize = 17f
            typeface = googleSansBold
            setTextColor(themePalette.onSurface)
            maxLines = 1
        }

        val diffBadge = TextView(this).apply {
            text = "[${map.version}] • ${map.notes.size} notes"
            textSize = 13f
            typeface = googleSansRegular
            setTextColor(themePalette.onSurfaceVariant)
            setPadding(0, dp(4), 0, 0)
        }

        infoCol.addView(titleText)
        infoCol.addView(diffBadge)

        val playChip = TextView(this).apply {
            text = "PLAY"
            textSize = 13f
            typeface = googleSansBold
            setTextColor(themePalette.onPrimaryContainer)
            setPadding(dp(16), dp(8), dp(16), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(themePalette.primaryContainer)
            }
        }

        row.addView(infoCol)
        row.addView(playChip)
        card.addView(row)
        return card
    }

    private fun showSettingsScreen() {
        rootContainer.removeAllViews()
        val prefs = getSharedPreferences("mania_prefs", Context.MODE_PRIVATE)

        var scrollSpeed = prefs.getFloat("scroll_speed", 1.15f)
        var audioOffset = prefs.getInt("audio_offset", 0)
        var hitboxAlpha = prefs.getFloat("hitbox_alpha", 0.35f)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(36), dp(20), dp(20))
            setBackgroundColor(themePalette.surface)
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(24) }
        }

        val backBtn = MaterialButton(this).apply {
            text = "← Back"
            typeface = googleSansBold
            cornerRadius = dp(20)
            backgroundTintList = ColorStateList.valueOf(themePalette.secondaryContainer)
            setTextColor(themePalette.onSecondaryContainer)
            setOnClickListener { showMainMenu() }
        }

        val title = TextView(this).apply {
            text = "Settings"
            textSize = 28f
            typeface = googleSansBold
            setTextColor(themePalette.onSurface)
            setPadding(dp(16), 0, 0, 0)
        }

        topRow.addView(backBtn)
        topRow.addView(title)
        layout.addView(topRow)

        layout.addView(createSliderCard(
            title = "Note Scroll Speed",
            initialValueText = String.format("%.2fx", scrollSpeed),
            valueFrom = 0.5f,
            valueTo = 2.5f,
            stepSize = 0.05f,
            currentValue = scrollSpeed
        ) { newVal, label ->
            scrollSpeed = newVal
            label.text = String.format("%.2fx", newVal)
            prefs.edit().putFloat("scroll_speed", newVal).apply()
        })

        layout.addView(createSliderCard(
            title = "Audio Offset (ms)",
            initialValueText = "${audioOffset} ms",
            valueFrom = -200f,
            valueTo = 200f,
            stepSize = 5f,
            currentValue = audioOffset.toFloat()
        ) { newVal, label ->
            audioOffset = newVal.toInt()
            label.text = "$audioOffset ms"
            prefs.edit().putInt("audio_offset", audioOffset).apply()
        })

        layout.addView(createSliderCard(
            title = "Hit Box Brightness",
            initialValueText = "${(hitboxAlpha * 100).toInt()}%",
            valueFrom = 0.1f,
            valueTo = 1.0f,
            stepSize = 0.05f,
            currentValue = hitboxAlpha
        ) { newVal, label ->
            hitboxAlpha = newVal
            label.text = "${(newVal * 100).toInt()}%"
            prefs.edit().putFloat("hitbox_alpha", newVal).apply()
        })

        rootContainer.addView(layout)
    }

    private fun createSliderCard(
        title: String,
        initialValueText: String,
        valueFrom: Float,
        valueTo: Float,
        stepSize: Float,
        currentValue: Float,
        onChanged: (Float, TextView) -> Unit
    ): View {
        val card = MaterialCardView(this).apply {
            radius = dp(24).toFloat()
            cardElevation = 0f
            setCardBackgroundColor(themePalette.surfaceContainer)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(16) }
        }

        val inner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(14))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val titleView = TextView(this).apply {
            text = title
            textSize = 16f
            typeface = googleSansBold
            setTextColor(themePalette.onSurface)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val valueView = TextView(this).apply {
            text = initialValueText
            textSize = 15f
            typeface = googleSansBold
            setTextColor(themePalette.primary)
        }

        header.addView(titleView)
        header.addView(valueView)

        val slider = Slider(this).apply {
            this.valueFrom = valueFrom
            this.valueTo = valueTo
            this.stepSize = stepSize
            this.value = currentValue.coerceIn(valueFrom, valueTo)
            thumbTintList = ColorStateList.valueOf(themePalette.primary)
            trackActiveTintList = ColorStateList.valueOf(themePalette.primary)
            trackInactiveTintList = ColorStateList.valueOf(themePalette.secondaryContainer)
            addOnChangeListener { _, value, _ ->
                onChanged(value, valueView)
            }
        }

        inner.addView(header)
        inner.addView(slider)
        card.addView(inner)
        return card
    }

    private fun startGameplay(map: Beatmap) {
        val freshMap = OsuParser.parse(map.osuFile, map.osuFile.parentFile!!) ?: return
        val prefs = getSharedPreferences("mania_prefs", Context.MODE_PRIVATE)
        val scrollSpeed = prefs.getFloat("scroll_speed", 1.15f)
        val audioOffset = prefs.getInt("audio_offset", 0)
        val hitboxAlpha = prefs.getFloat("hitbox_alpha", 0.35f)

        rootContainer.removeAllViews()
        val gameView = ManiaGameView(
            context = this,
            palette = themePalette,
            fontRegular = googleSansRegular,
            fontBold = googleSansBold,
            scrollSpeed = scrollSpeed,
            audioOffsetMs = audioOffset,
            hitboxAlpha = hitboxAlpha,
            onExitClicked = { exitGameplayToMenu() }
        )
        activeGameView = gameView
        rootContainer.addView(gameView)
        gameView.startBeatmap(freshMap)
    }

    private fun exitGameplayToMenu() {
        showMainMenu()
    }

    private fun importOszToLibrary(uri: Uri) {
        try {
            val songsRoot = File(filesDir, "beatmaps").apply { mkdirs() }
            val songFolder = File(songsRoot, "song_${System.currentTimeMillis()}").apply { mkdirs() }

            contentResolver.openInputStream(uri)?.use { inputStream ->
                ZipInputStream(inputStream).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            val outFile = File(songFolder, File(entry.name).name)
                            FileOutputStream(outFile).use { out ->
                                zip.copyTo(out)
                            }
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
            }

            val osuFiles = songFolder.listFiles { f -> f.extension.equals("osu", true) }
            if (osuFiles.isNullOrEmpty()) {
                songFolder.deleteRecursively()
                Toast.makeText(this, "No .osu beatmaps found inside file!", Toast.LENGTH_SHORT).show()
                return
            }

            Toast.makeText(this, "Imported ${osuFiles.size} chart(s)!", Toast.LENGTH_SHORT).show()
            showMainMenu()
        } catch (e: Exception) {
            Toast.makeText(this, "Import error: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun loadSavedBeatmaps(): List<Beatmap> {
        val songsRoot = File(filesDir, "beatmaps")
        if (!songsRoot.exists()) return emptyList()

        val result = mutableListOf<Beatmap>()
        songsRoot.listFiles()?.forEach { folder ->
            if (folder.isDirectory) {
                folder.listFiles { f -> f.extension.equals("osu", true) }?.forEach { osuFile ->
                    OsuParser.parse(osuFile, folder)?.let { map ->
                        if (map.audioFile.exists()) result.add(map)
                    }
                }
            }
        }
        return result.sortedBy { it.title.lowercase() }
    }

    override fun onPause() {
        super.onPause()
      tener { startGameplay(map) }
        }

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(16))
        }

        val infoCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val titleText = TextView(this).apply {
            text = map.title
            textSize = 17f
            typeface = googleSansBold
            setTextColor(themePalette.onSurface)
            maxLines = 1
        }

        val diffBadge = TextView(this).apply {
            text = "[${map.version}] • ${map.notes.size} notes"
            textSize = 13f
            typeface = googleSansRegular
            setTextColor(themePalette.onSurfaceVariant)
            setPadding(0, dp(4), 0, 0)
        }

        infoCol.addView(titleText)
        infoCol.addView(diffBadge)

        val playChip = TextView(this).apply {
            text = "PLAY"
            textSize = 13f
            typeface = googleSansBold
            setTextColor(themePalette.onPrimaryContainer)
            setPadding(dp(16), dp(8), dp(16), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(themePalette.primaryContainer)
            }
        }

        row.addView(infoCol)
        row.addView(playChip)
        card.addView(row)
        return card
    }

    private fun showSettingsScreen() {
        rootContainer.removeAllViews()
        val prefs = getSharedPreferences("mania_prefs", Context.MODE_PRIVATE)

        var scrollSpeed = prefs.getFloat("scroll_speed", 1.15f)
        var audioOffset = prefs.getInt("audio_offset", 0)
        var hitboxAlpha = prefs.getFloat("hitbox_alpha", 0.35f)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(36), dp(20), dp(20))
            setBackgroundColor(themePalette.surface)
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(24) }
        }

        val backBtn = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonTonalStyle).apply {
            text = "← Back"
            typeface = googleSansBold
            cornerRadius = dp(20)
            backgroundTintList = ColorStateList.valueOf(themePalette.secondaryContainer)
            setTextColor(themePalette.onSecondaryContainer)
            setOnClickListener { showMainMenu() }
        }

        val title = TextView(this).apply {
            text = "Settings"
            textSize = 28f
            typeface = googleSansBold
            setTextColor(themePalette.onSurface)
            setPadding(dp(16), 0, 0, 0)
        }

        topRow.addView(backBtn)
        topRow.addView(title)
        layout.addView(topRow)

        layout.addView(createSliderCard(
            title = "Note Scroll Speed",
            initialValueText = String.format("%.2fx", scrollSpeed),
            valueFrom = 0.5f,
            valueTo = 2.5f,
            stepSize = 0.05f,
            currentValue = scrollSpeed
        ) { newVal, label ->
            scrollSpeed = newVal
            label.text = String.format("%.2fx", newVal)
            prefs.edit().putFloat("scroll_speed", newVal).apply()
        })

        layout.addView(createSliderCard(
            title = "Audio Offset (ms)",
            initialValueText = "${audioOffset} ms",
            valueFrom = -200f,
            valueTo = 200f,
            stepSize = 5f,
            currentValue = audioOffset.toFloat()
        ) { newVal, label ->
            audioOffset = newVal.toInt()
            label.text = "$audioOffset ms"
            prefs.edit().putInt("audio_offset", audioOffset).apply()
        })

        layout.addView(createSliderCard(
            title = "Hit Box Brightness",
            initialValueText = "${(hitboxAlpha * 100).toInt()}%",
            valueFrom = 0.1f,
            valueTo = 1.0f,
            stepSize = 0.05f,
            currentValue = hitboxAlpha
        ) { newVal, label ->
            hitboxAlpha = newVal
            label.text = "${(newVal * 100).toInt()}%"
            prefs.edit().putFloat("hitbox_alpha", newVal).apply()
        })

        rootContainer.addView(layout)
    }

    private fun createSliderCard(
        title: String,
        initialValueText: String,
        valueFrom: Float,
        valueTo: Float,
        stepSize: Float,
        currentValue: Float,
        onChanged: (Float, TextView) -> Unit
    ): View {
        val card = MaterialCardView(this).apply {
            radius = dp(24).toFloat()
            cardElevation = 0f
            setCardBackgroundColor(themePalette.surfaceContainer)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(16) }
        }

        val inner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(14))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val titleView = TextView(this).apply {
            text = title
            textSize = 16f
            typeface = googleSansBold
            setTextColor(themePalette.onSurface)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val valueView = TextView(this).apply {
            text = initialValueText
            textSize = 15f
            typeface = googleSansBold
            setTextColor(themePalette.primary)
        }

        header.addView(titleView)
        header.addView(valueView)

        val slider = Slider(this).apply {
            this.valueFrom = valueFrom
            this.valueTo = valueTo
            this.stepSize = stepSize
            this.value = currentValue.coerceIn(valueFrom, valueTo)
            thumbTintList = ColorStateList.valueOf(themePalette.primary)
            trackActiveTintList = ColorStateList.valueOf(themePalette.primary)
            trackInactiveTintList = ColorStateList.valueOf(themePalette.secondaryContainer)
            addOnChangeListener { _, value, _ ->
                onChanged(value, valueView)
            }
        }

        inner.addView(header)
        inner.addView(slider)
        card.addView(inner)
        return card
    }

    private fun startGameplay(map: Beatmap) {
        val freshMap = OsuParser.parse(map.osuFile, map.osuFile.parentFile!!) ?: return
        val prefs = getSharedPreferences("mania_prefs", Context.MODE_PRIVATE)
        val scrollSpeed = prefs.getFloat("scroll_speed", 1.15f)
        val audioOffset = prefs.getInt("audio_offset", 0)
        val hitboxAlpha = prefs.getFloat("hitbox_alpha", 0.35f)

        rootContainer.removeAllViews()
        val gameView = ManiaGameView(
            context = this,
            palette = themePalette,
            fontRegular = googleSansRegular,
            fontBold = googleSansBold,
            scrollSpeed = scrollSpeed,
            audioOffsetMs = audioOffset,
            hitboxAlpha = hitboxAlpha,
            onExitClicked = { exitGameplayToMenu() }
        )
        activeGameView = gameView
        rootContainer.addView(gameView)
        gameView.startBeatmap(freshMap)
    }

    private fun exitGameplayToMenu() {
        showMainMenu()
    }

    private fun importOszToLibrary(uri: Uri) {
        try {
            val songsRoot = File(filesDir, "beatmaps").apply { mkdirs() }
            val songFolder = File(songsRoot, "song_${System.currentTimeMillis()}").apply { mkdirs() }

            contentResolver.openInputStream(uri)?.use { inputStream ->
                ZipInputStream(inputStream).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            val outFile = File(songFolder, File(entry.name).name)
                            FileOutputStream(outFile).use { out ->
                                zip.copyTo(out)
                            }
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
            }

            val osuFiles = songFolder.listFiles { f -> f.extension.equals("osu", true) }
            if (osuFiles.isNullOrEmpty()) {
                songFolder.deleteRecursively()
                Toast.makeText(this, "No .osu beatmaps found inside file!", Toast.LENGTH_SHORT).show()
                return
            }

            Toast.makeText(this, "Imported ${osuFiles.size} chart(s)!", Toast.LENGTH_SHORT).show()
            showMainMenu()
        } catch (e: Exception) {
            Toast.makeText(this, "Import error: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun loadSavedBeatmaps(): List<Beatmap> {
        val songsRoot = File(filesDir, "beatmaps")
        if (!songsRoot.exists()) return emptyList()

        val result = mutableListOf<Beatmap>()
        songsRoot.listFiles()?.forEach { folder ->
            if (folder.isDirectory) {
                folder.listFiles { f -> f.extension.equals("osu", true) }?.forEach { osuFile ->
                    OsuParser.parse(osuFile, folder)?.let { map ->
                        if (map.audioFile.exists()) result.add(map)
                    }
                }
            }
        }
        return result.sortedBy { it.title.lowercase() }
    }

    override fun onPause() {
        super.onPause()
        activeGameView?.pauseGame()
    }

    override fun onDestroy() {
        super.onDestroy()
        activeGameView?.releaseAudio()
    }
}

data class AppPalette(
    val primary: Int,
    val onPrimary: Int,
    val primaryContainer: Int,
    val onPrimaryContainer: Int,
    val secondaryContainer: Int,
    val onSecondaryContainer: Int,
    val tertiary: Int,
    val surface: Int,
    val surfaceContainer: Int,
    val onSurface: Int,
    val onSurfaceVariant: Int,
    val outline: Int
)

data class ManiaNote(
    val lane: Int,
    val timeMs: Long,
    val endTimeMs: Long,
    var hit: Boolean = false,
    var missed: Boolean = false
)

data class Beatmap(
    val title: String,
    val version: String,
    val keyCount: Int,
    val osuFile: File,
    val audioFile: File,
    val notes: List<ManiaNote>
)

object OsuParser {
    fun parse(osuFile: File, dir: File): Beatmap? {
        var section = ""
        var title = osuFile.nameWithoutExtension
        var version = "Normal"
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
                    if (line.startsWith("Title:")) title = line.substringAfter(":").trim()
                    if (line.startsWith("Version:")) version = line.substringAfter(":").trim()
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
        return Beatmap(title, version, keyCount, osuFile, File(dir, audioFilename), notes.sortedBy { it.timeMs })
    }
}

class ManiaGameView(
    context: Context,
    private val palette: AppPalette,
    private val fontRegular: Typeface,
    private val fontBold: Typeface,
    private val scrollSpeed: Float,
    private val audioOffsetMs: Int,
    private val hitboxAlpha: Float,
    private val onExitClicked: () -> Unit
) : View(context) {

    private var mediaPlayer: MediaPlayer? = null
    private var currentMap: Beatmap? = null
    private var score = 0
    private var combo = 0
    private var lastJudgment = ""
    private var judgmentAlpha = 0

    private val lanePressed = BooleanArray(4)
    private val perfectWindow = 55L
    private val goodWindow = 135L
    private val missWindow = 180L

    private val exitButtonRect = RectF()
    private val hitboxRect = RectF()
    private val noteRect = RectF()

    private val bgPaint = Paint().apply {
        color = ColorUtils.blendARGB(Color.parseColor("#0B0B0F"), palette.primary, 0.08f)
    }
    private val laneDividerPaint = Paint().apply {
        color = ColorUtils.setAlphaComponent(palette.outline, 45)
        strokeWidth = 2f
    }
    private val columnHighlightPaint = Paint().apply {
        color = ColorUtils.setAlphaComponent(palette.primary, 38)
    }

    private val hitboxFillPaint = Paint().apply {
        color = ColorUtils.setAlphaComponent(palette.surfaceContainer, (hitboxAlpha * 255).toInt())
        style = Paint.Style.FILL
        isAntiAlias = true
    }
    private val hitboxPressedFillPaint = Paint().apply {
        color = ColorUtils.setAlphaComponent(palette.primary, 160)
        style = Paint.Style.FILL
        isAntiAlias = true
    }
    private val hitboxStrokePaint = Paint().apply {
        color = ColorUtils.setAlphaComponent(palette.primary, (hitboxAlpha * 255).toInt().coerceAtLeast(120))
        style = Paint.Style.STROKE
        strokeWidth = 5f
        isAntiAlias = true
    }

    private val noteOuterPaint = Paint().apply {
        color = ColorUtils.blendARGB(Color.WHITE, palette.primaryContainer, 0.35f)
        isAntiAlias = true
    }
    private val noteInnerPaint = Paint().apply {
        color = palette.primary
        isAntiAlias = true
    }
    private val holdBodyPaint = Paint().apply {
        color = ColorUtils.setAlphaComponent(palette.primary, 110)
    }

    private val exitPillPaint = Paint().apply {
        color = ColorUtils.setAlphaComponent(palette.surfaceContainer, 210)
        isAntiAlias = true
    }
    private val hudTextPaint = Paint().apply {
        color = Color.WHITE
        textSize = 38f
        typeface = fontBold
        isAntiAlias = true
    }
    private val subHudPaint = Paint().apply {
        color = ColorUtils.setAlphaComponent(Color.WHITE, 180)
        textSize = 28f
        typeface = fontRegular
        isAntiAlias = true
    }
    private val judgmentPaint = Paint().apply {
        color = palette.primary
        textSize = 54f
        textAlign = Paint.Align.CENTER
        typeface = fontBold
        isAntiAlias = true
    }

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
        val noteHeight = 54f

        canvas.drawRect(0f, 0f, w, h, bgPaint)

        for (i in 0 until 4) {
            val left = i * laneWidth
            val right = left + laneWidth

            if (lanePressed[i]) {
                canvas.drawRect(left, 0f, right, h, columnHighlightPaint)
            }

            canvas.drawLine(left, 0f, left, h, laneDividerPaint)

            val pad = 12f
            hitboxRect.set(
                left + pad,
                hitLineY - (noteHeight / 2f),
                right - pad,
                hitLineY + (noteHeight / 2f)
            )
            val fillPaint = if (lanePressed[i]) hitboxPressedFillPaint else hitboxFillPaint
            canvas.drawRoundRect(hitboxRect, 16f, 16f, fillPaint)
            canvas.drawRoundRect(hitboxRect, 16f, 16f, hitboxStrokePaint)
        }

        val player = mediaPlayer
        val map = currentMap

        if (player != null && map != null) {
            val songTime = player.currentPosition.toLong() - audioOffsetMs

            for (note in map.notes) {
                if (note.hit || note.missed) continue

                if (songTime - note.timeMs > missWindow) {
                    note.missed = true
                    combo = 0
                    showJudgment("MISS", Color.parseColor("#FF6B6B"))
                    continue
                }

                val timeDiff = note.timeMs - songTime
                val noteY = hitLineY - (timeDiff * scrollSpeed)

                if (noteY < -200f) break
                if (noteY > h + 100f) continue

                val left = note.lane * laneWidth + 14f
                val right = (note.lane + 1) * laneWidth - 14f

                if (note.endTimeMs > note.timeMs) {
                    val endDiff = note.endTimeMs - songTime
                    val endY = hitLineY - (endDiff * scrollSpeed)
                    canvas.drawRect(left + 14f, endY, right - 14f, noteY, holdBodyPaint)
                }

                noteRect.set(left, noteY - (noteHeight / 2f), right, noteY + (noteHeight / 2f))
                val paint = if (note.lane == 0 || note.lane == 3) noteOuterPaint else noteInnerPaint
                canvas.drawRoundRect(noteRect, 16f, 16f, paint)
            }
        }

        hudTextPaint.textAlign = Paint.Align.LEFT
        canvas.drawText("$score", 36f, 76f, hudTextPaint)
        canvas.drawText("${combo}x", 36f, 118f, subHudPaint)

        if (judgmentAlpha > 0) {
            judgmentPaint.alpha = judgmentAlpha
            canvas.drawText(lastJudgment, w / 2f, hitLineY - 130f, judgmentPaint)
            judgmentAlpha = (judgmentAlpha - 9).coerceAtLeast(0)
        }

        exitButtonRect.set(w - 190f, 34f, w - 32f, 94f)
        canvas.drawRoundRect(exitButtonRect, 30f, 30f, exitPillPaint)
        subHudPaint.textAlign = Paint.Align.CENTER
        canvas.drawText("EXIT", exitButtonRect.centerX(), exitButtonRect.centerY() + 10f, subHudPaint)
        subHudPaint.textAlign = Paint.Align.LEFT

        postInvalidateOnAnimation()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val laneWidth = width / 4f

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val idx = event.actionIndex
                val x = event.getX(idx)
                val y = event.getY(idx)

                if (exitButtonRect.contains(x, y)) {
                    onExitClicked()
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
        val songTime = player.currentPosition.toLong() - audioOffsetMs

        val target = map.notes.firstOrNull {
            !it.hit && !it.missed && it.lane == lane && abs(it.timeMs - songTime) <= goodWindow
        } ?: return

        target.hit = true
        val diff = abs(target.timeMs - songTime)

        if (diff <= perfectWindow) {
            score += 300
            combo++
            showJudgment("PERFECT", palette.primary)
        } else {
            score += 100
            combo++
            showJudgment("GOOD", palette.tertiary)
        }
    }

    private fun showJudgment(text: String, color: Int) {
        lastJudgment = text
        judgmentPaint.color = color
        judgmentAlpha = 255
    }
}
