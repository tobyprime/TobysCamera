package dev.tobyscamera.fabric.camera;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.component.CustomData;
import org.junit.jupiter.api.Test;

class HeldCameraCheckerTest {
    @Test
    void repeatedChecksOfAnUnchangedStackDoNotCopyTheTag() {
        CustomData camera = camera(4, 10, false);
        HeldCameraChecker.CameraInfo first = HeldCameraChecker.info(camera);
        long parses = HeldCameraChecker.parseCount();

        for (int frame = 0; frame < 1_000; frame++) assertSame(first, HeldCameraChecker.info(camera));

        assertEquals(parses, HeldCameraChecker.parseCount());
    }

    @Test
    void mainHandAndOffhandStayCachedWhenQueriedAlternately() {
        CustomData mainHand = camera(4, 16, false);
        CustomData offhand = camera(2, 0, true);
        HeldCameraChecker.info(mainHand);
        HeldCameraChecker.info(offhand);
        long parses = HeldCameraChecker.parseCount();

        for (int tick = 0; tick < 100; tick++) {
            HeldCameraChecker.info(mainHand);
            HeldCameraChecker.info(offhand);
        }

        assertEquals(parses, HeldCameraChecker.parseCount());
    }

    @Test
    void aChangedComponentIsParsedAgain() {
        HeldCameraChecker.CameraInfo before = HeldCameraChecker.info(camera(4, 16, false));
        HeldCameraChecker.CameraInfo after = HeldCameraChecker.info(camera(4, 3, false));

        assertEquals(4, before.maximumGridSize());
        assertEquals(1, after.maximumGridSize());
        assertEquals(3, after.remainingFilm());
    }

    @Test
    void readsFilmAndGridLimitsLikeTheServerPlugin() {
        assertEquals(3, HeldCameraChecker.info(camera(6, 9, false)).maximumGridSize());
        assertEquals(0, HeldCameraChecker.info(camera(6, 0, false)).maximumGridSize());
        assertEquals(6, HeldCameraChecker.info(camera(6, 0, true)).maximumGridSize());
        assertEquals(-1, HeldCameraChecker.info(camera(6, 0, true)).remainingFilm());
    }

    @Test
    void singleUseMagicPhotoCamerasNeedNoFilmLikeOnTheServer() {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("tobyscamera:camera", true);
        tag.putInt("tobyscamera:max_grid_size", 4);
        tag.putBoolean("tobyscamera:magic_photo", true);
        HeldCameraChecker.CameraInfo info = HeldCameraChecker.info(CustomData.of(tag));

        assertEquals(4, info.maximumGridSize());
        assertEquals(-1, info.remainingFilm());
    }

    @Test
    void itemsWithoutTheCameraMarkerAreNotCameras() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("tobyscamera:film_remaining", 5);

        assertFalse(HeldCameraChecker.info(CustomData.of(tag)).camera());
        assertFalse(HeldCameraChecker.info((CustomData) null).camera());
        assertTrue(HeldCameraChecker.info(camera(1, 1, false)).camera());
    }

    private static CustomData camera(int maximum, int film, boolean noFilmRequired) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("tobyscamera:camera", true);
        tag.putInt("tobyscamera:max_grid_size", maximum);
        tag.putInt("tobyscamera:film_remaining", film);
        if (noFilmRequired) tag.putBoolean("tobyscamera:no_film_required", true);
        return CustomData.of(tag);
    }
}
