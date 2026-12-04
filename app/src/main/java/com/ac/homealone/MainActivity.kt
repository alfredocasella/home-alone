package com.ac.homealone

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.FrameLayout
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.window.OnBackInvokedDispatcher
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors
import kotlin.math.roundToInt

class MainActivity : Activity() {
    private val filesWorker = Executors.newSingleThreadExecutor()
    private val embeddedGame = BuildConfig.EMBEDDED_GAME_ID.isNotEmpty()
    private val archive by lazy {
        val name = if (embeddedGame) "home-alone-${BuildConfig.EMBEDDED_GAME_ID}.zip" else "game.zip"
        File(if (embeddedGame) File(filesDir, "adlib") else filesDir, name)
    }
    private var staged: File? = null
    private var game: DosSession? = null
    private var importInProgress = false
    private var foreground = false
    private var endingGame = false
    private var gameEnded = false
    private var controlsInfo: AlertDialog? = null
    private var floatingStick: FloatingStick? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        when {
            savedInstanceState?.getBoolean("gameEnded") == true -> showGameEnded()
            savedInstanceState?.getBoolean("menuOnly") != true && (embeddedGame || archive.isFile) -> startGame()
            else -> showMenu()
        }
        if (Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT
            ) { if (game != null) leaveGame() else finish() }
        }
    }

    private fun showMenu() {
        val menu = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(12), dp(24), dp(12))
            addView(TextView(context).apply {
                setText(R.string.app_name)
                textSize = 32f
                gravity = Gravity.CENTER
            })
            addView(TextView(context).apply {
                setText(when {
                    importInProgress -> R.string.game_loading
                    embeddedGame || archive.isFile -> R.string.game_ready
                    else -> R.string.game_missing
                })
                gravity = Gravity.CENTER
            })
            addView(menuButton(R.string.start_game, ::startGame))
            if (!embeddedGame) addView(menuButton(R.string.import_game, ::pickGame))
            addView(menuButton(R.string.settings, ::showControlSettings))
            addView(menuButton(R.string.exit, ::finishAndRemoveTask))
        }
        showContent(ScrollView(this).apply {
            isFillViewport = true
            addView(menu)
        })
    }

    private fun menuButton(label: Int, action: () -> Unit) = Button(this).apply {
        setText(label)
        minimumWidth = dp(200)
        isEnabled = !importInProgress
        setOnClickListener { action() }
    }

    @Suppress("DEPRECATION")
    private fun pickGame() {
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            // Providers can label DOS ZIPs as application/octet-stream or omit a MIME type.
            type = "*/*"
        }, IMPORT_GAME)
    }

    @Deprecated("Framework Activity result API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != IMPORT_GAME || resultCode != RESULT_OK || importInProgress) return
        val uri = data?.data ?: return
        importInProgress = true
        showMenu()
        filesWorker.execute {
            var temp: File? = null
            try {
                temp = File.createTempFile("dos-import-", ".zip", cacheDir)
                val pending = temp
                val stream = contentResolver.openInputStream(uri) ?: throw IOException("Could not read the file.")
                stream.use { GameArchive.stage(it, pending) }
                val options = GameArchive.executables(pending)
                runOnUiThread {
                    if (isDestroyed || isFinishing) pending.delete() else chooseExecutable(pending, options)
                }
            } catch (error: Exception) {
                temp?.delete()
                importFailed(error)
            }
        }
    }

    private fun chooseExecutable(file: File, options: List<String>) {
        staged = file
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.choose_startup)
            .setItems(options.toTypedArray()) { _, index ->
                staged = null
                filesWorker.execute {
                    try {
                        GameArchive.install(file, options[index], archive)
                        runOnUiThread {
                            if (!isDestroyed && !isFinishing) {
                                importInProgress = false
                                startGame()
                            }
                        }
                    } catch (error: Exception) {
                        importFailed(error)
                    } finally {
                        file.delete()
                    }
                }
            }
            .setNegativeButton(R.string.cancel) { dialog, _ -> dialog.cancel() }
            .create()
        dialog.setOnCancelListener {
            staged = null
            file.delete()
            importInProgress = false
            showMenu()
        }
        dialog.show()
    }

    private fun importFailed(error: Exception) {
        runOnUiThread {
            if (isDestroyed || isFinishing) return@runOnUiThread
            importInProgress = false
            showMenu()
            val detail = if (error is GameArchive.Invalid) error.message else getString(R.string.invalid_zip)
            message(getString(R.string.import_failed), detail.orEmpty())
        }
    }

    private val controlsPreferences by lazy { getSharedPreferences("controls", MODE_PRIVATE) }

    private fun actionKeys(): DosKeys.ActionKeys {
        val selected = controlsPreferences.getString("actionKeys", null)
        return DosKeys.ActionKeys.entries.firstOrNull { it.name == selected } ?: DosKeys.homeAloneActionKeys(BuildConfig.EMBEDDED_CONTROL_MODE)
    }

    private fun showControlSettings() {
        val profiles = DosKeys.ActionKeys.entries
        AlertDialog.Builder(this)
            .setTitle(R.string.action_keys_title)
            .setSingleChoiceItems(profiles.map { it.label }.toTypedArray(), actionKeys().ordinal) { dialog, index ->
                controlsPreferences.edit().putString("actionKeys", profiles[index].name).apply()
                dialog.dismiss()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("menuOnly", game == null && !importInProgress)
        outState.putBoolean("gameEnded", gameEnded || endingGame)
        super.onSaveInstanceState(outState)
    }

    private fun prepareEmbeddedGame() {
        importInProgress = true
        showContent(TextView(this).apply {
            setText(R.string.game_loading)
            gravity = Gravity.CENTER
        })
        filesWorker.execute {
            try {
                val input = File.createTempFile("embedded-game-", ".zip", cacheDir)
                try {
                    assets.open("home-alone.zip").use { GameArchive.stage(it, input) }
                    val startup = GameArchive.executables(input).singleOrNull {
                        it.substringAfterLast('/') == "HA.EXE"
                    } ?: throw GameArchive.Invalid(getString(R.string.embedded_startup_missing))
                    val targetDirectory = archive.parentFile
                        ?: throw IOException("Could not locate game directory.")
                    if (!targetDirectory.isDirectory && !targetDirectory.mkdirs()) {
                        throw IOException("Could not create game directory.")
                    }
                    GameArchive.install(input, startup, archive, exitOnReturn = true, useAdLib = true)
                } finally {
                    input.delete()
                }
                runOnUiThread {
                    if (!isDestroyed && !isFinishing) {
                        importInProgress = false
                        startGame()
                    }
                }
            } catch (error: Exception) {
                importFailed(error)
            }
        }
    }

    private fun startGame() {
        if (game != null || importInProgress) return
        if (embeddedGame && !archive.isFile) {
            prepareEmbeddedGame()
            return
        }
        if (!archive.isFile) {
            message(getString(R.string.start_game), getString(R.string.game_missing))
            return
        }
        if ("arm64-v8a" !in Build.SUPPORTED_ABIS) {
            showMenu()
            message(getString(R.string.start_game), getString(R.string.arm64_required))
            return
        }
        val screen = DosScreen(this, showStartupGuide = embeddedGame)
        val legacyArchive = if (embeddedGame) File(filesDir, archive.name).takeIf { it.isFile } else null
        val session = DosSession(screen, archive, File(filesDir, "dos"), legacyArchive) { finished, failure ->
            runOnUiThread {
                if (!isDestroyed && !isFinishing && game === finished) {
                    if (failure == null || endingGame) {
                        showGameEnded()
                    } else {
                        leaveGame()
                        message(getString(R.string.start_game), failure)
                    }
                }
            }
        }
        gameEnded = false
        endingGame = false
        game = session
        session.setPaused(!foreground)
        showContent(gameLayout(screen, session))
        session.start()
    }

    private fun gameLayout(screen: DosScreen, session: DosSession) = FrameLayout(this).apply {
        isMotionEventSplittingEnabled = true
        setBackgroundColor(Color.BLACK)
        addView(screen, FrameLayout.LayoutParams(-1, -1).apply {
            leftMargin = dp(78)
            rightMargin = dp(78)
        })
        var quitPending = false
        var quitReadyAt = 0L
        val quitHint = TextView(context).apply {
            setText(R.string.quit_controller_hint)
            setTextColor(Color.WHITE)
            textSize = 17f
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(8), dp(14), dp(8))
            setBackgroundColor(0xe01a2934.toInt())
            visibility = View.GONE
        }

        fun quitResponse(key: Char?): Int? {
            if (key == null || android.os.SystemClock.elapsedRealtime() < quitReadyAt) return null
            quitPending = false
            if (key == 'y') {
                finishFromDosPrompt(session)
                return null
            }
            quitHint.visibility = View.GONE
            screen.onControlsChanged?.invoke()
            return key.code
        }

        val stick = FloatingStick(context) { key, down ->
            if (!down || (!quitPending && !screen.pauseMenuVisible && screen.startup == StartupScreen.NONE)) session.key(key, down)
        }
        floatingStick = stick
        addView(stick, FrameLayout.LayoutParams(-1, -1))

        fun shoulder(position: String, title: Int, key: Int, pausedKey: Char, side: Int, offset: Int): Button {
            val label = getString(title)
            val button = overlayButton(label, label, key, session, round = false) {
                when {
                    quitPending -> quitResponse(if (position == "R2") 'n' else null)
                    screen.startup == StartupScreen.CODE_CARD -> when (position) {
                        "L2" -> { screen.toggleCodeDetails(); null }
                        "L1", "R1" -> {
                            if (screen.codeDetails) screen.cycleLetter(if (position == "L1") -1 else 1)
                            null
                        }
                        "R2" -> DosKeys.ESCAPE
                        else -> null
                    }
                    screen.startup == StartupScreen.INTRO -> if (position == "L2") DosKeys.SPACE else null
                    !screen.pauseMenuVisible -> key
                    pausedKey == 'q' -> {
                        stick.reset()
                        quitPending = true
                        // Give DOS time to display its own confirmation after receiving Q.
                        quitReadyAt = android.os.SystemClock.elapsedRealtime() + 180
                        quitHint.visibility = View.VISIBLE
                        screen.onControlsChanged?.invoke()
                        'q'.code
                    }
                    else -> pausedKey.code
                }
            }.apply { textSize = 13f }
            addView(button, FrameLayout.LayoutParams(dp(78), dp(48), Gravity.TOP or side).apply {
                topMargin = dp(6)
                if (side == Gravity.LEFT) leftMargin = dp(offset) else rightMargin = dp(offset)
            })
            return button
        }
        val select = shoulder("L1", R.string.button_inventory, DosKeys.F2, 'm', Gravity.LEFT, 10)
        val confirm = shoulder("L2", R.string.button_confirm, DosKeys.ENTER, 'a', Gravity.LEFT, 94)
        val ready = shoulder("R1", R.string.button_ready, 'n'.code, 'q', Gravity.RIGHT, 10)
        val options = shoulder("R2", R.string.button_options, DosKeys.ESCAPE, 'c', Gravity.RIGHT, 94)
        val controlIcons = mapOf(
            R.string.button_inventory to R.drawable.ic_game_inventory,
            R.string.button_confirm to R.drawable.ic_game_confirm,
            R.string.button_ready to R.drawable.ic_game_skip,
            R.string.button_options to R.drawable.ic_game_options,
        )
        screen.onControlsChanged = {
            fun Button.label(id: Int?) {
                alpha = if (id == null) 0f else 1f
                isEnabled = id != null || isPressed
                if (id != null) {
                    val icon = controlIcons[id]
                    if (icon == null) {
                        setText(id)
                        styleOverlayButton(round = false)
                    } else {
                        text = ""
                        styleOverlayButton(round = false)
                        background = android.graphics.drawable.LayerDrawable(
                            arrayOf(background, requireNotNull(getDrawable(icon)))
                        ).apply {
                            setLayerGravity(1, Gravity.CENTER)
                            setLayerSize(1, dp(24), dp(24))
                        }
                    }
                    contentDescription = getString(id)
                }
            }
            when {
                quitPending -> {
                    select.label(null)
                    confirm.label(null)
                    ready.label(null)
                    options.label(R.string.button_cancel)
                }
                screen.startup == StartupScreen.CODE_CARD -> {
                    select.label(if (screen.codeDetails) R.string.button_previous else null)
                    confirm.label(if (screen.codeDetails) R.string.button_hide_code else R.string.button_code_card)
                    ready.label(if (screen.codeDetails) R.string.button_next else null)
                    options.label(R.string.button_cancel)
                }
                screen.startup == StartupScreen.INTRO -> {
                    select.label(null)
                    confirm.label(R.string.button_continue)
                    ready.label(null)
                    options.label(null)
                }
                screen.pauseMenuVisible -> {
                    select.label(R.string.button_music)
                    confirm.label(R.string.button_sound)
                    ready.label(R.string.button_quit)
                    options.label(R.string.button_resume)
                }
                else -> {
                    select.label(R.string.button_inventory)
                    confirm.label(R.string.button_confirm)
                    ready.label(R.string.button_ready)
                    options.label(R.string.button_options)
                }
            }
        }

        screen.onControlsChanged?.invoke()

        addView(overlayButton("G", getString(R.string.game_button), DosKeys.SPACE, session, round = false) {
            if (quitPending || screen.startup == StartupScreen.CODE_CARD) null else DosKeys.SPACE
        }.apply { textSize = 22f },
            FrameLayout.LayoutParams(dp(64), dp(48), Gravity.BOTTOM or Gravity.LEFT)
                .apply { bottomMargin = dp(14); leftMargin = dp(10) })
        addView(Button(context).apply {
            text = "ⓘ"
            contentDescription = getString(R.string.controls_info_title)
            styleOverlayButton(round = true)
            setOnClickListener { showControlsInfo(session) }
        }, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.BOTTOM or Gravity.LEFT)
            .apply { bottomMargin = dp(69); leftMargin = dp(18) })

        val keys = actionKeys()
        val actions = FrameLayout(context).apply {
            isMotionEventSplittingEnabled = true
            fun face(
                symbol: String, label: Int, key: Int, x: Int, y: Int,
                pausedKey: Char? = null, quitKey: Char? = null,
            ) {
                addView(overlayButton(symbol, getString(label), key, session, round = true) {
                    when {
                        quitPending -> quitResponse(quitKey)
                        screen.startup == StartupScreen.INTRO -> if (symbol == "×") DosKeys.SPACE else null
                        screen.startup == StartupScreen.CODE_CARD -> when {
                            symbol == "×" -> DosKeys.ENTER
                            symbol == "□" && screen.codeDetails -> screen.selectedLetter()
                            else -> null
                        }
                        screen.pauseMenuVisible -> pausedKey?.code
                        else -> key
                    }
                },
                    FrameLayout.LayoutParams(dp(54), dp(54), Gravity.TOP or Gravity.LEFT).apply {
                        leftMargin = dp(x)
                        topMargin = dp(y)
                    })
            }
            face("△", R.string.action_place, DosKeys.F3, 52, 0, 'r')
            face("□", R.string.action_pick_up, DosKeys.F1, 0, 52)
            face("○", R.string.action_fire, keys.fire, 104, 52, quitKey = 'n')
            face("×", R.string.action_jump, keys.jump, 52, 104, 'c', quitKey = 'y')
        }
        addView(actions, FrameLayout.LayoutParams(dp(158), dp(158), Gravity.BOTTOM or Gravity.RIGHT).apply {
            bottomMargin = dp(14)
            rightMargin = dp(14)
        })
        addView(quitHint, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
            .apply { bottomMargin = dp(72) })
    }

    private fun showControlsInfo(session: DosSession) {
        if (game !== session || controlsInfo != null) return
        floatingStick?.reset()
        session.setPaused(true)
        val popup = AlertDialog.Builder(this)
            .setTitle(R.string.controls_info_title)
            .setMessage(getString(R.string.controls_info_message, actionKeys().label))
            .setPositiveButton(R.string.close, null)
            .create()
        controlsInfo = popup
        popup.setOnDismissListener {
            if (controlsInfo === popup) {
                controlsInfo = null
                if (game === session && foreground && !isFinishing && !isDestroyed) {
                    session.setPaused(false)
                }
            }
        }
        popup.show()
    }

    private fun overlayButton(
        symbol: String, description: String, key: Int, session: DosSession, round: Boolean,
        resolveKey: () -> Int? = { key },
    ): Button = keyButton(symbol, description, session, resolveKey).apply { styleOverlayButton(round) }

    private fun Button.styleOverlayButton(round: Boolean) {
        isAllCaps = false
        textSize = if (round) 24f else 15f
        setTextColor(Color.WHITE)
        minHeight = 0
        minimumHeight = 0
        setPadding(0, 0, 0, 0)
        fun fill(color: Int) = GradientDrawable().apply {
            shape = if (round) GradientDrawable.OVAL else GradientDrawable.RECTANGLE
            if (!round) cornerRadius = dp(13).toFloat()
            setColor(color)
            setStroke(dp(1), 0x9979bbd4.toInt())
        }
        backgroundTintList = null
        background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), fill(0xcc315b73.toInt()))
            addState(intArrayOf(), fill(0x99101725.toInt()))
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun keyButton(label: String, description: String, session: DosSession, resolveKey: () -> Int?): Button =
        Button(this).apply {
            text = label
            contentDescription = description
            isAllCaps = false
            minimumWidth = 0
            minWidth = 0
            var fromTouch = false
            var heldKey: Int? = null
            setOnClickListener {
                if (!fromTouch) {
                    resolveKey()?.let { key ->
                        session.key(key, true)
                        session.key(key, false)
                    }
                }
            }
            setOnTouchListener { view, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        view.isPressed = true
                        heldKey = resolveKey()
                        heldKey?.let { session.key(it, true) }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        view.isPressed = false
                        heldKey?.let { session.key(it, false) }
                        heldKey = null
                        if (event.actionMasked == MotionEvent.ACTION_UP) {
                            fromTouch = true
                            view.performClick()
                            fromTouch = false
                        }
                    }
                }
                true
            }
        }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val session = game
        val id = DosKeys.fromAndroid(event.keyCode)
        if (session != null && id != null &&
            (event.action == KeyEvent.ACTION_DOWN || event.action == KeyEvent.ACTION_UP)
        ) {
            if (event.repeatCount == 0) session.key(id, event.action == KeyEvent.ACTION_DOWN, event.unicodeChar)
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun finishFromDosPrompt(session: DosSession) {
        if (game !== session || endingGame) return
        endingGame = true
        floatingStick?.reset()
        session.key('y'.code, true)
        session.key('y'.code, false)
        val transition = TextView(this).apply {
            setBackgroundColor(Color.BLACK)
            setTextColor(Color.WHITE)
            textSize = 20f
            gravity = Gravity.CENTER
            setText(R.string.game_ending)
        }
        showContent(transition)
        // The DOS program can ignore a key or fail to exit. The player already confirmed quitting.
        transition.postDelayed({
            if (game === session && endingGame && !isDestroyed && !isFinishing) showGameEnded()
        }, 2000)
    }

    private fun showGameEnded() {
        stopGame()
        gameEnded = true
        showContent(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.BLACK)
            addView(TextView(context).apply {
                setText(R.string.game_ended)
                setTextColor(Color.WHITE)
                textSize = 28f
                gravity = Gravity.CENTER
            })
            addView(menuButton(R.string.new_game, ::startGame))
            addView(menuButton(R.string.exit_app, ::finishAndRemoveTask))
        })
    }

    private fun stopGame() {
        floatingStick?.reset()
        floatingStick = null
        game?.stop()
        game = null
        endingGame = false
    }

    private fun leaveGame() {
        stopGame()
        gameEnded = false
        showMenu()
    }

    @Deprecated("Framework Activity back API")
    override fun onBackPressed() {
        if (game != null) leaveGame() else {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }

    override fun onPause() {
        foreground = false
        floatingStick?.reset()
        game?.setPaused(true)
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        foreground = true
        updateSystemBars(game != null)
        game?.setPaused(controlsInfo != null)
    }

    override fun onDestroy() {
        val popup = controlsInfo
        controlsInfo = null
        popup?.dismiss()
        game?.stop()
        filesWorker.shutdown()
        staged?.delete()
        super.onDestroy()
    }

    private fun message(title: String, detail: String) {
        AlertDialog.Builder(this).setTitle(title).setMessage(detail)
            .setPositiveButton(R.string.close, null).show()
    }

    @Suppress("DEPRECATION")
    private fun updateSystemBars(immersive: Boolean) {
        if (Build.VERSION.SDK_INT >= 30) {
            window.insetsController?.let { controller ->
                val bars = WindowInsets.Type.systemBars()
                if (immersive) {
                    controller.systemBarsBehavior =
                        android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    controller.hide(bars)
                } else {
                    controller.show(bars)
                }
            }
        } else {
            window.decorView.systemUiVisibility = if (immersive) {
                View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            } else 0
        }
    }

    private fun showContent(screen: View) {
        val immersive = game != null
        if (Build.VERSION.SDK_INT >= 35) {
            screen.setOnApplyWindowInsetsListener { view, insets ->
                val types = if (immersive) WindowInsets.Type.displayCutout() else
                    WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
                val padding = insets.getInsets(types)
                view.setPadding(padding.left, padding.top, padding.right, padding.bottom)
                insets
            }
        }
        setContentView(screen)
        updateSystemBars(immersive)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    private companion object {
        const val IMPORT_GAME = 10
    }
}
