package com.example

import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.game.data.GamePhase
import com.example.game.ui.GameScreen
import com.example.game.ui.GameViewModel
import com.example.ui.theme.InfernalWaveTheme

class MainActivity : ComponentActivity() {
    private val viewModel: GameViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()

        setContent {
            InfernalWaveTheme {
                GameScreen(
                    viewModel = viewModel,
                    onRequestPointerCapture = { requestPointerCaptureIfSupported() },
                    onReleasePointerCapture = { releasePointerCaptureIfActive() }
                )
            }
        }

        viewModel.onPhaseUpdate = { phase ->
            runOnUiThread {
                if (phase == GamePhase.DEAD || phase == GamePhase.PAUSED) {
                    releasePointerCaptureIfActive()
                }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemBars()
        } else {
            releasePointerCaptureIfActive()
            viewModel.input.clearHeldStates()
        }
    }

    override fun onPause() {
        super.onPause()
        releasePointerCaptureIfActive()
        viewModel.onHostPause()
    }

    override fun onResume() {
        super.onResume()
        viewModel.onHostResume()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val down = event.action == KeyEvent.ACTION_DOWN
        val repeat = event.repeatCount > 0
        when (event.keyCode) {
            KeyEvent.KEYCODE_W -> { viewModel.input.setKeyMove(w = down); return true }
            KeyEvent.KEYCODE_S -> { viewModel.input.setKeyMove(s = down); return true }
            KeyEvent.KEYCODE_A -> { viewModel.input.setKeyMove(a = down); return true }
            KeyEvent.KEYCODE_D -> { viewModel.input.setKeyMove(d = down); return true }
            KeyEvent.KEYCODE_E -> {
                viewModel.input.setKeyHoming(down); return true
            }
            KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT, KeyEvent.KEYCODE_C, KeyEvent.KEYCODE_BUTTON_THUMBL -> {
                if (down && !repeat) viewModel.input.triggerDodge(fromTouch = false); return true
            }
            KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_BUTTON_A -> {
                if (down && !repeat) viewModel.input.triggerJump(fromTouch = false); return true
            }
            KeyEvent.KEYCODE_R, KeyEvent.KEYCODE_BUTTON_B -> {
                if (down && !repeat) viewModel.input.triggerRestart(); return true
            }
            KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_Q, KeyEvent.KEYCODE_TAB -> {
                if (down && !repeat) viewModel.input.triggerCycleWeapon(); return true
            }
            KeyEvent.KEYCODE_F -> {
                if (down && !repeat) viewModel.input.triggerQuickSwapWeapon(); return true
            }
            KeyEvent.KEYCODE_1 -> {
                if (down && !repeat) viewModel.input.triggerSelectWeapon(0); return true
            }
            KeyEvent.KEYCODE_2 -> {
                if (down && !repeat) viewModel.input.triggerSelectWeapon(1); return true
            }
            KeyEvent.KEYCODE_3 -> {
                if (down && !repeat) viewModel.input.triggerSelectWeapon(2); return true
            }
            KeyEvent.KEYCODE_4 -> {
                if (down && !repeat) viewModel.input.triggerSelectWeapon(3); return true
            }
            KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_P, KeyEvent.KEYCODE_BUTTON_START -> {
                if (down && !repeat) viewModel.input.triggerPause(); return true
            }
            KeyEvent.KEYCODE_BUTTON_R1 -> { viewModel.input.setGamepadFire(down); return true }
            KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_X -> { viewModel.input.setGamepadHoming(down); return true }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        val isPad = (ev.source and android.view.InputDevice.SOURCE_JOYSTICK) == android.view.InputDevice.SOURCE_JOYSTICK
        if (isPad && ev.action == MotionEvent.ACTION_MOVE) {
            viewModel.input.setGamepadAxes(
                ev.getAxisValue(MotionEvent.AXIS_X),
                ev.getAxisValue(MotionEvent.AXIS_Y),
                ev.getAxisValue(MotionEvent.AXIS_Z),
                ev.getAxisValue(MotionEvent.AXIS_RZ)
            )
            val rt = maxOf(ev.getAxisValue(MotionEvent.AXIS_RTRIGGER), ev.getAxisValue(MotionEvent.AXIS_GAS))
            val lt = maxOf(ev.getAxisValue(MotionEvent.AXIS_LTRIGGER), ev.getAxisValue(MotionEvent.AXIS_BRAKE))
            viewModel.input.setGamepadFire(rt > 0.35f)
            viewModel.input.setGamepadHoming(lt > 0.35f)
            return true
        }
        return super.dispatchGenericMotionEvent(ev)
    }

    private fun hideSystemBars() {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    private fun requestPointerCaptureIfSupported() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !viewModel.input.lastInputWasTouch) {
            findFocusTarget()?.requestPointerCapture()
        }
    }

    private fun releasePointerCaptureIfActive() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val decor = window.decorView
            if (decor.hasPointerCapture()) {
                decor.releasePointerCapture()
            }
            findFocusTarget()?.let {
                if (it.hasPointerCapture()) it.releasePointerCapture()
            }
        }
    }

    private fun findFocusTarget(): View? = currentFocus ?: window.decorView
}
