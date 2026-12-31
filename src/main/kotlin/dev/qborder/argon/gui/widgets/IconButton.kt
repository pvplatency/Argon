package dev.qborder.argon.gui.widgets

import dev.qborder.argon.cfg.UiConfig
import dev.qborder.argon.gui.render.UIRenderer
import dev.qborder.argon.gui.screens.ConfigScreen
import dev.qborder.argon.mixin.ScreenAccessor
import dev.qborder.argon.util.ScreenUtil
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.Renderable
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.contents.TranslatableContents
import kotlin.math.abs

object IconButton {

    const val SIZE = 20
    private const val GAP = 4
    private const val ICON_PADDING = 2
    private const val BADGE_SIZE = 8
    private const val ROW_Y_TOLERANCE = 2
    private const val ICON_ROW_MAX_W = 24

    @JvmField
    var pendingRestart: Boolean = false

    fun addToScreen(
        screen: Screen,
        anchorBtn: Button?,
        rightOf: Boolean = true,
        centerRow: Boolean = false
    ): Button? {
        if (anchorBtn == null) return null

        val btn = Button.builder(Component.empty()) {
            ScreenUtil.open(ConfigScreen(screen))
        }.bounds(0, 0, SIZE, SIZE).build()

        updatePosition(screen, btn, anchorBtn, rightOf, centerRow)
        val accessor = screen as ScreenAccessor
        accessor.`argon$addRenderableWidget`(btn)
        //? if >=26.4 {
        accessor.`argon$getRenderables`().add(Renderable { graphics -> renderIcon(graphics, btn) })
        //?} else {
        /*accessor.`argon$getRenderables`().add(Renderable { graphics, _, _, _ -> renderIcon(graphics, btn) })
        *///?}

        return btn
    }

    fun updatePosition(
        btn: Button,
        anchorBtn: Button,
        rightOf: Boolean = true
    ) {
        btn.setX(if (rightOf) anchorBtn.getX() + anchorBtn.getWidth() + GAP else anchorBtn.getX() - SIZE - GAP)
        btn.setY(anchorBtn.getY())
    }

    fun updatePosition(
        screen: Screen,
        btn: Button,
        anchorBtn: Button,
        rightOf: Boolean = true,
        centerRow: Boolean = false
    ) {
        val rowY = anchorBtn.getY()
        val siblings = rowWidgets(screen, rowY, btn)

        if (centerRow && siblings.isNotEmpty() && siblings.all { it.getWidth() <= ICON_ROW_MAX_W }) {
            val ordered = siblings.sortedBy { it.getX() }.toMutableList()
            ordered.add(btn)
            val totalW = ordered.sumOf { it.getWidth() } + (ordered.size - 1) * GAP
            var x = (screen.width - totalW) / 2
            for (w in ordered) {
                w.setX(x)
                w.setY(rowY)
                x += w.getWidth() + GAP
            }
            return
        }

        val y = rowY
        val candidateX = if (rightOf) {
            findFreeXRight(anchorBtn, siblings)
        } else {
            findFreeXLeft(anchorBtn, siblings)
        }
        btn.setX(candidateX)
        btn.setY(y)
    }

    private fun rowWidgets(screen: Screen, rowY: Int, exclude: Button): List<AbstractWidget> {
        return (screen as ScreenAccessor).`argon$getRenderables`()
            .filterIsInstance<AbstractWidget>()
            .filter { it !== exclude && abs(it.getY() - rowY) <= ROW_Y_TOLERANCE }
    }

    private fun overlapsAny(x: Int, w: Int, others: List<AbstractWidget>): Boolean {
        val right = x + w
        return others.any { o ->
            x < o.getX() + o.getWidth() + GAP && right + GAP > o.getX()
        }
    }

    private fun findFreeXRight(anchor: Button, others: List<AbstractWidget>): Int {
        var x = anchor.getX() + anchor.getWidth() + GAP
        while (overlapsAny(x, SIZE, others)) {
            val blocker = others.firstOrNull { o ->
                x < o.getX() + o.getWidth() + GAP && x + SIZE + GAP > o.getX()
            } ?: break
            x = blocker.getX() + blocker.getWidth() + GAP
        }
        return x
    }

    private fun findFreeXLeft(anchor: Button, others: List<AbstractWidget>): Int {
        var x = anchor.getX() - SIZE - GAP
        while (overlapsAny(x, SIZE, others)) {
            val blocker = others.firstOrNull { o ->
                x < o.getX() + o.getWidth() + GAP && x + SIZE + GAP > o.getX()
            } ?: break
            x = blocker.getX() - SIZE - GAP
        }
        return x
    }

    fun renderIcon(context: GuiGraphicsExtractor, btn: Button?) {
        if (btn == null) return
        //? if >=26.4 {
        if (!btn.isVisible) return
        //?} else {
        /*if (!btn.visible) return
        *///?}
        val iconSize = SIZE - ICON_PADDING * 2
        UIRenderer.drawTexture(context, UIRenderer.ICON_TEXTURE, btn.getX() + ICON_PADDING, btn.getY() + ICON_PADDING, iconSize, iconSize)
        renderBadge(context, btn)
    }

    private fun renderBadge(context: GuiGraphicsExtractor, btn: Button) {
        val sprite = when {
            pendingRestart -> UIRenderer.BADGE_RESTART_SPRITE
            !UiConfig.settingsViewed -> UIRenderer.BADGE_NEW_SPRITE
            else -> return
        }
        val bx = btn.getX() + btn.getWidth() - BADGE_SIZE + 2
        val by = btn.getY() - 2
        UIRenderer.drawSprite(context, sprite, bx, by, BADGE_SIZE, BADGE_SIZE)
    }

    fun findButton(screen: Screen, vararg keywords: String): Button? {
        val buttons = (screen as ScreenAccessor).`argon$getRenderables`().filterIsInstance<Button>()
        buttons.find { btn ->
            val key = (btn.getMessage().contents as? TranslatableContents)?.key ?: return@find false
            keywords.any { key.equals(it, ignoreCase = true) }
        }?.let { return it }
        return buttons.find { btn ->
            val msg = btn.getMessage().string.lowercase()
            keywords.any { msg.contains(it.lowercase()) }
        }
    }
}
