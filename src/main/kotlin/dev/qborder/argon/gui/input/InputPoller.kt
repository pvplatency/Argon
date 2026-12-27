package dev.qborder.argon.gui.input

import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.Minecraft
//? if >=26.3 {
import org.lwjgl.sdl.SDLMouse
//?} else {
/*import org.lwjgl.glfw.GLFW
*///?}

object InputPoller {
    private var prevLmb = false
    private var prevRmb = false
    private var prevMmb = false
    private var prevEsc = false
    private var firstFrame = true

    var isDragging = false
    var lastDragX = 0.0
    var lastDragY = 0.0

    private var arrowLeftHeld = 0L
    private var arrowLeftFire = 0L
    private var arrowRightHeld = 0L
    private var arrowRightFire = 0L

    private val searchKeyStates = mutableMapOf<Int, Boolean>()
    private val charKeyStates = mutableMapOf<Int, Boolean>()

    private const val KEY_REPEAT_DELAY = 400L
    private const val KEY_REPEAT_RATE = 50L

    interface Callbacks {
        fun onClick(mx: Double, my: Double, button: Int)
        fun onRelease(mx: Int, my: Int, button: Int)
        fun onDrag(mx: Int, my: Int, dx: Double, dy: Double)
        fun onEsc()
        fun onKeyPress(keyCode: Int, scanCode: Int, modifiers: Int)
        fun onSearchKey(keyCode: Int)
        fun onCharTyped(chr: Char)
        fun onSearchFocus()
        fun onSelectAll() {}
        fun onSave() {}
        fun isSearchFocused(): Boolean
    }

    private fun isKeyPressed(key: Int): Boolean {
        //? if >=26.3 {
        return InputConstants.isKeyDown(key)
        //?} else {
        /*return GLFW.glfwGetKey(Minecraft.getInstance().window.handle(), key) == GLFW.GLFW_PRESS
        *///?}
    }

    private fun readMouseButtons(): Int {
        //? if >=26.3 {
        return SDLMouse.SDL_GetMouseState(null, null)
        //?} else {
        /*val handle = Minecraft.getInstance().window.handle()
        var mask = 0
        if (GLFW.glfwGetMouseButton(handle, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS) mask = mask or 1
        if (GLFW.glfwGetMouseButton(handle, GLFW.GLFW_MOUSE_BUTTON_MIDDLE) == GLFW.GLFW_PRESS) mask = mask or 2
        if (GLFW.glfwGetMouseButton(handle, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS) mask = mask or 4
        return mask
        *///?}
    }

    fun reset() {
        firstFrame = true
        isDragging = false
        arrowLeftHeld = 0L
        arrowLeftFire = 0L
        arrowRightHeld = 0L
        arrowRightFire = 0L
        searchKeyStates.clear()
        charKeyStates.clear()
    }

    fun poll(mx: Double, my: Double, cb: Callbacks) {
        val btnMask = readMouseButtons()
        val lmb = (btnMask and 1) != 0
        val mmb = (btnMask and 2) != 0
        val rmb = (btnMask and 4) != 0
        val esc = isKeyPressed(InputConstants.KEY_ESCAPE)

        if (firstFrame) {
            firstFrame = false
            prevLmb = lmb
            prevRmb = rmb
            prevMmb = mmb
            prevEsc = esc
            lastDragX = mx
            lastDragY = my
            return
        }

        if (lmb && !prevLmb) cb.onClick(mx, my, 0)
        if (rmb && !prevRmb) cb.onClick(mx, my, 1)
        if (mmb && !prevMmb) cb.onClick(mx, my, 2)

        if (!lmb && prevLmb) {
            cb.onRelease(mx.toInt(), my.toInt(), 0)
            isDragging = false
        }
        if (!rmb && prevRmb) cb.onRelease(mx.toInt(), my.toInt(), 1)
        if (!mmb && prevMmb) cb.onRelease(mx.toInt(), my.toInt(), 2)

        if (lmb && prevLmb && isDragging) {
            val dx = mx - lastDragX
            val dy = my - lastDragY
            if (dx != 0.0 || dy != 0.0) cb.onDrag(mx.toInt(), my.toInt(), dx, dy)
        }

        if (esc && !prevEsc) cb.onEsc()

        val now = System.currentTimeMillis()
        val ctrlHeld = isKeyPressed(InputConstants.KEY_LCONTROL) || isKeyPressed(InputConstants.KEY_RCONTROL)

        val fPressed = isKeyPressed(InputConstants.KEY_F)
        if (ctrlHeld && fPressed && charKeyStates[InputConstants.KEY_F] != true && !cb.isSearchFocused()) {
            cb.onSearchFocus()
        }
        charKeyStates[InputConstants.KEY_F] = fPressed

        val aPressed = isKeyPressed(InputConstants.KEY_A)
        if (ctrlHeld && aPressed && charKeyStates[InputConstants.KEY_A] != true && cb.isSearchFocused()) {
            cb.onSelectAll()
        }
        charKeyStates[InputConstants.KEY_A] = aPressed

        val sPressed = isKeyPressed(InputConstants.KEY_S)
        if (ctrlHeld && sPressed && charKeyStates[InputConstants.KEY_S] != true) {
            cb.onSave()
        }
        charKeyStates[InputConstants.KEY_S] = sPressed

        if (cb.isSearchFocused()) {
            pollSearchKey(KeyCodes.BACKSPACE, cb)
            pollSearchKey(KeyCodes.DELETE, cb)
            pollSearchKey(KeyCodes.LEFT, cb)
            pollSearchKey(KeyCodes.RIGHT, cb)
            pollSearchKey(KeyCodes.HOME, cb)
            pollSearchKey(KeyCodes.END, cb)
        } else {
            pollKeyRepeat(KeyCodes.LEFT, now, ::arrowLeftHeld, ::arrowLeftFire, cb)
            pollKeyRepeat(KeyCodes.RIGHT, now, ::arrowRightHeld, ::arrowRightFire, cb)
        }

        lastDragX = mx
        lastDragY = my
        prevLmb = lmb
        prevRmb = rmb
        prevMmb = mmb
        prevEsc = esc
    }

    private fun pollSearchKey(key: Int, cb: Callbacks) {
        val pressed = isKeyPressed(key)
        if (pressed && searchKeyStates[key] != true) cb.onSearchKey(key)
        searchKeyStates[key] = pressed
    }

    private fun pollKeyRepeat(
        key: Int,
        now: Long,
        heldTime: kotlin.reflect.KMutableProperty0<Long>,
        lastFire: kotlin.reflect.KMutableProperty0<Long>,
        cb: Callbacks
    ) {
        val pressed = isKeyPressed(key)
        if (!pressed) {
            heldTime.set(0L)
            lastFire.set(0L)
            return
        }
        if (heldTime.get() == 0L) {
            heldTime.set(now)
            lastFire.set(now)
            cb.onKeyPress(key, 0, 0)
            return
        }
        if (now - heldTime.get() >= KEY_REPEAT_DELAY && now - lastFire.get() >= KEY_REPEAT_RATE) {
            lastFire.set(now)
            cb.onKeyPress(key, 0, 0)
        }
    }
}
