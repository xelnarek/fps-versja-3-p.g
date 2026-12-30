package com.example.game.engine

/**
 * Thread-safe bridge combining multi-touch, keyboard/mouse (Pointer Capture + drag),
 * and Bluetooth/USB gamepad input without allocations during the game loop.
 */
class InputController {
    private val lock = Any()

    // Touch inputs
    private var touchMoveX = 0f
    private var touchMoveY = 0f
    private var touchLookDX = 0f
    private var touchLookDY = 0f
    private var touchFireHeld = false
    private var touchFireJustPressed = false
    private var touchHomingHeld = false
    private var touchHomingJustPressed = false

    // Keyboard & Mouse inputs
    private var keyW = false
    private var keyS = false
    private var keyA = false
    private var keyD = false
    private var keyHoming = false
    private var mouseLookDX = 0f
    private var mouseLookDY = 0f
    private var mouseFireHeld = false
    private var mouseFireJustPressed = false
    private var mouseHomingHeld = false
    private var mouseHomingJustPressed = false

    // Gamepad inputs
    private var padMoveX = 0f
    private var padMoveY = 0f
    private var padLookX = 0f
    private var padLookY = 0f
    private var padFireHeld = false
    private var padFireJustPressed = false
    private var padHomingHeld = false
    private var padHomingJustPressed = false

    // One-shot buffered actions
    private var jumpRequested = false
    private var dodgeRequested = false
    private var restartRequested = false
    private var pauseRequested = false
    private var cycleWeaponRequested = false
    private var quickSwapWeaponRequested = false
    private var selectWeaponIndex = -1

    @Volatile var lastInputWasTouch = true
        private set

    class FrameInput(
        var moveX: Float = 0f,
        var moveZ: Float = 0f,
        var lookDX: Float = 0f,
        var lookDY: Float = 0f,
        var padLookX: Float = 0f,
        var padLookY: Float = 0f,
        var fireHeld: Boolean = false,
        var fireJustPressed: Boolean = false,
        var homingHeld: Boolean = false,
        var homingJustPressed: Boolean = false,
        var jumpRequested: Boolean = false,
        var dodgeRequested: Boolean = false,
        var restartRequested: Boolean = false,
        var pauseRequested: Boolean = false,
        var cycleWeaponRequested: Boolean = false,
        var quickSwapWeaponRequested: Boolean = false,
        var selectWeaponIndex: Int = -1
    )

    fun setTouchMove(x: Float, y: Float) {
        synchronized(lock) {
            touchMoveX = x.coerceIn(-1f, 1f)
            touchMoveY = y.coerceIn(-1f, 1f)
            if (x != 0f || y != 0f) lastInputWasTouch = true
        }
    }

    fun addTouchLookDelta(dx: Float, dy: Float) {
        synchronized(lock) {
            touchLookDX += dx
            touchLookDY += dy
            lastInputWasTouch = true
        }
    }

    fun setTouchFire(down: Boolean) {
        synchronized(lock) {
            if (down && !touchFireHeld) {
                touchFireJustPressed = true
            }
            touchFireHeld = down
            lastInputWasTouch = true
        }
    }

    fun setTouchHoming(down: Boolean) {
        synchronized(lock) {
            if (down && !touchHomingHeld) {
                touchHomingJustPressed = true
            }
            touchHomingHeld = down
            lastInputWasTouch = true
        }
    }

    fun triggerJump(fromTouch: Boolean) {
        synchronized(lock) {
            jumpRequested = true
            if (fromTouch) lastInputWasTouch = true
        }
    }

    fun triggerDodge(fromTouch: Boolean) {
        synchronized(lock) {
            dodgeRequested = true
            if (fromTouch) lastInputWasTouch = true
        }
    }

    fun triggerRestart() {
        synchronized(lock) {
            restartRequested = true
        }
    }

    fun triggerPause() {
        synchronized(lock) {
            pauseRequested = true
        }
    }

    fun triggerCycleWeapon() {
        synchronized(lock) {
            cycleWeaponRequested = true
        }
    }

    fun triggerQuickSwapWeapon() {
        synchronized(lock) {
            quickSwapWeaponRequested = true
        }
    }

    fun triggerSelectWeapon(index: Int) {
        synchronized(lock) {
            selectWeaponIndex = index
        }
    }

    fun setKeyMove(w: Boolean? = null, s: Boolean? = null, a: Boolean? = null, d: Boolean? = null) {
        synchronized(lock) {
            if (w != null) keyW = w
            if (s != null) keyS = s
            if (a != null) keyA = a
            if (d != null) keyD = d
            lastInputWasTouch = false
        }
    }

    fun setKeyHoming(down: Boolean) {
        synchronized(lock) {
            if (down && !keyHoming) mouseHomingJustPressed = true
            keyHoming = down
            lastInputWasTouch = false
        }
    }

    fun addMouseLookDelta(dx: Float, dy: Float) {
        synchronized(lock) {
            mouseLookDX += dx
            mouseLookDY += dy
            lastInputWasTouch = false
        }
    }

    fun setMouseFire(down: Boolean) {
        synchronized(lock) {
            if (down && !mouseFireHeld) mouseFireJustPressed = true
            mouseFireHeld = down
            lastInputWasTouch = false
        }
    }

    fun setMouseHoming(down: Boolean) {
        synchronized(lock) {
            if (down && !mouseHomingHeld) mouseHomingJustPressed = true
            mouseHomingHeld = down
            lastInputWasTouch = false
        }
    }

    fun setGamepadAxes(moveX: Float, moveY: Float, lookX: Float, lookY: Float) {
        synchronized(lock) {
            padMoveX = deadzone(moveX, 0.14f)
            padMoveY = deadzone(moveY, 0.14f)
            padLookX = deadzone(lookX, 0.14f)
            padLookY = deadzone(lookY, 0.14f)
            if (padMoveX != 0f || padMoveY != 0f || padLookX != 0f || padLookY != 0f) {
                lastInputWasTouch = false
            }
        }
    }

    fun setGamepadFire(down: Boolean) {
        synchronized(lock) {
            if (down && !padFireHeld) padFireJustPressed = true
            padFireHeld = down
            lastInputWasTouch = false
        }
    }

    fun setGamepadHoming(down: Boolean) {
        synchronized(lock) {
            if (down && !padHomingHeld) padHomingJustPressed = true
            padHomingHeld = down
            lastInputWasTouch = false
        }
    }

    fun clearHeldStates() {
        synchronized(lock) {
            touchMoveX = 0f; touchMoveY = 0f
            touchLookDX = 0f; touchLookDY = 0f
            touchFireHeld = false; touchFireJustPressed = false
            touchHomingHeld = false; touchHomingJustPressed = false
            keyW = false; keyS = false; keyA = false; keyD = false; keyHoming = false
            mouseLookDX = 0f; mouseLookDY = 0f
            mouseFireHeld = false; mouseFireJustPressed = false
            mouseHomingHeld = false; mouseHomingJustPressed = false
            padMoveX = 0f; padMoveY = 0f; padLookX = 0f; padLookY = 0f
            padFireHeld = false; padFireJustPressed = false
            padHomingHeld = false; padHomingJustPressed = false
            jumpRequested = false
            dodgeRequested = false
        }
    }

    fun consume(out: FrameInput) {
        synchronized(lock) {
            val kmX = (if (keyD) 1f else 0f) - (if (keyA) 1f else 0f)
            val kmZ = (if (keyW) 1f else 0f) - (if (keyS) 1f else 0f)
            out.moveX = (touchMoveX + kmX + padMoveX).coerceIn(-1f, 1f)
            // Touch Y down is positive screen delta, so forward = -touchMoveY
            out.moveZ = (-touchMoveY + kmZ - padMoveY).coerceIn(-1f, 1f)

            out.lookDX = touchLookDX * 0.24f + mouseLookDX * 0.16f
            out.lookDY = touchLookDY * 0.24f + mouseLookDY * 0.16f
            out.padLookX = padLookX
            out.padLookY = padLookY

            touchLookDX = 0f; touchLookDY = 0f
            mouseLookDX = 0f; mouseLookDY = 0f

            out.fireHeld = touchFireHeld || mouseFireHeld || padFireHeld
            out.fireJustPressed = touchFireJustPressed || mouseFireJustPressed || padFireJustPressed
            touchFireJustPressed = false
            mouseFireJustPressed = false
            padFireJustPressed = false

            out.homingHeld = touchHomingHeld || mouseHomingHeld || keyHoming || padHomingHeld
            out.homingJustPressed = touchHomingJustPressed || mouseHomingJustPressed || padHomingJustPressed
            touchHomingJustPressed = false
            mouseHomingJustPressed = false
            padHomingJustPressed = false

            out.jumpRequested = jumpRequested
            out.dodgeRequested = dodgeRequested
            out.restartRequested = restartRequested
            out.pauseRequested = pauseRequested
            out.cycleWeaponRequested = cycleWeaponRequested
            out.quickSwapWeaponRequested = quickSwapWeaponRequested
            out.selectWeaponIndex = selectWeaponIndex
            jumpRequested = false
            dodgeRequested = false
            restartRequested = false
            pauseRequested = false
            cycleWeaponRequested = false
            quickSwapWeaponRequested = false
            selectWeaponIndex = -1
        }
    }

    private fun deadzone(v: Float, dz: Float): Float {
        val av = kotlin.math.abs(v)
        if (av < dz) return 0f
        val scaled = ((av - dz) / (1f - dz)).coerceIn(0f, 1f)
        return if (v < 0f) -scaled else scaled
    }
}
