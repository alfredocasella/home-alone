package com.ac.homealone

import android.app.Activity
import android.app.AlertDialog
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.WindowInsets
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.roundToInt

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val menu = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(16), dp(24), dp(16))
            addView(TextView(context).apply {
                setText(R.string.app_name)
                textSize = 32f
                gravity = Gravity.CENTER
            })
            MenuAction.entries.forEach { action ->
                addView(Button(context).apply {
                    setText(action.label)
                    minimumWidth = dp(200)
                    setOnClickListener {
                        val message = action.availabilityMessage
                        if (message == null) {
                            finishAndRemoveTask()
                        } else {
                            AlertDialog.Builder(this@MainActivity)
                                .setTitle(action.label)
                                .setMessage(message)
                                .setPositiveButton(R.string.close, null)
                                .show()
                        }
                    }
                })
            }
        }
        val screen = ScrollView(this).apply {
            isFillViewport = true
            addView(menu)
        }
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
}
