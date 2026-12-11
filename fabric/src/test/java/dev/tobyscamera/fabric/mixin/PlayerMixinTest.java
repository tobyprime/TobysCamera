package dev.tobyscamera.fabric.mixin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import dev.tobyscamera.fabric.CameraRuntimeState;
import dev.tobyscamera.fabric.viewfinder.CaptureService;
import dev.tobyscamera.fabric.viewfinder.ViewfinderSession;
import java.lang.reflect.Method;
import net.minecraft.client.Minecraft;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import sun.misc.Unsafe;

class PlayerMixinTest {
    private static Object originalMinecraftInstance;

    @BeforeAll
    static void initializeMinecraftSingleton() throws ReflectiveOperationException {
        var instance = Minecraft.class.getDeclaredField("instance");
        instance.setAccessible(true);
        originalMinecraftInstance = instance.get(null);
        instance.set(null, unsafe().allocateInstance(Minecraft.class));
    }

    @AfterAll
    static void restoreMinecraftSingleton() throws ReflectiveOperationException {
        var instance = Minecraft.class.getDeclaredField("instance");
        instance.setAccessible(true);
        instance.set(null, originalMinecraftInstance);
    }

    @AfterEach
    void unbind() { CameraRuntimeState.bind(null, null); }

    @Test
    void preservesTheFovModifierWhileTheViewfinderIsClosed() throws ReflectiveOperationException {
        CameraRuntimeState.bind(new ViewfinderSession(), new CaptureService());

        CallbackInfoReturnable<Float> callback = invoke(1.1f);

        assertFalse(callback.isCancelled());
        assertEquals(1.1f, callback.getReturnValueF());
    }

    @Test
    void neverZoomsPlayersOtherThanTheLocalOne() throws ReflectiveOperationException {
        ViewfinderSession session = new ViewfinderSession();
        session.setZoom(4.0f);
        session.open();
        CameraRuntimeState.bind(session, new CaptureService());

        CallbackInfoReturnable<Float> callback = invoke(1.0f);

        assertFalse(callback.isCancelled());
        assertEquals(1.0f, callback.getReturnValueF());
    }

    private static CallbackInfoReturnable<Float> invoke(float modifier) throws ReflectiveOperationException {
        CallbackInfoReturnable<Float> callback = new CallbackInfoReturnable<>("getFieldOfViewModifier", true, modifier);
        Method method = PlayerMixin.class.getDeclaredMethod("tobyscamera$applyViewfinderZoom", boolean.class, float.class, CallbackInfoReturnable.class);
        method.setAccessible(true);
        method.invoke(new PlayerMixin() { }, true, 1.0f, callback);
        return callback;
    }

    private static Unsafe unsafe() throws ReflectiveOperationException {
        var field = Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        return (Unsafe) field.get(null);
    }
}
