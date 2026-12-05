package dev.tobyscamera.fabric.compat;

import java.util.List;
import java.util.Optional;

/**
 * Known Iris shader packs with a real-camera implementation.
 *
 * <p>Packs do not have to be listed here to work: the bridge accepts any pack
 * that writes the contract sentinel into colortex19. The catalog exists so a
 * pack that is expected to implement the contract can be told apart from an
 * unrelated pack when its meter is missing.
 */
public final class ShaderPackCatalog {
    public static final ShaderPackCompat PHOTON = new ShaderPackCompat(
            "photon",
            List.of("tobysrealcamera", "photon"));
    public static final ShaderPackCompat ECLIPSE = new ShaderPackCompat(
            "eclipse",
            List.of("eclipse"));

    private static final List<ShaderPackCompat> KNOWN = List.of(PHOTON, ECLIPSE);

    private ShaderPackCatalog() {
    }

    public static Optional<ShaderPackCompat> find(String packName) {
        for (ShaderPackCompat pack : KNOWN) {
            if (pack.matches(packName)) return Optional.of(pack);
        }
        return Optional.empty();
    }
}
