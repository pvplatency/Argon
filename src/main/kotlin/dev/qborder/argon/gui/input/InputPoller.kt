package dev.qborder.argon.gui.input

//? if >=26.3 {
import org.lwjgl.sdl.SDLMouse
//?} else {
/*import net.minecraft.client.Minecraft
import org.lwjgl.glfw.GLFW
*///?}

object InputPoller {
    private var prevLmb = false
    private var prevRmb = false
    private var prevMmb = false
    private var firstFrame = true

    var isDragging = false
    var lastDragX = 0.0
    var lastDragY = 0.0

    interface Callbacks {
        fun onClick(mx: Double, my: Double, button: Int)
        fun onRelease(mx: Int, my: Int, button: Int)
        fun onDrag(mx: Int, my: Int, dx: Double, dy: Double)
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
    }

    fun poll(mx: Double, my: Double, cb: Callbacks) {
        val btnMask = readMouseButtons()
        val lmb = (btnMask and 1) != 0
        val mmb = (btnMask and 2) != 0
        val rmb = (btnMask and 4) != 0

        if (firstFrame) {
            firstFrame = false
            prevLmb = lmb
            prevRmb = rmb
            prevMmb = mmb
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

        lastDragX = mx
        lastDragY = my
        prevLmb = lmb
        prevRmb = rmb
        prevMmb = mmb
    }
}
