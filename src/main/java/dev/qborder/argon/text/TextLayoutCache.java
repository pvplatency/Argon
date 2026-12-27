package dev.qborder.argon.text;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.HashMap;
import net.minecraft.client.gui.Font;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.FormattedCharSink;

public final class TextLayoutCache {
    private static final int LIMIT = 8192;
    private static final HashMap<String, Order> ORDERS = new HashMap<>();
    private static Language language;
    private static long lastSweep;

    private TextLayoutCache() {
    }

    public static final class Order implements FormattedCharSequence {
        private final FormattedCharSequence inner;
        private long used;
        private Font.PreparedText prepared;
        private Font font;
        private float x;
        private float y;
        private int color;
        private int background;
        private int epoch;
        private int generation;
        private boolean shadow;
        private boolean includeEmpty;
        private boolean trusted;

        private Order(FormattedCharSequence inner) {
            this.inner = inner;
        }

        @Override
        public boolean accept(FormattedCharSink sink) {
            return this.inner.accept(sink);
        }
    }

    public static void nextFrame() {
        if (TextEngine.frameNanos - lastSweep > 1_000_000_000L) {
            long cutoff = lastSweep;
            ORDERS.values().removeIf(order -> order.used < cutoff);
            TextRenderCache.sweep(cutoff);
            lastSweep = TextEngine.frameNanos;
        }
    }

    public static void clear() {
        ORDERS.clear();
        TextRenderCache.forget();
    }

    public static FormattedCharSequence visualOrder(String text, Language current, FormattedText formatted, Operation<FormattedCharSequence> original) {
        if (current != language) {
            language = current;
            ORDERS.clear();
        }
        Order order = ORDERS.get(text);
        if (order == null) {
            order = new Order(original.call(current, formatted));
            if (ORDERS.size() < LIMIT) {
                ORDERS.put(text, order);
            }
        }
        order.used = TextEngine.frameNanos;
        return order;
    }

    public static Font.PreparedText prepare(
        Font font,
        FormattedCharSequence text,
        float x,
        float y,
        int color,
        boolean shadow,
        boolean includeEmpty,
        int background,
        Operation<Font.PreparedText> original
    ) {
        Font.PreparedText prepared = text instanceof Order order
            ? prepareOrder(font, order, x, y, color, shadow, includeEmpty, background, original)
            : original.call(font, text, x, y, color, shadow, includeEmpty, background);
        if (TextEngine.enabled) {
            TextRenderCache.place(prepared, font, text, x, y, color, shadow, includeEmpty, background);
        }
        return prepared;
    }

    private static Font.PreparedText prepareOrder(
        Font font,
        Order order,
        float x,
        float y,
        int color,
        boolean shadow,
        boolean includeEmpty,
        int background,
        Operation<Font.PreparedText> original
    ) {
        int generation = TextCompat.polydiumGeneration();
        boolean same = order.prepared != null
            && order.font == font
            && order.x == x
            && order.y == y
            && order.color == color
            && order.background == background
            && order.shadow == shadow
            && order.includeEmpty == includeEmpty
            && order.epoch == TextEngine.epoch
            && order.generation == generation;
        if (same && order.trusted) {
            return order.prepared;
        }
        Font.PreparedText prepared = original.call(font, order.inner, x, y, color, shadow, includeEmpty, background);
        order.trusted = same && prepared == order.prepared;
        order.prepared = prepared;
        order.font = font;
        order.x = x;
        order.y = y;
        order.color = color;
        order.background = background;
        order.shadow = shadow;
        order.includeEmpty = includeEmpty;
        order.epoch = TextEngine.epoch;
        order.generation = generation;
        return prepared;
    }
}
