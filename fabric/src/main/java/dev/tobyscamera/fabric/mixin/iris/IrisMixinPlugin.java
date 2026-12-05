package dev.tobyscamera.fabric.mixin.iris;

import java.util.List;
import java.util.Set;
import dev.tobyscamera.fabric.compat.IrisBridgeState;
import net.fabricmc.loader.api.FabricLoader;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Loads the Iris bridge mixins only when Iris is installed. */
public final class IrisMixinPlugin implements IMixinConfigPlugin {
    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return FabricLoader.getInstance().isModLoaded("iris");
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, org.objectweb.asm.tree.ClassNode targetClass, String mixinClassName,
                         IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, org.objectweb.asm.tree.ClassNode targetClass, String mixinClassName,
                          IMixinInfo mixinInfo) {
        if (mixinClassName.endsWith("IrisGuiCaptureMixin")) {
            IrisBridgeState.guiCaptureApplied = true;
        } else if (mixinClassName.endsWith("IrisHandMixin")) {
            IrisBridgeState.handMixinApplied = true;
        }
    }
}
