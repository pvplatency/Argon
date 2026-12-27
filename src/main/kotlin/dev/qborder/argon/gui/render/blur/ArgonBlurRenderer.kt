package dev.qborder.argon.gui.render.blur

import com.mojang.blaze3d.pipeline.RenderTarget
import com.mojang.blaze3d.systems.RenderSystem
import dev.qborder.argon.cfg.UiConfig
import net.minecraft.client.Minecraft
import net.minecraft.resources.Identifier
import java.util.Optional
import java.util.OptionalDouble
import kotlin.math.max
import kotlin.math.min

//? if >=26.4 {
import com.mojang.blaze3d.pipeline.RenderPipeline
import com.mojang.renderpearl.api.GpuFormat
import com.mojang.renderpearl.api.buffers.GpuBuffer
import com.mojang.renderpearl.api.commands.CommandEncoder
import com.mojang.renderpearl.api.commands.RenderPass
import com.mojang.renderpearl.api.device.GpuDevice
import com.mojang.renderpearl.api.pipeline.BindGroupLayout
import com.mojang.renderpearl.api.pipeline.ColorTargetState
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology
import com.mojang.renderpearl.api.pipeline.UniformType
import com.mojang.renderpearl.api.textures.FilterMode
import com.mojang.renderpearl.api.textures.GpuTexture
import com.mojang.renderpearl.api.textures.GpuTextureView
import net.minecraft.client.renderer.RenderPassLayouts
//?} else if >=26.3 {
/*import com.mojang.renderpearl.api.GpuFormat
import com.mojang.renderpearl.api.buffers.GpuBuffer
import com.mojang.renderpearl.api.commands.CommandEncoder
import com.mojang.renderpearl.api.commands.RenderPass
import com.mojang.renderpearl.api.device.GpuDevice
import com.mojang.renderpearl.api.pipeline.BindGroupLayout
import com.mojang.renderpearl.api.pipeline.ColorTargetState
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology
import com.mojang.renderpearl.api.pipeline.RenderPipeline
import com.mojang.renderpearl.api.pipeline.UniformType
import com.mojang.renderpearl.api.textures.FilterMode
import com.mojang.renderpearl.api.textures.GpuTexture
import com.mojang.renderpearl.api.textures.GpuTextureView
*///?} else {
/*import com.mojang.blaze3d.GpuFormat
import com.mojang.blaze3d.buffers.GpuBuffer
import com.mojang.blaze3d.pipeline.BindGroupLayout
import com.mojang.blaze3d.pipeline.ColorTargetState
import com.mojang.blaze3d.pipeline.RenderPipeline
import com.mojang.blaze3d.shaders.UniformType
import com.mojang.blaze3d.systems.CommandEncoder
import com.mojang.blaze3d.systems.GpuDevice
import com.mojang.blaze3d.systems.RenderPass
import com.mojang.blaze3d.textures.FilterMode
import com.mojang.blaze3d.textures.GpuTexture
import com.mojang.blaze3d.textures.GpuTextureView
import com.mojang.blaze3d.PrimitiveTopology
*///?}

object ArgonBlurRenderer {
    private val FULLSCREEN_VSH = Identifier.fromNamespaceAndPath("argon", "core/argon_blur_fullscreen")
    private val GAUSSIAN_FSH = Identifier.fromNamespaceAndPath("argon", "core/argon_blur_gaussian")
    private val ROUNDED_FSH = Identifier.fromNamespaceAndPath("argon", "core/argon_blur_rounded")
    private val GLASS_FSH = Identifier.fromNamespaceAndPath("argon", "core/argon_blur_glass")

    private const val DIM_ALPHA = 64f / 255f
    private const val TEX_USAGE =
        GpuTexture.USAGE_COPY_DST or
            GpuTexture.USAGE_COPY_SRC or
            GpuTexture.USAGE_TEXTURE_BINDING or
            GpuTexture.USAGE_RENDER_ATTACHMENT

    private val UBO_USAGE = GpuBuffer.USAGE_UNIFORM or GpuBuffer.USAGE_MAP_WRITE

    private var activePanelX = 0f
    private var activePanelY = 0f
    private var activePanelW = 0f
    private var activePanelH = 0f
    private var activeCornerRadius = 2f
    private var panelBoundsValid = false

    private var bgTex: GpuTexture? = null
    private var bgView: GpuTextureView? = null
    private var pingTex: GpuTexture? = null
    private var pingView: GpuTextureView? = null
    private var pongTex: GpuTexture? = null
    private var pongView: GpuTextureView? = null

    private var allocFullW = 0
    private var allocFullH = 0
    private var allocDownW = 0
    private var allocDownH = 0

    private var blurHBuffer: GpuBuffer? = null
    private var blurVBuffer: GpuBuffer? = null
    private var effectBuffer: GpuBuffer? = null
    private var glassBuffer: GpuBuffer? = null

    private var gaussianPipeline: RenderPipeline? = null
    private var roundedPipeline: RenderPipeline? = null
    private var glassPipeline: RenderPipeline? = null

    fun setPanelBounds(x: Int, y: Int, w: Int, h: Int, guiScale: Double, cornerRadiusGui: Float = 2f) {
        val s = max(guiScale, 1.0).toFloat()
        activePanelX = x * s
        activePanelY = y * s
        activePanelW = w * s
        activePanelH = h * s
        activeCornerRadius = cornerRadiusGui * s
        panelBoundsValid = w > 0 && h > 0
    }

    fun clearPanelBounds() {
        panelBoundsValid = false
    }

    fun isCustomModeActive(): Boolean {
        val mode = UiConfig.blurMode
        return mode == "gaussian" || mode == "liquid_glass"
    }

    fun render(target: RenderTarget): Boolean {
        val mode = UiConfig.blurMode
        if (mode != "gaussian" && mode != "liquid_glass") {
            return false
        }
        val mc = Minecraft.getInstance()
        val device = RenderSystem.getDevice()
        val fullW = target.width
        val fullH = target.height
        if (fullW <= 0 || fullH <= 0) {
            return false
        }

        val srcTex = target.colorTexture ?: return false
        val targetView = target.colorTextureView ?: return false

        ensurePipelines()
        ensureBuffers(device)

        val downscale = computeDownscale(fullW, fullH)
        val downW = max(1, (fullW + downscale - 1) / downscale)
        val downH = max(1, (fullH + downscale - 1) / downscale)
        ensureTextures(device, fullW, fullH, downW, downH)

        val bgT = bgTex ?: return false
        val bgV = bgView ?: return false
        val pingV = pingView ?: return false
        val pongV = pongView ?: return false
        val hUbo = blurHBuffer ?: return false
        val vUbo = blurVBuffer ?: return false
        val gPipe = gaussianPipeline ?: return false

        val radius = UiConfig.blurRadius.coerceIn(4, 24).toFloat()
        val linearSampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)
        val encoder = device.createCommandEncoder()

        encoder.copyTextureToTexture(srcTex, bgT, 0, 0, 0, 0, 0, fullW, fullH)

        hUbo.map(false, true).use { view ->
            BlurUniforms.writeBlurUbo(
                view.data(),
                1f,
                0f,
                1f / fullW.toFloat(),
                1f / fullH.toFloat(),
                radius
            )
        }
        vUbo.map(false, true).use { view ->
            BlurUniforms.writeBlurUbo(
                view.data(),
                0f,
                1f,
                1f / downW.toFloat(),
                1f / downH.toFloat(),
                radius / downscale.toFloat()
            )
        }

        runPass(encoder, "Argon Blur H", pingV, gPipe) { pass ->
            pass.setUniform("ArgonBlur", hUbo)
            bindTex(pass, "BlurSource", bgV, linearSampler)
            pass.draw(3, 1, 0, 0)
        }

        runPass(encoder, "Argon Blur V", pongV, gPipe) { pass ->
            pass.setUniform("ArgonBlur", vUbo)
            bindTex(pass, "BlurSource", pingV, linearSampler)
            pass.draw(3, 1, 0, 0)
        }

        val scale = mc.window.guiScale.toFloat()
        val pX = if (panelBoundsValid) activePanelX else 0f
        val pY = if (panelBoundsValid) activePanelY else 0f
        val pW = if (panelBoundsValid) activePanelW else fullW.toFloat()
        val pH = if (panelBoundsValid) activePanelH else fullH.toFloat()
        val cR = if (panelBoundsValid) activeCornerRadius else 2f * scale

        if (mode == "liquid_glass") {
            val gBuf = glassBuffer ?: return false
            val pipe = glassPipeline ?: return false
            val bevelZ = min(max(min(pW, pH) * 0.22f, 4f * scale), 18f * scale)
            gBuf.map(false, true).use { view ->
                BlurUniforms.writeGlassUbo(
                    view.data(),
                    fullW.toFloat(),
                    fullH.toFloat(),
                    pX,
                    pY,
                    pW,
                    pH,
                    cR,
                    bevelZ,
                    1.3f,
                    0.02f,
                    0.2f,
                    0.45f,
                    0.35f,
                    0.015f,
                    1.0f,
                    0.08f,
                    0.18f,
                    -0.22f,
                    0.2f,
                    8f * scale,
                    3f * scale,
                    DIM_ALPHA
                )
            }
            runPass(encoder, "Argon Liquid Glass", targetView, pipe) { pass ->
                pass.setUniform("ArgonGlass", gBuf)
                bindTex(pass, "BgTexture", bgV, linearSampler)
                bindTex(pass, "GlassBlurTexture", pongV, linearSampler)
                pass.draw(3, 1, 0, 0)
            }
        } else {
            val eBuf = effectBuffer ?: return false
            val pipe = roundedPipeline ?: return false
            eBuf.map(false, true).use { view ->
                BlurUniforms.writeEffectUbo(
                    view.data(),
                    fullW.toFloat(),
                    fullH.toFloat(),
                    pX,
                    pY,
                    pW,
                    pH,
                    cR,
                    1.0f,
                    DIM_ALPHA,
                    false
                )
            }
            runPass(encoder, "Argon Gaussian Blur", targetView, pipe) { pass ->
                pass.setUniform("ArgonEffect", eBuf)
                bindTex(pass, "BlurTexture", pongV, linearSampler)
                pass.draw(3, 1, 0, 0)
            }
        }

        return true
    }

    private fun computeDownscale(w: Int, h: Int): Int {
        val pixels = w.toLong() * h.toLong()
        return when {
            pixels >= 7_000_000L -> 4
            pixels >= 2_000_000L -> 3
            else -> 2
        }
    }

    private fun ensurePipelines() {
        if (gaussianPipeline != null && roundedPipeline != null && glassPipeline != null) {
            return
        }

        //? if >=26.3 {
        val blurLayout = BindGroupLayout.builder()
            .withUniform("ArgonBlur", UniformType.UNIFORM_BUFFER)
            .withUniform("BlurSource", UniformType.COMBINED_IMAGE_SAMPLER)
            .build()
        val effectLayout = BindGroupLayout.builder()
            .withUniform("ArgonEffect", UniformType.UNIFORM_BUFFER)
            .withUniform("BlurTexture", UniformType.COMBINED_IMAGE_SAMPLER)
            .build()
        val glassLayout = BindGroupLayout.builder()
            .withUniform("ArgonGlass", UniformType.UNIFORM_BUFFER)
            .withUniform("BgTexture", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("GlassBlurTexture", UniformType.COMBINED_IMAGE_SAMPLER)
            .build()
        //?} else {
        /*val blurLayout = BindGroupLayout.builder()
            .withUniform("ArgonBlur", UniformType.UNIFORM_BUFFER)
            .withSampler("BlurSource")
            .build()
        val effectLayout = BindGroupLayout.builder()
            .withUniform("ArgonEffect", UniformType.UNIFORM_BUFFER)
            .withSampler("BlurTexture")
            .build()
        val glassLayout = BindGroupLayout.builder()
            .withUniform("ArgonGlass", UniformType.UNIFORM_BUFFER)
            .withSampler("BgTexture")
            .withSampler("GlassBlurTexture")
            .build()
        *///?}

        gaussianPipeline = RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath("argon", "pipeline/blur_gaussian"))
            .withVertexShader(FULLSCREEN_VSH)
            .withFragmentShader(GAUSSIAN_FSH)
            .withBindGroupLayout(blurLayout)
            .withColorTargetState(ColorTargetState.DEFAULT)
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .build()

        roundedPipeline = RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath("argon", "pipeline/blur_rounded"))
            .withVertexShader(FULLSCREEN_VSH)
            .withFragmentShader(ROUNDED_FSH)
            .withBindGroupLayout(effectLayout)
            .withColorTargetState(ColorTargetState.DEFAULT)
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .build()

        glassPipeline = RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath("argon", "pipeline/blur_glass"))
            .withVertexShader(FULLSCREEN_VSH)
            .withFragmentShader(GLASS_FSH)
            .withBindGroupLayout(glassLayout)
            .withColorTargetState(ColorTargetState.DEFAULT)
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .build()
    }

    private fun ensureBuffers(device: GpuDevice) {
        if (blurHBuffer == null) {
            blurHBuffer = device.createBuffer({ "Argon Blur H UBO" }, UBO_USAGE, BlurUniforms.BLUR_UBO_SIZE.toLong())
        }
        if (blurVBuffer == null) {
            blurVBuffer = device.createBuffer({ "Argon Blur V UBO" }, UBO_USAGE, BlurUniforms.BLUR_UBO_SIZE.toLong())
        }
        if (effectBuffer == null) {
            effectBuffer = device.createBuffer({ "Argon Effect UBO" }, UBO_USAGE, BlurUniforms.EFFECT_UBO_SIZE.toLong())
        }
        if (glassBuffer == null) {
            glassBuffer = device.createBuffer({ "Argon Glass UBO" }, UBO_USAGE, BlurUniforms.GLASS_UBO_SIZE.toLong())
        }
    }

    private fun ensureTextures(device: GpuDevice, fullW: Int, fullH: Int, downW: Int, downH: Int) {
        if (allocFullW != fullW || allocFullH != fullH || bgTex == null) {
            bgView?.close()
            bgTex?.close()
            val tex = device.createTexture({ "Argon Blur Bg" }, TEX_USAGE, GpuFormat.RGBA8_UNORM, fullW, fullH, 1, 1)
            bgTex = tex
            bgView = device.createTextureView(tex)
            allocFullW = fullW
            allocFullH = fullH
        }
        if (allocDownW != downW || allocDownH != downH || pingTex == null || pongTex == null) {
            pingView?.close()
            pingTex?.close()
            pongView?.close()
            pongTex?.close()
            val p1 = device.createTexture({ "Argon Blur Ping" }, TEX_USAGE, GpuFormat.RGBA8_UNORM, downW, downH, 1, 1)
            val p2 = device.createTexture({ "Argon Blur Pong" }, TEX_USAGE, GpuFormat.RGBA8_UNORM, downW, downH, 1, 1)
            pingTex = p1
            pingView = device.createTextureView(p1)
            pongTex = p2
            pongView = device.createTextureView(p2)
            allocDownW = downW
            allocDownH = downH
        }
    }

    private inline fun runPass(
        encoder: CommandEncoder,
        label: String,
        colorView: GpuTextureView,
        pipeline: RenderPipeline,
        draw: (RenderPass) -> Unit
    ) {
        //? if >=26.4 {
        val pass = encoder.createRenderPass({ label }, RenderPassLayouts.COLOR_ONLY, colorView)
        pass.use {
            it.setPipeline(RenderSystem.getCompiledPipeline(pipeline, it.activeSubpass()))
            draw(it)
        }
        //?} else if >=26.3 {
        /*val pass = encoder.createRenderPass({ label }, colorView, Optional.empty(), null, OptionalDouble.empty())
        pass.use {
            it.setPipeline(RenderSystem.getCompiledPipeline(pipeline))
            draw(it)
        }
        *///?} else {
        /*val pass = encoder.createRenderPass({ label }, colorView, Optional.empty(), null, OptionalDouble.empty())
        pass.use {
            it.setPipeline(pipeline)
            draw(it)
        }
        *///?}
    }

    //? if >=26.3 {
    private fun bindTex(
        pass: RenderPass,
        name: String,
        view: GpuTextureView,
        sampler: com.mojang.renderpearl.api.textures.GpuSampler
    ) {
        pass.setUniform(name, view, sampler)
    }
    //?} else {
    /*private fun bindTex(
        pass: RenderPass,
        name: String,
        view: GpuTextureView,
        sampler: com.mojang.blaze3d.textures.GpuSampler
    ) {
        pass.bindTexture(name, view, sampler)
    }
    *///?}

    fun invalidate() {
        closeTextures()
        gaussianPipeline = null
        roundedPipeline = null
        glassPipeline = null
    }

    private fun closeTextures() {
        bgView?.close()
        bgTex?.close()
        pingView?.close()
        pingTex?.close()
        pongView?.close()
        pongTex?.close()
        bgView = null
        bgTex = null
        pingView = null
        pingTex = null
        pongView = null
        pongTex = null
        allocFullW = 0
        allocFullH = 0
        allocDownW = 0
        allocDownH = 0
    }

    fun close() {
        closeTextures()
        blurHBuffer?.close()
        blurVBuffer?.close()
        effectBuffer?.close()
        glassBuffer?.close()
        blurHBuffer = null
        blurVBuffer = null
        effectBuffer = null
        glassBuffer = null
        panelBoundsValid = false
    }
}
