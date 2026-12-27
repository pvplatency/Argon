package dev.qborder.argon.text;

//? if >=26.3 {
import com.mojang.renderpearl.api.pipeline.ShaderType;
//?}
import dev.qborder.argon.ArgonClient;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
//? if >=26.4 {
import net.minecraft.client.gui.GuiPipeline;
//?} else {
/*import net.minecraft.client.renderer.RenderPipelines;
*///?}
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

public final class TextEngine {
    public static final Pattern INCLUDE = Pattern.compile("#\\s*(?:moj_import|include)\\s*[<\"]([^>\"]+)[>\"]");

    public static volatile boolean enabled = true;
    public static volatile boolean stringQuads = true;
    public static volatile boolean bakedVariants = true;
    public static volatile boolean bakeTextColors = true;

    public static long frameNanos;
    public static long frameTime = 16_666_667L;
    public static int frames;
    public static int epoch;

    private static boolean vanillaTextShaders = true;
    private static boolean sciophobiaDefault = true;
    private static boolean initialized;
    private static int ticks;

    private TextEngine() {
    }

    public static void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        TextConfig.load();
        sciophobiaDefault = TextCompat.sciophobiaIsDefault();
        syncState();
        if (!enabled) {
            ArgonClient.LOG.info("[Argon] text optimization disabled");
        }
        ClientTickEvents.END_CLIENT_TICK.register(TextEngine::onClientTick);
    }

    private static void onClientTick(Minecraft minecraft) {
        if (minecraft.gui.overlay() != null) {
            return;
        }
        GlyphCache.tick();
        if (++ticks % 20 == 0) {
            sciophobiaDefault = TextCompat.sciophobiaIsDefault();
        }
        boolean prevEnabled = enabled;
        if (syncState()) {
            if (prevEnabled != enabled) {
                ArgonClient.LOG.info("[Argon] text optimization {}", enabled ? "enabled" : "disabled");
            }
            minecraft.updateFontOptions();
        }
    }

    public static List<Identifier> textShaderFiles() {
        //? if >=26.4 {
        Identifier vertex = GuiPipeline.TEXT.pipeline().getShaders().get(ShaderType.VERTEX);
        Identifier fragment = GuiPipeline.TEXT.pipeline().getShaders().get(ShaderType.FRAGMENT);
        //?} else if >=26.3 {
        /*Identifier vertex = RenderPipelines.TEXT.getShaders().get(ShaderType.VERTEX);
        Identifier fragment = RenderPipelines.TEXT.getShaders().get(ShaderType.FRAGMENT);
        *///?} else {
        /*Identifier vertex = RenderPipelines.TEXT.getVertexShader();
        Identifier fragment = RenderPipelines.TEXT.getFragmentShader();
        *///?}
        return List.of(
            vertex.withPath(path -> "shaders/" + path + ".vsh"),
            fragment.withPath(path -> "shaders/" + path + ".fsh")
        );
    }

    public static void checkTextShaders(ResourceManager resources) {
        vanillaTextShaders = textShaderFiles().stream().allMatch(file -> fromVanilla(resources, file));
        bakeTextColors = bakedVariants && sciophobiaDefault && vanillaTextShaders;
    }

    private static boolean fromVanilla(ResourceManager resources, Identifier file) {
        Resource resource = resources.getResource(file).orElse(null);
        if (resource == null) {
            return true;
        }
        if (!"vanilla".equals(resource.sourcePackId())) {
            return false;
        }
        try (InputStream in = resource.open()) {
            Matcher include = INCLUDE.matcher(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            while (include.find()) {
                Identifier id = Identifier.tryParse(include.group(1));
                if (id != null && !fromVanilla(resources, id.withPrefix("shaders/include/"))) {
                    return false;
                }
            }
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    public static void nextFrame() {
        frames++;
        long now = System.nanoTime();
        if (frameNanos != 0L) {
            frameTime += (now - frameNanos - frameTime) / 16L;
        }
        frameNanos = now;
        TextLayoutCache.nextFrame();
    }

    private static boolean syncState() {
        boolean on = TextConfig.enabled;
        boolean quads = on && TextConfig.stringQuads;
        boolean variants = on && TextConfig.bakedVariants;
        boolean colors = variants && sciophobiaDefault && vanillaTextShaders;
        if (on == enabled && quads == stringQuads && variants == bakedVariants && colors == bakeTextColors) {
            return false;
        }
        enabled = on;
        stringQuads = quads;
        bakedVariants = variants;
        bakeTextColors = colors;
        return true;
    }
}
