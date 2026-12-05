# Single-Copy Photo Prints Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Require newly captured photo negatives to be copied before use, and make each copied bag or map impossible to copy again while preserving legacy items.

**Architecture:** `PhotoBagFactory` owns the visible negative lore and the sole `tobyscamera:photo_copy` custom-data marker. `CameraMapCopyMetadataListener` adds that marker to every accepted copy and rejects marked sources. `PhotoBagPlacementListener` blocks negative conversions and propagates the marker to derived maps and reconstructed bags.

**Tech Stack:** Java 21, Paper/Folia API, Minecraft item custom data, Adventure components, JUnit 5, Mockito, Gradle.

---

## File structure

- `folia/src/main/java/dev/tobyscamera/folia/bag/PhotoBagFactory.java` — negative presentation, one-copy key, and tag/lore helpers.
- `folia/src/main/java/dev/tobyscamera/folia/map/CameraMapCopyMetadataListener.java` — rejects copied sources and tags new outputs.
- `folia/src/main/java/dev/tobyscamera/folia/bag/PhotoBagPlacementListener.java` — blocks negative unpack/placement and propagates copy state through map conversion and recovery.
- `folia/src/test/java/dev/tobyscamera/folia/bag/PhotoBagFactoryTest.java` — unit coverage for visible negative presentation and the one tag.
- `folia/src/test/java/dev/tobyscamera/folia/map/CameraMapCopyMetadataListenerTest.java` — focused tests for copy eligibility and output marking.
- `folia/src/test/java/dev/tobyscamera/folia/bag/PhotoBagPlacementListenerTest.java` — conversion rules and copy-state propagation tests.

### Task 1: Define negative and copied-item item semantics

**Files:**
- Modify: `folia/src/test/java/dev/tobyscamera/folia/bag/PhotoBagFactoryTest.java`
- Modify: `folia/src/main/java/dev/tobyscamera/folia/bag/PhotoBagFactory.java`

- [ ] **Step 1: Write failing item-state tests**

Add tests that build a normal bag from `PhotoBagData` and assert the following API:

```java
@Test
void createsNewCaptureAsNegativeWithoutCopyTag() {
    ItemStack negative = PhotoBagFactory.createNegative(data());

    assertTrue(PhotoBagFactory.isNegative(negative));
    assertFalse(PhotoBagFactory.isCopy(negative));
    assertTrue(lore(negative).contains("底片"));
}

@Test
void turnsNegativeIntoTaggedPrintableCopy() {
    ItemStack copy = PhotoBagFactory.copyForPrint(PhotoBagFactory.createNegative(data()));

    assertFalse(PhotoBagFactory.isNegative(copy));
    assertTrue(PhotoBagFactory.isCopy(copy));
    assertFalse(lore(copy).contains("底片"));
}
```

- [ ] **Step 2: Run the focused test and verify it fails**

Run: `./gradlew.bat :folia:test --tests dev.tobyscamera.folia.bag.PhotoBagFactoryTest --no-daemon --console=plain`

Expected: compilation fails because the new factory API does not exist.

- [ ] **Step 3: Add the minimal factory API**

Define exactly one `NamespacedKey` with path `photo_copy`. Add `createNegative(PhotoBagData)`, `isNegative(ItemStack)`, `isCopy(ItemStack)`, `copyForPrint(ItemStack)`, and a helper that applies the copy key to a map. `createNegative` adds the literal `底片` lore component; `copyForPrint` clones the item, removes that exact lore component, and writes the copy key. No other custom-data keys are added.

- [ ] **Step 4: Re-run the focused test and verify it passes**

Run: `./gradlew.bat :folia:test --tests dev.tobyscamera.folia.bag.PhotoBagFactoryTest --no-daemon --console=plain`

Expected: `BUILD SUCCESSFUL`.

### Task 2: Deliver new captures as negatives and enforce one-copy recipes

**Files:**
- Modify: `folia/src/main/java/dev/tobyscamera/folia/map/MapPhotoService.java`
- Create: `folia/src/test/java/dev/tobyscamera/folia/map/CameraMapCopyMetadataListenerTest.java`
- Modify: `folia/src/main/java/dev/tobyscamera/folia/map/CameraMapCopyMetadataListener.java`

- [ ] **Step 1: Write failing recipe-policy tests**

Expose package-visible policy methods only if event setup cannot exercise the behavior directly. Test:

```java
@Test
void allowsUntagedCameraMapAndMarksItsCopy() {
    ItemStack source = legacyPhotoMap();

    assertTrue(CameraMapCopyMetadataListener.canCopy(source));
    assertTrue(PhotoBagFactory.isCopy(CameraMapCopyMetadataListener.copyOutput(source)));
}

@Test
void rejectsTaggedPhotoBagAndPhotoMap() {
    ItemStack bag = PhotoBagFactory.copyForPrint(PhotoBagFactory.createNegative(data()));
    ItemStack map = PhotoBagFactory.markCopy(legacyPhotoMap());

    assertFalse(CameraMapCopyMetadataListener.canCopy(bag));
    assertFalse(CameraMapCopyMetadataListener.canCopy(map));
}
```

- [ ] **Step 2: Run the focused test and verify it fails**

Run: `./gradlew.bat :folia:test --tests dev.tobyscamera.folia.map.CameraMapCopyMetadataListenerTest --no-daemon --console=plain`

Expected: compilation fails because the policy methods are absent.

- [ ] **Step 3: Implement the minimal recipe policy and delivery change**

Make both crafting and cartography preparation handlers reject any camera photo map or bag carrying the copy key. Route every accepted result through `copyOutput`, so bag outputs use `copyForPrint` and ordinary maps are cloned then marked with the copy key. Keep the existing blank-map accounting for bags. Change both `MapPhotoService.bag` factory calls to `PhotoBagFactory.createNegative(...)`; legacy reconstruction still calls the ordinary `create(...)` method.

- [ ] **Step 4: Re-run the focused test and existing copy-cost tests**

Run: `./gradlew.bat :folia:test --tests dev.tobyscamera.folia.map.CameraMapCopyMetadataListenerTest --tests dev.tobyscamera.folia.map.PhotoBagCopyCostTest --no-daemon --console=plain`

Expected: `BUILD SUCCESSFUL`.

### Task 3: Prevent negative conversion and preserve copy state through maps

**Files:**
- Create: `folia/src/test/java/dev/tobyscamera/folia/bag/PhotoBagPlacementListenerTest.java`
- Modify: `folia/src/main/java/dev/tobyscamera/folia/bag/PhotoBagPlacementListener.java`
- Modify: `folia/src/main/java/dev/tobyscamera/folia/bag/PhotoBagFactory.java`

- [ ] **Step 1: Write failing conversion tests**

Cover pure/package-visible conversion decisions:

```java
@Test
void negativeCannotBeUnpackedOrPlaced() {
    ItemStack negative = PhotoBagFactory.createNegative(data());

    assertFalse(PhotoBagPlacementListener.canUnpack(negative));
    assertFalse(PhotoBagPlacementListener.canPlace(negative));
}

@Test
void copiedBagMarksMapsAndRecoveredBag() {
    ItemStack copy = PhotoBagFactory.copyForPrint(PhotoBagFactory.createNegative(data()));

    assertTrue(PhotoBagPlacementListener.canUnpack(copy));
    assertTrue(PhotoBagFactory.isCopy(PhotoBagPlacementListener.derivedMap(copy, legacyPhotoMap())));
    assertTrue(PhotoBagFactory.isCopy(PhotoBagPlacementListener.recoveredBag(copy, data())));
}
```

- [ ] **Step 2: Run the focused test and verify it fails**

Run: `./gradlew.bat :folia:test --tests dev.tobyscamera.folia.bag.PhotoBagPlacementListenerTest --no-daemon --console=plain`

Expected: compilation fails because the conversion policy and propagation methods are absent.

- [ ] **Step 3: Implement conversion checks and propagation**

At the start of `unpack` and `onUseBagOnFrame`, return without mutation when `PhotoBagFactory.isNegative(held)` is true. When creating member maps from a copied bag, apply the copy key. Make `markPlaced` retain the key on member maps and make recovery rebuild and mark the returned bag when the placed member carries it. Keep legacy and copied-bag behavior otherwise unchanged.

- [ ] **Step 4: Re-run focused placement and factory tests**

Run: `./gradlew.bat :folia:test --tests dev.tobyscamera.folia.bag.PhotoBagPlacementListenerTest --tests dev.tobyscamera.folia.bag.PhotoBagFactoryTest --no-daemon --console=plain`

Expected: `BUILD SUCCESSFUL`.

### Task 4: Complete verification and review the diff

**Files:**
- Modify: `docs/superpowers/plans/2026-07-21-single-copy-photo-prints.md`

- [ ] **Step 1: Run the entire project test suite**

Run: `./gradlew.bat test --no-daemon --console=plain`

Expected: `BUILD SUCCESSFUL` across `common`, all Fabric targets, and `folia`.

- [ ] **Step 2: Inspect the requirement coverage and whitespace**

Run: `git diff --check; git diff -- folia/src/main/java/dev/tobyscamera/folia/bag/PhotoBagFactory.java folia/src/main/java/dev/tobyscamera/folia/map/CameraMapCopyMetadataListener.java folia/src/main/java/dev/tobyscamera/folia/bag/PhotoBagPlacementListener.java folia/src/main/java/dev/tobyscamera/folia/map/MapPhotoService.java`

Expected: no whitespace errors; the diff demonstrates the one `photo_copy` key, negative-only conversion blocks, legacy compatibility, and copy-state propagation.
