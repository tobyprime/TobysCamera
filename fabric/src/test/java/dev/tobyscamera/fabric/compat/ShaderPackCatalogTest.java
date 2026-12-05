package dev.tobyscamera.fabric.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class ShaderPackCatalogTest {
    @Test
    void recognisesEveryKnownCameraPackByFolderName() {
        assertEquals("photon", ShaderPackCatalog.find("TobysRealCamera").orElseThrow().id());
        assertEquals("photon", ShaderPackCatalog.find("Photon v1.2").orElseThrow().id());
        assertEquals("eclipse", ShaderPackCatalog.find("Eclipse-Shader").orElseThrow().id());
        assertEquals("eclipse", ShaderPackCatalog.find("ECLIPSE").orElseThrow().id());
    }

    @Test
    void unknownPacksAreNotTreatedAsExpectedCameraPacks() {
        Optional<ShaderPackCompat> match = ShaderPackCatalog.find("ComplementaryReimagined");
        assertFalse(match.isPresent());
        assertFalse(ShaderPackCatalog.find("").isPresent());
        assertFalse(ShaderPackCatalog.find(null).isPresent());
    }

    @Test
    void matchingIsCaseInsensitiveAndFragmentBased() {
        ShaderPackCompat eclipse = ShaderPackCatalog.ECLIPSE;
        assertTrue(eclipse.matches("my-eclipse-edit"));
        assertTrue(eclipse.matches("Eclipse Shader"));
        assertFalse(eclipse.matches("Bliss"));
    }
}
