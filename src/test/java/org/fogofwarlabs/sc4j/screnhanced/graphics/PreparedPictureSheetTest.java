package org.fogofwarlabs.sc4j.screnhanced.graphics;

import org.fogofwarlabs.sc4j.base.work.WorkLane;
import org.fogofwarlabs.sc4j.engine.resource.graphics.Picture;
import org.fogofwarlabs.sc4j.engine.resource.graphics.PixelStorage;
import org.fogofwarlabs.sc4j.engine.resource.graphics.SpriteSheet;
import org.fogofwarlabs.sc4j.scr.core.test.TestWorkUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.time.Duration;

/**
 * Checks that {@link PreparedPictureSheet} converts the frames of a picture sheet once and gives no sprite sheet for frames it cannot convert.
 */
final class PreparedPictureSheetTest {
    private static final int SIDE = 4;
    private static final @NotNull Duration TIMEOUT = Duration.ofSeconds(10);

    /**
     * Creates the source of one frame of a sheet of one frame.
     */
    private static @NotNull PreparedPictureSheet createSource(int frame) {
        Picture picture = new Picture(PixelStorage.ofRgba(SIDE, SIDE, new int[SIDE * SIDE]));
        SheetLayout layout = SheetLayout.create(SIDE, SIDE, SIDE, SIDE, 1, 1, 1, SheetLayout.NO_ANCHOR, SheetLayout.NO_ANCHOR);
        PictureSheet sheet = PictureSheet.create("square.png", picture, layout, null, null, null);
        WorkLane worker = EmbeddedAnim.createParser(TestWorkUtils.getScope());

        return new PreparedPictureSheet(sheet, new int[]{frame}, false, worker);
    }

    /**
     * Starts the conversion of a source and waits for its end.
     */
    private static @Nullable SpriteSheet awaitSheet(@NotNull PreparedPictureSheet source) {
        return Assertions.assertTimeoutPreemptively(TIMEOUT, () -> {
            SpriteSheet sheet = source.findSheet();

            while (source.isPreparing()) {
                Thread.onSpinWait();
                sheet = source.findSheet();
            }

            return sheet;
        });
    }


    @Test
    void find_sheet_should_convert_the_frames_once() {
        PreparedPictureSheet source = createSource(0);
        SpriteSheet sheet = awaitSheet(source);

        Assertions.assertNotNull(sheet);
        Assertions.assertSame(sheet, source.findSheet());
        Assertions.assertFalse(source.isPreparing());
    }

    @Test
    void find_sheet_should_give_the_sheet_of_the_other_scale_when_the_frames_cannot_be_converted() {
        PreparedPictureSheet failed = createSource(1);
        PreparedPictureSheet other = createSource(0);
        SpriteSheet sheet = awaitSheet(other);

        Assertions.assertNull(awaitSheet(failed));
        Assertions.assertNull(failed.findSheet());
        Assertions.assertFalse(failed.isPreparing(), "the conversion is not started again");
        Assertions.assertSame(sheet, PreparedSheet.findSheet(EmbeddedAnim.HD_SCALE, failed, other));
    }
}
