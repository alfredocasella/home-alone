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
        File(filesDir, name)
    }
    private var staged: File? = null
    private var game: DosSession? = null
    private var importInProgress = false
    private var foreground = false
    private var floatingStick: FloatingStick? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState?.getBoolean("menuOnly") != true && (embeddedGame || archive.isFile)) {
            startGame()
        } else {
            showMenu()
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
            .setNegativeButton(android.R.string.cancel) { dialog, _ -> dialog.cancel() }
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
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("menuOnly", game == null && !importInProgress)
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
                    GameArchive.install(input, startup, archive, exitOnReturn = true)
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
        val screen = DosScreen(this)
        val session = DosSession(screen, archive, File(filesDir, "dos")) { finished, failure ->
            runOnUiThread {
                if (!isDestroyed && !isFinishing && game === finished) {
                    leaveGame()
                    if (failure != null) message(getString(R.string.start_game), failure)
                }
            }
        }
        game = session
        session.setPaused(!foreground)
        showContent(gameLayout(screen, session))
        session.start()
    }

    private fun gameLayout(screen: DosScreen, session: DosSession) = FrameLayout(this).apply {
        isMotionEventSplittingEnabled = true
        addView(screen, FrameLayout.LayoutParams(-1, -1))
        val stick = FloatingStick(context) { key, down -> session.key(key, down) }
        floatingStick = stick
        addView(stick, FrameLayout.LayoutParams(-1, -1))

        fun shoulder(symbol: String, description: String, key: Int, side: Int, offset: Int) {
            addView(overlayButton(symbol, description, key, session, round = false),
                FrameLayout.LayoutParams(dp(54), dp(48), Gravity.TOP or side).apply {
                    topMargin = dp(6)
                    if (side == Gravity.LEFT) leftMargin = dp(offset) else rightMargin = dp(offset)
                })
        }
        shoulder("L1", getString(R.string.action_select), DosKeys.F2, Gravity.LEFT, 10)
        shoulder("L2", "Enter", DosKeys.ENTER, Gravity.LEFT, 70)
        shoulder("R1", getString(R.string.action_ready), 'n'.code, Gravity.RIGHT, 10)
        shoulder("R2", "Escape", DosKeys.ESCAPE, Gravity.RIGHT, 70)

        val promptControls = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(overlayButton(getString(R.string.dos_space), getString(R.string.dos_space),
                DosKeys.SPACE, session, round = false), LinearLayout.LayoutParams(dp(64), dp(48)))
            addView(Button(context).apply {
                setText(R.string.dos_keys)
                styleOverlayButton(round = false)
                setOnClickListener { showPromptKeys(session) }
            }, LinearLayout.LayoutParams(dp(64), dp(48)).apply { leftMargin = dp(6) })
        }
        addView(promptControls, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
            .apply { topMargin = dp(6) })

        val keys = actionKeys()
        val actions = FrameLayout(context).apply {
            isMotionEventSplittingEnabled = true
            fun face(symbol: String, label: Int, key: Int, x: Int, y: Int) {
                addView(overlayButton(symbol, getString(label), key, session, round = true),
                    FrameLayout.LayoutParams(dp(54), dp(54), Gravity.TOP or Gravity.LEFT).apply {
                        leftMargin = dp(x)
                        topMargin = dp(y)
                    })
            }
            face("△", R.string.action_place, DosKeys.F3, 52, 0)
            face("□", R.string.action_pick_up, DosKeys.F1, 0, 52)
            face("○", R.string.action_fire, keys.fire, 104, 52)
            face("×", R.string.action_jump, keys.jump, 52, 104)
        }
        addView(actions, FrameLayout.LayoutParams(dp(158), dp(158), Gravity.BOTTOM or Gravity.RIGHT).apply {
            bottomMargin = dp(14)
            rightMargin = dp(14)
        })
    }

    private fun showPromptKeys(session: DosSession) {
        val descriptions = mapOf(
            'y' to R.string.dos_yes, 'n' to R.string.dos_no, 'c' to R.string.dos_continue,
            'm' to R.string.dos_music, 'a' to R.string.dos_sound, 'r' to R.string.dos_restart,
            'q' to R.string.dos_quit,
        )
        val keyboard = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val dialog = AlertDialog.Builder(this).setTitle(R.string.dos_keys)
            .setView(ScrollView(this).apply { addView(keyboard) })
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        for (letters in ('a'..'z').chunked(7)) {
            keyboard.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                for (letter in letters) {
                    addView(Button(context).apply {
                        text = letter.uppercase()
                        contentDescription = descriptions[letter]?.let(::getString) ?: text
                        minWidth = 0
                        minimumWidth = 0
                        setPadding(0, 0, 0, 0)
                        setOnClickListener {
                            session.key(letter.code, true, letter.code)
                            session.key(letter.code, false)
                            dialog.dismiss()
                        }
                    }, LinearLayout.LayoutParams(0, -2, 1f))
                }
            })
        }
        dialog.show()
    }

    private fun overlayButton(
        symbol: String, description: String, key: Int, session: DosSession, round: Boolean
    ): Button = keyButton(symbol, description, key, session).apply { styleOverlayButton(round) }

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
    private fun keyButton(label: String, description: String, id: Int, session: DosSession): Button =
        Button(this).apply {
            text = label
            contentDescription = description
            isAllCaps = false
            minimumWidth = 0
            minWidth = 0
            var fromTouch = false
            setOnClickListener {
                if (!fromTouch) {
                    session.key(id, true)
                    session.key(id, false)
                }
            }
            setOnTouchListener { view, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        view.isPressed = true
                        session.key(id, true)
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        view.isPressed = false
                        session.key(id, false)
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

    private fun leaveGame() {
        floatingStick?.reset()
        floatingStick = null
        game?.stop()
        game = null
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
        game?.setPaused(false)
    }

    override fun onDestroy() {
        game?.stop()
        filesWorker.shutdown()
        staged?.delete()
        super.onDestroy()
    }

    private fun message(title: String, detail: String) {
        AlertDialog.Builder(this).setTitle(title).setMessage(detail)
            .setPositiveButton(R.string.close, null).show()
    }

    private fun showContent(screen: View) {
        if (Build.VERSION.SDK_INT >= 35) {
            screen.setOnApplyWindowInsetsListener { view, insets ->
                val bars = insets.getInsets(
                    WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
                )
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                insets
            }
        }
        setContentView(screen)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    private companion object {
        const val IMPORT_GAME = 10
    }
}
