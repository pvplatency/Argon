package dev.qborder.argon.pack;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import net.minecraft.client.gui.font.providers.UnihexProvider;

public final class FastUnihexReader {
    private static final byte[] HEX_DIGITS = new byte[256];

    static {
        Arrays.fill(HEX_DIGITS, (byte) -1);
        for (int i = 0; i < 16; i++) {
            HEX_DIGITS[i < 10 ? '0' + i : 'A' + i - 10] = (byte) i;
        }
    }

    private FastUnihexReader() {
    }

    public static void read(InputStream input, UnihexProvider.ReaderOutput output) throws IOException {
        ByteCursor cursor = new ByteCursor(input);
        byte[] buf = new byte[128];
        for (int line = 0; ; line++) {
            int len = cursor.readUntil(':', buf);
            if (len == 0 && cursor.eof) {
                return;
            }
            if (cursor.eof || len < 4 || len > 6) {
                throw new IllegalArgumentException(
                    "Invalid entry at line " + line + ": expected 4, 5 or 6 hex digits followed by a colon"
                );
            }
            int codepoint = parseHex(buf, 0, len, line);
            len = cursor.readUntil('\n', buf);
            if (len != 32 && len != 64 && len != 96 && len != 128) {
                throw new IllegalArgumentException(
                    "Invalid entry at line " + line + ": expected hex number describing (8,16,24,32) x 16 bitmap, followed by a new line"
                );
            }
            int digits = len / 16;
            UnihexProvider.LineData data;
            if (digits == 2) {
                byte[] rows = new byte[16];
                for (int r = 0; r < 16; r++) {
                    rows[r] = (byte) parseHex(buf, r * digits, digits, line);
                }
                data = new NarrowGlyph(rows);
            } else if (digits == 4) {
                short[] rows = new short[16];
                for (int r = 0; r < 16; r++) {
                    rows[r] = (short) parseHex(buf, r * digits, digits, line);
                }
                data = new MediumGlyph(rows);
            } else {
                int[] rows = new int[16];
                int shift = 32 - digits * 4;
                for (int r = 0; r < 16; r++) {
                    rows[r] = parseHex(buf, r * digits, digits, line) << shift;
                }
                data = new WideGlyph(rows, digits * 4);
            }
            output.accept(codepoint, data);
        }
    }

    private static int parseHex(byte[] buf, int off, int len, int line) {
        int val = 0;
        for (int i = off; i < off + len; i++) {
            int digit = HEX_DIGITS[buf[i] & 0xFF];
            if (digit < 0) {
                throw new IllegalArgumentException(
                    "Invalid entry at line " + line + ": expected hex digit, got " + (char) buf[i]
                );
            }
            val = (val << 4) | digit;
        }
        return val;
    }

    private record NarrowGlyph(byte[] rows) implements UnihexProvider.LineData {
        @Override
        public int line(int index) {
            return this.rows[index] << 24;
        }

        @Override
        public int bitWidth() {
            return 8;
        }
    }

    private record MediumGlyph(short[] rows) implements UnihexProvider.LineData {
        @Override
        public int line(int index) {
            return this.rows[index] << 16;
        }

        @Override
        public int bitWidth() {
            return 16;
        }
    }

    private record WideGlyph(int[] rows, int bitWidth) implements UnihexProvider.LineData {
        @Override
        public int line(int index) {
            return this.rows[index];
        }
    }

    private static final class ByteCursor {
        private final InputStream in;
        private final byte[] buf = new byte[8192];
        private int pos;
        private int limit;
        private boolean eof;

        private ByteCursor(InputStream in) {
            this.in = in;
        }

        private int next() throws IOException {
            if (this.pos == this.limit) {
                this.limit = this.in.read(this.buf);
                this.pos = 0;
                if (this.limit < 0) {
                    this.limit = 0;
                    return -1;
                }
            }
            return this.buf[this.pos++] & 0xFF;
        }

        private int readUntil(int delim, byte[] out) throws IOException {
            int count = 0;
            for (int b; (b = next()) >= 0; ) {
                if (b == delim) {
                    return count;
                }
                if (count < out.length) {
                    out[count] = (byte) b;
                }
                count++;
            }
            this.eof = true;
            return count;
        }
    }
}
