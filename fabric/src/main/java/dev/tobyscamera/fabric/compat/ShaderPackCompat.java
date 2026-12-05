package dev.tobyscamera.fabric.compat;

import java.util.List;
import java.util.Locale;

/**
 * A shader pack that ships an implementation of the Toby's Camera real-camera
 * contract. The contract itself is defined in docs/real-camera-shader-contract.md;
 * the catalog only records which known packs speak it so a missing meter can be
 * reported as "this pack is outdated" rather than "this pack is unrelated".
 */
public record ShaderPackCompat(String id, List<String> packNameFragments) {
    public ShaderPackCompat {
        packNameFragments = List.copyOf(packNameFragments);
    }

    public boolean matches(String packName) {
        if (packName == null || packName.isBlank()) return false;
        String normalized = packName.toLowerCase(Locale.ROOT);
        for (String fragment : packNameFragments) {
            if (normalized.contains(fragment)) return true;
        }
        return false;
    }
}
