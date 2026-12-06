package org.fogofwarlabs.sc4j.screnhanced.graphics;

import org.fogofwarlabs.sc4j.base.binary.LittleEndianUtils;
import org.fogofwarlabs.sc4j.base.exception.Exceptions;
import org.fogofwarlabs.sc4j.engine.state.snapshot.SnapshotContributor;
import org.fogofwarlabs.sc4j.engine.state.snapshot.StateSnapshotReader;
import org.fogofwarlabs.sc4j.engine.state.snapshot.StateSnapshotWriter;
import org.fogofwarlabs.sc4j.scr.game.extension.ScrGamePlugin;
import org.fogofwarlabs.sc4j.scr.game.extension.ScrScreenOverlay;
import org.fogofwarlabs.sc4j.scr.game.trigger.eud.ClassicMemoryView;
import org.fogofwarlabs.sc4j.screnhanced.memory.ClassicMemory;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;

/**
 * The classic game screen of one game, as a map changes it: the pixels written to the game screen bitmap.
 * <p>
 * The game screen bitmap is the header at {@link #GAME_SCREEN} (WORD width, WORD height, DWORD pixel address) and its pixels, one palette index
 * per pixel, rows from the top; every written pixel is shown over the game screen from then on, under the console. A map script writes the same
 * pixels ({@link #fillPixels}); before the game's first EUD access the screen is the classic {@value ClassicMemory#SCREEN_WIDTH} by
 * {@value ClassicMemory#SCREEN_HEIGHT} screen.
 * <p>
 * The plugin observes the writes through the game's memory view and never changes the game. The shown pixels are its part of the game snapshot
 * ({@link #writeSnapshot}).
 */
public final class ClassicScreenGraphics implements ScrGamePlugin, SnapshotContributor {
    /**
     * The game screen bitmap header.
     */
    public static final int GAME_SCREEN = 0x6CEFF0;

    private static final int HEADER_SIZE = 8;
    private static final int HEIGHT_OFFSET = 2;
    private static final int PIXELS_OFFSET = 4;
    private static final int BYTE_SHIFT = 8;
    private static final int BYTE_MASK = 0xFF;

    private @Nullable ScrScreenOverlay overlay;
    private int pixelsBase;

    /**
     * Creates a {@link ClassicScreenGraphics} instance with no shown pixel.
     */
    public ClassicScreenGraphics() {
        this.overlay    = null;
        this.pixelsBase = 0;
    }

    /**
     * Hears that the game's EUD address space was created: observes the game screen pixels.
     *
     * @param memory the read-only view of the address space
     */
    @Override
    public void onAddressSpaceCreated(@NotNull ClassicMemoryView memory) {
        byte[] header = new byte[HEADER_SIZE];

        if (memory.read(GAME_SCREEN, header, 0, header.length) == header.length) {
            int width = LittleEndianUtils.readUnsigned16(header, 0);
            int height = LittleEndianUtils.readUnsigned16(header, HEIGHT_OFFSET);
            int pixels = LittleEndianUtils.readInt32(header, PIXELS_OFFSET);

            if (width > 0 && height > 0 && pixels != 0) {
                ScrScreenOverlay current = this.overlay;

                if (current == null || current.getWidth() != width || current.getHeight() != height) {
                    this.overlay = new ScrScreenOverlay(width, height);
                }

                this.pixelsBase = pixels;

                memory.observeWrites(pixels, width * height, this::onPixelWrite);
            }
        }
    }

    /**
     * Writes this part of the simulation state.
     * <p>
     * Writes whether the screen has an overlay, then its size and its runs of shown pixels: their number, then per run its first pixel offset and
     * its palette indices.
     *
     * @param writer the writer of the snapshot
     */
    @Override
    public void writeSnapshot(@NotNull StateSnapshotWriter writer) {
        ScrScreenOverlay current = this.overlay;

        if (!writer.writePresence(current)) {
            return;
        }

        int size = current.getWidth() * current.getHeight();
        int runs = 0;

        for (int offset = 0; offset < size; offset++) {
            if (current.isShown(offset) && (offset == 0 || !current.isShown(offset - 1))) {
                runs++;
            }
        }

        writer.writeInt(current.getWidth());
        writer.writeInt(current.getHeight());
        writer.writeInt(runs);

        int start = 0;

        while (start < size) {
            if (!current.isShown(start)) {
                start++;

                continue;
            }

            int end = start;

            while (end < size && current.isShown(end)) {
                end++;
            }

            byte[] run = new byte[end - start];

            for (int index = 0; index < run.length; index++) {
                run[index] = (byte) current.getPixel(start + index);
            }

            writer.writeInt(start);
            writer.writeBytes(run);

            start = end;
        }
    }

    /**
     * Reads this part of the simulation state back, replacing the current values. An overlay of the written size is reused, so its change count
     * grows; another size gets a new overlay.
     *
     * @param reader the reader of the snapshot
     * @throws IOException if the snapshot ends early or holds a screen size that is not positive or a run outside the screen
     */
    @Override
    public void readSnapshot(@NotNull StateSnapshotReader reader) throws IOException {
        if (!reader.readBoolean()) {
            this.overlay = null;

            return;
        }

        int width = reader.readInt();
        int height = reader.readInt();

        if (width <= 0 || height <= 0) {
            throw Exceptions.newIOException("The state snapshot holds a game screen of {0} by {1} pixels.", width, height);
        }

        ScrScreenOverlay current = this.overlay;

        if (current == null || current.getWidth() != width || current.getHeight() != height) {
            current      = new ScrScreenOverlay(width, height);
            this.overlay = current;
        } else {
            for (int offset = 0; offset < width * height; offset++) {
                current.hidePixel(offset);
            }
        }

        int runs = reader.readCount(Integer.BYTES);

        for (int index = 0; index < runs; index++) {
            int start = reader.readInt();
            byte[] run = reader.readByteArray();

            if (start < 0 || start > width * height - run.length) {
                throw Exceptions.newIOException("The state snapshot holds {0} shown pixels from offset {1}, outside the game screen.",
                                                run.length, start);
            }

            for (int offset = 0; offset < run.length; offset++) {
                current.setPixel(start + offset, run[offset] & BYTE_MASK);
            }
        }
    }

    /**
     * Finds the written game screen pixels.
     *
     * @return the overlay of the written pixels, or {@code null} before the first write
     */
    @Override
    public @Nullable ScrScreenOverlay findScreenOverlay() {
        ScrScreenOverlay current = this.overlay;

        return current == null || current.getShownCount() == 0 ? null : current;
    }

    /**
     * Shows a rectangle of pixels in one palette index, as a map script writes them; the part outside the screen is ignored.
     *
     * @param x      the screen column of the left edge
     * @param y      the screen row of the top edge
     * @param width  the width in pixels
     * @param height the height in pixels
     * @param index  the palette index
     */
    public void fillPixels(int x, int y, int width, int height, int index) {
        ScrScreenOverlay current = this.overlay;

        if (current == null) {
            current      = new ScrScreenOverlay(ClassicMemory.SCREEN_WIDTH, ClassicMemory.SCREEN_HEIGHT);
            this.overlay = current;
        }

        int left = Math.max(0, x);
        int top = Math.max(0, y);
        int right = (int) Math.min(current.getWidth(), (long) x + Math.max(0, width));
        int bottom = (int) Math.min(current.getHeight(), (long) y + Math.max(0, height));

        for (int row = top; row < bottom; row++) {
            for (int column = left; column < right; column++) {
                current.setPixel(row * current.getWidth() + column, index);
            }
        }
    }

    /**
     * Shows the four pixels of a written DWORD.
     *
     * @param address the written classic address
     * @param value   the stored DWORD
     */
    private void onPixelWrite(int address, int value) {
        ScrScreenOverlay current = this.overlay;

        if (current == null) {
            return;
        }

        int offset = address - this.pixelsBase;

        for (int index = 0; index < Integer.BYTES; index++) {
            if (offset + index < current.getWidth() * current.getHeight()) {
                current.setPixel(offset + index, value >>> index * BYTE_SHIFT & BYTE_MASK);
            }
        }
    }
}
