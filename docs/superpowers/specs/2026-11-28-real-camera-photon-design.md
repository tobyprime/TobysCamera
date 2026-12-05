# Real Camera Photon Design

## Status

Proposed. This document is a feasibility analysis and design specification. It does not authorize implementation by itself.

> **Implementation note (2026-11-30):** later user decisions supersede parts of this
> document: photos are written flat into `screenshots/` (no per-shot folder), camera
> parameters live only in PNG extended metadata (no JSON sidecar), RAW/EXR is deferred,
> and the post-capture preview was replaced by remaining in the viewfinder with the
> gallery available through its key. Those later decisions win over sections below.
>
> **Implementation note (2026-12-05):** the client no longer assumes the Photon-derived
> pack. Any Iris pack that implements `docs/real-camera-shader-contract.md` is accepted;
> Eclipse-Shader is the second implementation. Statements below that treat
> `TobysRealCamera` as the only pack are superseded.

## Goal

Turn "Toby's Camera" into a photographic camera simulator carried by an Iris shader pack derived from [Photon](https://github.com/sixthsurge/photon), while the Fabric client keeps ownership of the camera UI, capture flow, local file output, and upload flow.

The real-camera mode must provide:

- Real exposure controls: ISO, aperture, shutter speed, exposure compensation.
- Real optics: focal length in millimetres, focus distance, depth of field derived from thin-lens optics.
- Photographic modes: M, A, S, P, auto ISO, AE lock, metered EV display.
- Live preview through the viewfinder.
- A mode toggle. With the toggle off, the pack still provides Photon's lighting look, but no camera simulation.
- Local high-quality output: a developed PNG, a scene-linear RAW EXR with depth, and a JSON sidecar.
- The existing Minecraft map upload remains the shareable output and is unchanged at the protocol and server level.

Real-camera mode is available only when Iris is installed and the TobysRealCamera pack is the active shader pack. If another Iris pack is active, or Iris is absent, real-camera mode disables itself and the existing camera capture path remains usable.

## Feasibility Verdict

The feature set is technically feasible, but it is not a single shader file. It is a four-part project:

1. A Photon-derived Iris shader pack that implements physical camera effects and writes the buffers required for RAW and metering.
2. A mod-side bridge that injects runtime camera uniforms into Iris and reads back Iris render targets. Iris has no supported mod-to-shader uniform API, so this bridge must use a deliberately small mixin surface into Iris internals.
3. A capture path that runs after Iris's final pass, suppresses the first-person hand, waits for temporal convergence, and captures both the developed frame and the pre-tonemap HDR frame.
4. A local writer that produces a valid EXR with a depth channel, a PNG, and a JSON sidecar without blocking the render thread.

The hard constraints are:

| Constraint | Consequence |
| --- | --- |
| Iris exposes no supported API for mod-supplied uniforms or images. | The mod must mixin into Iris internals; this is the highest-maintenance part of the design and must fail closed. |
| Minecraft's main render target is RGBA8 with a depth attachment; it is not HDR. | Developed output is LDR; RAW requires a dedicated HDR target inside the pack plus a mod-side readback. |
| Iris finalization and the current TobysCamera screenshot both sit at `GameRenderer.renderLevel` TAIL on 26.3. | The capture hook must move after Iris final/color-space conversion and before GUI rendering; ordering must be verified per version. |
| Iris renders the first-person hand into its pipeline. | The mod must suppress Iris hand rendering while the viewfinder is open or while capturing. |
| Photon's license forbids distributing modified builds on monetized platforms without written permission. | Ship the modified pack from GitHub Releases only, or obtain written permission before publishing it on Modrinth/CurseForge. |
| The map output is 128x128 per tile, map-palette quantized, and capped at 512x512 by the current 4x4 grid. | Camera effects must be tuned for the palette output, while the local PNG and EXR are the high-quality artifacts. |
| Photon's current DoF is a screen-space effect driven by `DOF_FOCUS` and `DOF_INTENSITY`. | The pack must replace it with a physical circle-of-confusion model driven by runtime camera uniforms. |
| Photon exposes many features as compile-time options, not runtime uniforms. | Camera parameters are supplied as runtime uniforms; TAAU render scale and motion blur must be handled by pack profiles and capture policy. |
| OptiFine cannot run this camera pipeline. | Iris is a hard dependency for real-camera mode. The pack may still be usable on OptiFine for pure lighting, but no camera controls, metering, or RAW. |

## Confirmed Behaviour

The following decisions are settled.

- Real-camera mode is a global, persistent client setting. Default is on when the prerequisites are met; otherwise it is unavailable.
- Real-camera mode requires Iris and the TobysRealCamera pack. Selecting another pack automatically disables real-camera mode, with a visible HUD notice. Without Iris, the current camera flow continues to work without camera simulation.
- With real-camera mode off, the pack continues to render Photon lighting normally. Camera-related uniforms are neutral; no camera DoF, no RAW, no camera metering.
- Camera parameters are client-local and persisted in the existing client properties file. They are not server-authoritative and do not change the upload protocol.
- Focal length is absolute. While the viewfinder is open, the mod overrides the user's FOV setting with the vertical FOV computed from the selected focal length and a fixed full-frame 36x24 mm sensor. When the viewfinder closes, the user's FOV setting is restored.
- Aperture is f/1.4 to f/22 in 1/3 stops.
- Shutter speed is 1/8000 s to 1 s in 1/3 stops.
- ISO is 25 to 12800 in 1/3 stops.
- Focal length is 14 to 200 mm, with presets 24, 35, 50, 85, and 135 mm and 1 mm fine adjustment.
- Focus distance is 0.5 m to infinity on a logarithmic control. 1 block equals 1 metre.
- White balance is 2500 K to 12000 K in 100 K steps.
- Exposure compensation is -3 EV to +3 EV in 1/3 stops.
- Mode dial supports M, A, S, and P. M is manual; A solves shutter from the meter; S solves aperture; P selects an aperture/shutter pair from a program line. Auto ISO and AE-L are available. All automatic decisions are quantised to 1/3 stops.
- AV metering is centre-weighted and computed inside the pack. The mod reads back the pack's metered exposure and drives the EV meter and automatic modes.
- Autofocus is a hold-to-focus key, default V. While held, a client-side centre raycast finds the nearest block or entity within 256 blocks; releasing the key locks the distance. No hit means infinity. Manual focus always overrides AF.
- Depth of field is physical: thin-lens circle of confusion from focal length, f-number, focus distance, sensor height, and output resolution.
- The developed PNG contains the final composed image: camera DoF, exposure, white balance, grain, vignette, and Photon lighting. It is saved at native window resolution after the selected composition crop.
- RAW is scene-linear HDR + optical DoF + linear depth, with no exposure normalization, white balance, tonemap, grain, vignette, or shutter smear. Camera settings are recorded in JSON. This is a deliberate "digital negative" rather than a sensor RAW with black level, saturation, and photon noise.
- Every shutter writes the PNG, EXR, and JSON into a per-shot folder by default. RAW writing can be disabled globally or skipped for one shot. EXR uses ZIP compression.
- Default local path is `screenshots/tobyscamera/<timestamp>_<world>_<x>_<y>_<z>/`, containing `photo.png`, `photo.exr`, and `photo.json`.
- Photo capture waits for TAA convergence, forces the photo path to full render scale, disables camera motion blur, hides the hand and HUD, and captures after Iris final/color-space conversion.
- The old standalone `shaderpacks/TobysRealCamera` pack is superseded by this design. It is not extended further.

## Non-Goals

- No long-exposure multi-frame accumulation or motion trails in v1.
- No in-game RAW development/editing screen in v1; RAW is for external editing.
- No server-side high-resolution photo storage, no new upload packets, no server metadata for camera settings.
- No per-camera-item server-side lens or body configuration.
- No true photometric sensor simulation: no absolute lux calibration, no sensor saturation model, no photon-transfer noise in the RAW file.
- No lens distortion, chromatic aberration, or polygonal diaphragm bokeh in v1.
- No supersampling above the native window resolution and no off-screen high-resolution world re-render.
- No albedo/normal/AO G-buffer bundle in v1.
- No OptiFine camera support.
- No Modrinth/CurseForge distribution of the modified Photon pack without written permission.

## Architecture

### Components

1. **TobysRealCamera pack**: a separate GitHub fork of Photon, maintained on a camera branch. The TobysCamera repository references the released pack zip, not the Photon source tree. The pack keeps Photon's `LICENSE`, adds a `NOTICE` describing the modifications, and is published from GitHub Releases only.
2. **TobysCamera Fabric client**: owns camera state, UI, PASM solving, metering display, autofocus, capture sequencing, local file writing, map encoding, and upload.
3. **Iris bridge**: a small, optional mixin layer inside the Fabric client. It registers camera uniforms, exposes Iris render targets for readback, and suppresses Iris hand rendering. It is loaded only when Iris is present. If it fails to apply, real-camera mode is disabled and the rest of the mod continues.
4. **Iris runtime**: supplies Photon's pipeline, HDR render targets, final pass, and shader reload. Iris is a hard dependency for real-camera mode.

### Repository Shape

- Photon fork: `TobysCamera/TobysRealCamera-pack` on GitHub (name is provisional), upstream remote `sixthsurge/photon`, camera changes on a dedicated branch, releases built from that branch.
- TobysCamera main repository: no Photon source vendoring. A `docs/` pointer records the pack repository, release URL, and the patch list. The mod can detect the pack by sentinel, not by source.
- If a single repository is preferred later, vendor only `shaders/`, `LICENSE`, and a `NOTICE`; do not vendor the 20+ MB of docs and images.

### Pack/Mod Contract

All camera uniforms are supplied by the Iris bridge and read by the pack. Names are prefixed `toby_` to avoid collisions with Photon.

Downward, mod to pack, registered per frame:

| Uniform | Type | Meaning |
| --- | --- | --- |
| `toby_bridge_present` | float | 1.0 when the bridge is alive; 0.0 means the pack must fall back to its standalone defaults. |
| `toby_real_mode` | float | 1.0 when real-camera mode is enabled. |
| `toby_viewfinder_open` | float | 1.0 while the viewfinder is open. Camera effects may be gated by this value. |
| `toby_capture_active` | float | 1.0 during the capture window, including the convergence wait. |
| `toby_mode` | float | 0 = M, 1 = A, 2 = S, 3 = P. |
| `toby_aperture_fstop` | float | Selected f-number. |
| `toby_shutter_seconds` | float | Selected shutter duration. |
| `toby_iso` | float | Selected ISO. |
| `toby_focal_length_mm` | float | Selected focal length. |
| `toby_focus_distance_m` | float | Focus distance in blocks; a large sentinel (1e9) means infinity. |
| `toby_sensor_width_mm` | float | 36.0. |
| `toby_sensor_height_mm` | float | 24.0. |
| `toby_coc_limit_mm` | float | 0.03. |
| `toby_exposure_stops` | float | Camera exposure gain relative to the calibrated baseline. |
| `toby_ev_comp` | float | Exposure compensation in stops. |
| `toby_white_balance_k` | float | Selected colour temperature. |
| `toby_grain_amount` | float | ISO-derived grain intensity. |
| `toby_vignette_amount` | float | Optical vignette intensity. |
| `toby_dof_enabled` | float | 0.0 or 1.0. |
| `toby_motion_blur_amount` | float | Camera shutter cue; 0.0 during still capture. |
| `toby_dof_max_radius_px` | float | Optional clamp for blur radius. |

Rules:

- The pack must use `toby_bridge_present` to choose runtime camera values or its own defaults. Unset uniforms default to zero in GLSL, so every camera value must be guarded.
- The mod must clamp values before sending them and must send neutral values when real mode is off.
- The pack must not expose duplicate camera sliders in the Iris settings menu. Its remaining options are lighting options plus fallback camera defaults.

Upward, pack to mod, written every frame:

| Target | Format | Size | Contents |
| --- | --- | --- | --- |
| `colortex17` | RGBA16F | full resolution | RAW scene-linear colour after optical DoF; written only when `toby_capture_active` is set. |
| `colortex20` | R32F | full resolution | Linear view-space distance in blocks for RAW. |
| `colortex19` | RGBA16F | 1 x 1 | R = metered exposure in stops, G = average log luminance, B = centre depth, A = pack identity 1.0. |
| `colortex18` | RGBA16F | 64 x 1 | Optional histogram bins; reserved for the EV histogram UI, unused in v1. |

Iris supports per-target sizes through `size.buffer.colortexN` in `shaders.properties`, and supports up to 32 colour buffers. Photon uses 0-15, plus 16 under Voxy, so 17-20 are free. The 1x1 readback target doubles as the pack-presence sentinel: if Iris is in use but `colortex19.A` is not approximately 1.0, the active pack is not ours and real-camera mode disables.

### Mode and Prerequisites

- Iris not installed: real mode unavailable; existing capture path.
- Iris installed, bridge failed: real mode unavailable; existing capture path; log and show a clear message.
- Iris installed, another pack active: real mode unavailable; photos still capture that pack's final output; local PNG still works; RAW unavailable; HUD explains why.
- Iris installed, TobysRealCamera active, real mode off: pack renders Photon lighting; camera uniforms neutral; photos capture the Photon look; local PNG works; RAW unavailable.
- Iris installed, TobysRealCamera active, real mode on: live camera effects while the viewfinder is open; full camera capture; local PNG + RAW + JSON.

### Capture Sequence

The capture sequence replaces the current one-frame `CaptureService` path when Iris and the pack are active.

1. Shutter pressed. The existing server upload grant and film checks still run first.
2. Freeze the camera parameter snapshot. Set `toby_capture_active` so the pack writes RAW buffers.
3. Enter a capture convergence window of 8-16 render frames. The mod keeps the viewfinder visible, suppresses the hand, and optionally ignores movement input during this window. The window exists for TAA convergence and for RAW/developed consistency.
4. On the final frame of the window: disable camera motion blur, keep the full render scale, and capture at the end of world rendering.
5. At the hook, after Iris final and colour-space conversion but before depth clear and GUI rendering:
   - Read back `colortex17`, `colortex20`, and `colortex19` asynchronously.
   - Capture the developed frame from the main render target.
6. Clear `toby_capture_active`.
7. On the existing photo processor thread: crop, save PNG/EXR/JSON, resize to the map grid, encode the palette, open the preview, and continue the unchanged upload flow.

Hook candidates, to be verified per version:

- 26.1: `GameRenderer.render` after `renderLevel` and the optional vanilla post effect, before `clearDepthTexture` and before `GuiRenderer.render`. This is after Iris's `renderLevel` TAIL finalization.
- 26.3: the equivalent point in `GameRenderer.render`; `GameRenderer.renderLevel` TAIL is already occupied by Iris and by the current screenshot mixin, so the capture must not share that exact injection point.
- 1.21.11: after Iris's finalisation and before GUI; the current hand-relative hook must be replaced.

The hand is suppressed while the viewfinder is open, not only at the capture frame. This matches a camera viewfinder and removes the hand from both live preview and photos. Under Iris this is a bridge mixin on `HandRenderer.renderSolid` and `renderTranslucent`; without Iris the current pre-hand screenshot path already excludes the hand.

## Camera Model

### Focal Length and Field of View

Fixed full-frame sensor: 36 x 24 mm. Vertical FOV for focal length `f`:

```text
targetVfov = 2 * atan(12 / f)
```

The existing zoom path multiplies the field-of-view modifier. Convert focal length to the scalar zoom used by `getFieldOfViewModifier`:

```text
zoom = tan(radians(baseVfov) / 2) / tan(targetVfov / 2)
```

`baseVfov` is the user's FOV setting in degrees. The viewfinder zoom path remains the vanilla/Iris/Voxy-compatible scalar path already used by the mod; no projection matrix hacks are needed. The smooth zoom transition already present in `Camera.tickFov` is retained. The maximum zoom must be raised from the current 4x to at least 12x so that 200 mm at a default 70 degree FOV is reachable. When the viewfinder closes, the base FOV resumes.

The composition crop happens after the effect. Focal length determines the full-frame vertical framing; the crop selects the output aspect ratio. This is consistent with a camera whose sensor is the screen and whose output is cropped.

### Exposure

Baseline: f/5.6, 1/125 s, ISO 100 = 0 stops, matching the old standalone pack's neutral baseline.

```text
exposureStops = log2((shutterSeconds * (iso / 100.0)) / (aperture * aperture))
             - log2((1.0 / 125.0) / (5.6 * 5.6))
```

The pack applies `2^exposureStops` to scene-linear colour before its tonemap, and does not apply Photon's own manual or automatic exposure while real-camera mode is active. The exact insertion point must preserve Photon's existing exposure normalisation so that the default camera settings look like the neutral Photon image.

The metered value returned by the pack is a scene exposure in the same stop space. The mod displays deviation:

```text
deviationStops = meteredStops - exposureStops + evComp
```

The EV meter shows -3 to +3 stops in 1/3 stop increments.

### PASM

- M: aperture, shutter, and optionally ISO are manual. Auto ISO may still run. AE-L freezes the meter.
- A: aperture is manual; shutter is solved from the metered target.
- S: shutter is manual; aperture is solved from the metered target.
- P: a program line chooses an aperture/shutter pair for the metered target; ISO is manual or auto.
- Auto ISO: solve ISO within 25-12800 in 1/3 stops.
- Auto decisions are quantised to the same 1/3-stop ladders as the manual controls.
- Auto controls are shown but not directly editable; EV compensation and relative program shifts adjust them.
- AE-L freezes the meter and the auto parameter values until released.

The mod owns all mode logic. The pack only reports metered exposure and centre depth.

### Metering

Photon already computes an auto-exposure histogram and an exposure scalar. The fork reuses that data and exposes a consistent stop-space measurement through `colortex19`:

- R: metered stops relative to the camera baseline.
- G: average log luminance for diagnostics.
- B: centre depth for AF fallback.
- A: pack identity sentinel 1.0.

The readback is asynchronous and may lag one or two frames. The UI updates at a lower rate than rendering. AE-L uses the last measured value.

### Autofocus

- Hold `key.tobyscamera.autofocus` to focus continuously; release to lock.
- Centre raycast from the camera through blocks and entities, maximum 256 blocks.
- Hit distance becomes `toby_focus_distance_m`.
- No hit means infinity.
- Manual focus via the camera panel always overrides AF.
- HUD shows focus distance and near/far depth-of-field bounds.
- If readback is available and the raycast misses, centre depth from `colortex19.B` is the fallback.

### Depth of Field

Thin-lens circle of confusion, all distances in millimetres inside the formula:

```text
c = (f * f / (N * (s - f))) * abs(d - s) / d
```

Where `f` is focal length, `N` is f-number, `s` is focus distance, and `d` is subject distance. At infinity this reduces to `c = f*f / (N * (s - f))`.

Blur radius in output pixels:

```text
radiusPx = 0.5 * (c / sensorHeight) * imageHeightPx
```

Clamp radius to `toby_dof_max_radius_px` and to a fraction of the screen to keep the Vogel-disk sampling stable. Hyperfocal distance:

```text
H = f*f / (N * cocLimit) + f
near = H * s / (H + s - f)
far  = H * s / (H - s + f)   // infinity when H <= s - f
```

Implementation requirements:

- Replace Photon's screen-space focus formula with the physical CoC above, using the runtime uniforms.
- Keep Photon's Vogel-disk sampling and noise rotation; the sample count remains configurable.
- Skip blur at sky depth and at hand depth.
- Handle Minecraft's reversed-Z depth convention per version; Photon already provides the depth conversion utilities.
- DoF applies to the full screen before the composition crop; the crop selects the final framing.
- The map output downscales the full-resolution result; the developed PNG keeps full resolution.
- Bokeh is circular in v1. Polygonal diaphragm and cat-eye shapes are future work.

### ISO Noise, White Balance, Vignette

- ISO noise is added in the pack before the final tonemap. Its strength increases with ISO and decreases with luminance; the pattern is deterministic for a captured frame. The RAW file remains clean scene-linear data; noise is a development effect recorded by metadata.
- White balance converts Kelvin to RGB gains and applies before the tonemap. Photon's creative grade white balance remains separate and neutral in camera mode.
- Optical vignette is driven by aperture and focal length, combined with Photon's existing vignette settings. It is not written into RAW.
- Grain amount and vignette amount are persisted camera settings and can be set to zero.

## Photon Fork Changes

The fork is a small, reviewable patch set on top of Photon v1.4 or a later pinned upstream commit.

### Render Targets

Add to `shaders/include/buffers.glsl`:

- `colortex17Format = RGBA16F`, full resolution, no clear, RAW colour.
- `colortex18Format = RGBA16F`, 64x1, histogram, no clear.
- `colortex19Format = RGBA16F`, 1x1, metering and pack identity, no clear.
- `colortex20Format = R32F`, full resolution, linear depth, no clear.

Add matching `size.buffer.colortex18 = 64 1`, `size.buffer.colortex19 = 1 1` and clear flags. Photon's existing colortex0-15 and the Voxy colortex16 must not be disturbed.

### DOF and RAW Pass

Modify `shaders/program/c2_dof.fsh`:

- Enable the program in all camera profiles so the pass is available, but early-out when `toby_real_mode` or `toby_dof_enabled` is zero: copy `colortex0` to the scene-colour output without sampling the disk.
- Read `toby_aperture_fstop`, `toby_focal_length_mm`, `toby_focus_distance_m`, `toby_sensor_height_mm`, and `toby_dof_max_radius_px`.
- Compute physical CoC and sample the Vogel disk.
- Write `scene_color` to `colortex0` and RAW colour to `colortex17`; write linear depth to `colortex20`.
- Skip hand and sky.
- When `toby_capture_active` is zero, write zero/neutral values to the RAW outputs so the buffers stay defined without wasting meaningful bandwidth.

The alternative, a separate RAW copy pass, is not preferred because it adds another full-resolution pass and another program toggle that cannot be changed at runtime.

### Exposure, Grade, Noise

Modify `shaders/program/c4_taa_exposure.*` and `shaders/program/c19_color_grading.fsh`:

- When `toby_bridge_present` and `toby_real_mode` are set, ignore Photon's manual/auto exposure options and use `toby_exposure_stops`.
- Preserve Photon's existing invertible-tonemap-before-TAA path; the exact scalar must be calibrated so the camera baseline is neutral.
- Apply camera white balance before the final tonemap, independently of Photon's creative grade.
- Add deterministic ISO/luminance noise before the tonemap.
- Apply optical vignette after exposure and before the tonemap.
- Reuse Photon's histogram data to write the metered stop value, luminance, centre depth, and pack sentinel to `colortex19`.

The pack must retain a standalone path: if `toby_bridge_present` is zero, it uses its own neutral defaults and behaves as a normal Photon build.

### Settings

- Remove or hide Photon's duplicate camera controls for DoF, manual exposure, white balance, and vignette from the Iris settings screen.
- Keep Photon's lighting, sky, fog, water, material, and compatibility options.
- Pin the camera profiles to TAA (not TAAU) and to a full-resolution photo path. TAAU is incompatible with the "native window resolution" promise; if a user enables TAAU, the pack must warn that photo output uses the internal render scale.
- Motion blur remains available as a live-view shutter cue but is forced to zero during still capture.
- Add a `NOTICE` and keep Photon's `LICENSE`.

## Local Output

### Developed PNG

- Content: the final composed image from the main render target, including Photon lighting, camera DoF, exposure, white balance, grain, and vignette.
- Composition: cropped to the viewfinder aspect ratio and roll, matching the map output.
- Resolution: native window resolution of the cropped region. No supersampling.
- Encoding: PNG, 8-bit sRGB, written on the background processor.
- Purpose: immediate viewing, sharing, and map encoding source.

### RAW EXR

- Content: scene-linear RGB half-float, after optical DoF, before exposure normalisation, white balance, tonemap, grain, vignette, and shutter smear.
- Depth: `Z` channel, float32, linear view-space distance in blocks; sky uses a large sentinel.
- Channels: `B, G, R, A, Z`; A is 1.0.
- Compression: EXR ZIP; a plain uncompressed scanline writer is the fallback during the spike.
- Purpose: external editing with maximum latitude; not a sensor RAW with black level, saturation clipping, or photon noise.
- The developed PNG is a rendering of the same capture; RAW and developed must share the same camera parameter snapshot and DoF.

No external Java EXR library exists on Maven Central. Implement a minimal OpenEXR scanline writer in the mod: header attributes, channel list, ZIP compression, half-float conversion, float32 Z, data/display window, line order. Validate it with an external reader (OpenEXR tools, Blender, DaVinci Resolve, Affinity Photo, Photoshop) before release.

### JSON Sidecar

One `photo.json` per shot. Suggested schema:

```json
{
  "format": "tobyscamera-raw/v1",
  "capturedAt": "2026-11-28T14:32:05+08:00",
  "world": "minecraft:overworld",
  "position": [123.5, 64.0, -42.25],
  "camera": {
    "mode": "M",
    "aperture": 2.8,
    "shutterSeconds": 0.004,
    "iso": 400,
    "focalLengthMm": 50.0,
    "focusDistanceM": 12.0,
    "sensorWidthMm": 36.0,
    "sensorHeightMm": 24.0,
    "cocLimitMm": 0.03,
    "exposureStops": 1.333,
    "evComp": 0.0,
    "meteredStops": 1.0,
    "whiteBalanceK": 5600,
    "grainAmount": 0.08,
    "vignetteAmount": 0.12,
    "dofNearM": 8.1,
    "dofFarM": 22.0,
    "dofCocPx": 12.3
  },
  "image": {
    "width": 1920,
    "height": 1080,
    "developed": "photo.png",
    "raw": "photo.exr"
  },
  "pack": {
    "name": "TobysRealCamera",
    "version": "1.0.0",
    "photonBase": "v1.4",
    "minecraft": "26.3",
    "iris": "1.11.7"
  }
}
```

The sidecar must never contain a photographer identity or server data that the photo upload does not already store. Local coordinates are acceptable because the file is local.

### File Layout and Writing

```text
screenshots/tobyscamera/
  2026-11-28_14-32-05_minecraft_overworld_123_64_-42/
    photo.png
    photo.exr
    photo.json
```

- World names are sanitised of path separators and control characters.
- Default root is `screenshots/tobyscamera`; it is configurable.
- Write to a temporary file and move into place to avoid partial files.
- Check available disk space before starting a RAW write; show a clear failure message and keep the upload flow usable.
- RAW writing is on by default; it can be disabled globally or skipped for the current shot. PNG is always written when local saving is enabled.
- Sizes: RGBA16F is about 16.6 MB at 1080p, 29.5 MB at 1440p, and 66.4 MB at 4K before compression; a float32 Z channel adds 8.3 MB, 14.7 MB, and 33.2 MB respectively. ZIP compression reduces but does not eliminate this cost.

## Mod-Side Implementation

### Iris Bridge

The bridge is optional and must fail closed.

- Add Iris as a per-version `compileOnly` dependency from Modrinth Maven (`maven.modrinth:iris:<version>`); the Fabric artifacts exist for 1.21.11, 26.1, 26.2, and 26.3.
- Put the Iris mixins in a separate mixin configuration with a `MixinConfigPlugin` that loads them only when Iris is present on the classpath.
- Register all `toby_*` uniforms at the tail of Iris's dynamic uniform registration (`net.irisshaders.iris.uniforms.CommonUniforms#addDynamicUniforms`) using `UniformUpdateFrequency.PER_FRAME`. Values come from immutable snapshot fields owned by the mod.
- Capture a reference to Iris's `RenderTargets` (or the final renderer) so the mod can obtain the GL texture IDs for `colortex17`, `colortex19`, and `colortex20`. Reuse Iris's existing GL texture identities rather than copying the whole pipeline.
- Mixin `net.irisshaders.iris.pathways.HandRenderer#renderSolid` and `#renderTranslucent` to cancel while the viewfinder is open or capture is active.
- Detect our pack via the `colortex19.A` sentinel readback. If Iris is in use and the sentinel is absent, real mode is disabled.
- The bridge must expose a `bridgeHealth` flag: absent Iris, failed mixin application, or failed target access all disable real mode with a specific diagnostic.
- Every target access must be revalidated after Iris reloads a pack; texture identities and sizes can change.

Mixin targets are Iris internals, not API. They must be treated as version adapters and re-checked against each Iris release in the support matrix.

### Uniform Lifetime

- The mod keeps a single volatile camera snapshot; the uniform suppliers read it each frame.
- When real mode is off, all camera uniforms are neutral: `toby_real_mode=0`, `toby_dof_enabled=0`, exposure 0, grain 0, vignette 0, mode M, and default lens values.
- The snapshot is not mutated while `toby_capture_active` is set, so developed and RAW outputs share the same parameters.
- Uniform suppliers must never allocate or block on the render thread.

### Metering and Readback

- `colortex19` is 1x1 RGBA16F. Read it asynchronously with a small staging buffer; never stall the render thread every frame.
- Update the UI meter at a reduced cadence. AE-L locks the last value.
- `colortex19.B` provides centre depth as an AF fallback.
- `colortex17` and `colortex20` are full-resolution read at capture only. Use an asynchronous copy to CPU memory and let the background writer consume it; do not read back during normal frames.
- Readback formats must be checked: RGBA16F is converted to float for EXR; R32F depth is used directly for Z.

### Settings and UI

Extend the existing client settings (`config/tobyscamera-client.properties`) with camera values. Keep the existing composition strip unchanged. Add a separate camera panel opened by a new key, default C:

- Mode dial M/A/S/P.
- Aperture, shutter, ISO dials with 1/3-stop ladders and current values.
- Focal length dial with presets and fine adjustment.
- Focus distance control and AF/AE-L state.
- EV meter with numeric deviation.
- White balance, grain, vignette.
- Real-mode toggle, RAW save toggle, save-folder indicator.
- Pack status: "active", "active but real mode off", "other pack active", "Iris missing", "bridge failed".
- A button that opens Iris's pack selection screen through `IrisApi.openMainIrisScreenObj` when Iris is present.

The viewfinder HUD shows:

- Mode and current camera parameters.
- EV meter.
- Focus distance and DoF near/far.
- RAW readiness and local-save state.
- A clear notice when real mode is auto-disabled.

Camera ladders are discrete; scroll and step buttons move one third stop. Manual focus uses a logarithmic slider. All labels need `en_us` and `zh_cn` entries under the existing TobysCamera key category.

### PASM Implementation

- A single `CameraExposureSolver` owns the 1/3-stop ladders and solves auto values.
- Metering input is the latest pack stop value; if it is stale beyond a threshold, the meter is marked stale and auto modes hold the last solution.
- M: manual.
- A: solve shutter from the target exposure stops.
- S: solve aperture from the target exposure stops.
- P: program line table; choose the pair closest to the target stops, with a bias for hand-holdable shutter speeds and moderate apertures.
- Auto ISO: solve ISO last, clamped, after the primary parameter.
- AE-L: freeze meter and solutions.
- Unit tests cover each mode, clamping, 1/3-stop rounding, and AE-L behaviour.

### Capture Integration

- Replace the current one-frame `CaptureService` wait with a configurable convergence window when the Iris camera path is active. Keep the old path for no-Iris/no-pack.
- Add a `CaptureCoordinator` that owns the capture phase, parameter snapshot, hand suppression flag, and readback handoff.
- The server upload grant and film checks remain first. A failed capture must release the capture state and not consume film.
- The developed frame and RAW readback must be tagged with the same capture sequence number; the writer rejects mismatched frames.
- The preview screen continues to use the existing `CapturedFrame` flow. A separate local-save path consumes the full-resolution developed image, RAW buffer, depth, and JSON before the map resize.
- Map encoding continues through `CompositionCropProcessor` -> `ResizeToGridProcessor` -> `MapTileEncoder` and is unchanged.

## Compatibility and Version Matrix

The shader pack is one source tree. The mod bridge and capture hook are per-version.

| Minecraft | Fabric | Iris target | Notes |
| --- | --- | --- | --- |
| 26.3 | 26.3, Java 25 | 1.11.7+26.3-fabric | First implementation target. |
| 26.2 | 26.2 | 1.11.4+26.2-fabric | Adapt render hook and Iris mixin mappings. |
| 26.1 | 26.1 | 1.11.4+26.1-fabric | Verified GameRenderer order in this design. |
| 1.21.11 | 1.21.11, Java 21 | 1.10.8+1.21.11-fabric | Older render API; adapt capture and bridge. |

Additional compatibility:

- Sodium is present with Iris; test the camera bridge and hand suppression on the supported Sodium versions.
- Voxy and Distant Horizons are supported by Photon; verify that the extra colortex targets and DoF depth path do not conflict with Voxy's colortex16 and DH depth.
- Other shader packs: real mode must auto-disable; photo capture must still work with their final output; RAW unavailable.
- No Iris: existing camera flow; real mode unavailable; local PNG can still be saved from the vanilla capture path.
- OptiFine: pack may render lighting, but no bridge, no camera controls, no RAW. Document this explicitly.

## Performance Budget

- The camera uniforms and solver are negligible.
- The always-on DOF/RAW program must early-out when real mode is off; the cost should be one full-resolution copy or less, not the Vogel-disk sample loop.
- Camera DoF sample count remains configurable; default 40, with a lower live-preview profile if needed.
- Metering readback is 1x1 and asynchronous; never a full-frame stall.
- RAW/Png readback and EXR/PNG writing happen only at capture.
- The capture convergence window is 8-16 render frames; this is 0.4-0.8 seconds at 20 FPS and shorter at higher frame rates. The UI must show that the shutter is busy.
- Extra full-resolution HDR targets increase VRAM by roughly 16.6 MB colour + 8.3 MB depth at 1080p, and 66.4 MB + 33.2 MB at 4K. This is the main memory cost of RAW.
- Performance must be measured on 1080p, 1440p, and 4K with low/medium/high Photon profiles before release.

## Security and Failure Handling

- All output is local. No server protocol, plugin, or item metadata changes.
- Sanitise world names and enforce that resolved output paths stay inside the configured save root.
- Never overwrite an existing shot folder; add a suffix if the timestamp collides.
- Validate EXR/PNG sizes and reject captures with zero or implausible dimensions.
- Check free disk space for the estimated RAW size before writing; on failure, keep the map upload and PNG path available and show a clear error.
- If the Iris bridge fails, real mode disables and logs a diagnostic; the game must not crash.
- If the pack is missing or a different pack is active, real mode disables and the photo flow continues with the active renderer.
- Run all file writing and encoding on the existing single-threaded photo processor or a dedicated writer executor; never block the render thread.

## Testing and Verification

### Static and Unit

- PASM solver unit tests: every mode, 1/3-stop ladders, auto ISO, AE-L, stale meter, clamps.
- CoC and DoF unit tests against known thin-lens results and hyperfocal values.
- EXR writer tests: header validity, channel order, ZIP compression, half-float conversion, Z float32, external reader validation.
- JSON serialisation tests: schema version, numeric precision, path sanitisation.
- Settings round-trip tests for all new camera keys.
- Source-set validation for the pack: required files, target declarations, uniform names, LICENSE/NOTICE presence.

### Shader Pack

- Compile the pack with Iris on each target Minecraft version; capture Iris compile logs.
- Verify the pack still behaves as Photon with the bridge absent (`toby_bridge_present=0`) and with real mode off.
- Verify the new targets do not conflict with Voxy/DH.
- Verify hidden camera options do not leave duplicate sliders in the Iris menu.

### Integration

- Bridge applies, uniforms update, pack sentinel is detected, real-mode toggle works.
- Live preview visibly changes exposure, focal length, DoF, WB, grain, and vignette.
- PASM modes converge to plausible values; EV meter tracks the scene; AE-L holds.
- AF locks to blocks and entities; manual override works.
- Capture after Iris final includes Photon lighting and excludes hand/HUD.
- TAA convergence wait produces stable stills; motion blur is off in stills.
- Other-pack detection disables real mode; no-Iris fallback works.
- Local PNG opens correctly at full window resolution and composition crop.
- RAW EXR opens in at least one external editor; Z depth is plausible; developed and RAW match.
- Map output still produces valid 1x1, 2x2, and 4x4 maps with the expected palette.

### Matrix

- Minecraft 26.3, 26.2, 26.1, 1.21.11.
- Iris versions from the table above; Sodium; Voxy; Distant Horizons.
- Scenarios: clear day, night, cave, underwater, rain, nether, end, transparent glass/water, entities, fast movement, high-contrast highlights.

## Phases

### Phase 0: Technical spike (26.3 only)

- Fork Photon, add one runtime uniform through the Iris bridge, verify it reaches a shader.
- Move capture after Iris final; hide the hand; verify photos contain Photon lighting and no hand/HUD.
- Add the RAW colour and depth targets; read them back; write a minimal uncompressed EXR and validate it externally.
- Exit gate: the bridge, capture ordering, hand suppression, target readback, and EXR writer all work before building the camera UI.

### Phase 1: Camera core

- Focal length/FOV, exposure, physical DoF, PASM, metering readback, EV meter, AF, camera panel, live preview.
- Local PNG save and map pipeline integration.
- Exit gate: a photographer can compose and capture a visibly photographic image, and the map upload remains correct.

### Phase 2: RAW and local quality

- RAW colour + depth + EXR ZIP + JSON, auto-save, per-shot skip, disk checks.
- External editor validation and file-size measurements.
- Exit gate: RAW is usable outside Minecraft and does not compromise the capture path.

### Phase 3: Version and compatibility matrix

- Port the bridge and capture hooks to 26.2, 26.1, and 1.21.11.
- Test Sodium, Voxy, DH, other packs, no Iris.
- Publish the pack from GitHub Releases with LICENSE/NOTICE; keep Modrinth free of the modified pack unless permission is granted.

### Phase 4: Future work

- Lens distortion and chromatic aberration.
- Long-exposure multi-frame accumulation and shutter trails.
- In-game RAW development screen.
- Per-camera-item lens/body configuration and server metadata.
- Polygonal diaphragm bokeh and focus peaking.

Indicative effort: the spike is roughly one to two weeks; a releasable v1 across four Minecraft versions is roughly six to ten weeks for one developer, with additional time for the Photon fork build and external RAW validation. This is an estimate, not a commitment.

## Risks

| Risk | Severity | Mitigation |
| --- | --- | --- |
| Iris internal mixin target changes on update. | High | Keep the surface minimal; per-version adapters; startup self-check; fail closed to no real mode; test against pinned Iris releases. |
| Capture ordering under Iris changes; hand or HUD leaks into photos. | High | Spike first; hook after final/colour-space before GUI; suppress hand while the viewfinder is open; add screenshot assertions. |
| Photon upstream merge conflicts. | Medium | Small patch set; separate fork; upstream remote; document modified files and rebase cadence. |
| Photon license blocks Modrinth distribution. | Medium | GitHub Releases only; LICENSE/NOTICE; seek written permission if Modrinth distribution is required. |
| RAW readback stalls or produces wrong formats. | Medium | Capture-only asynchronous readback; format validation; external EXR tests; uncompressed fallback. |
| DoF artifacts (depth convention, sky, hand, TAA ghosting). | Medium | Physical CoC tests; skip sky/hand; clamp radius; convergence wait; visual matrix. |
| Map palette quantization destroys grain and micro-contrast. | Medium | Tune map defaults separately; use dithering; validate 1x1/2x2/4x4 maps. |
| Extra HDR targets increase VRAM and bandwidth. | Medium | Only allocate the minimal RAW set; early-out when real mode is off; measure low/medium/high profiles. |
| Pack identification is unreliable. | Medium | 1x1 sentinel + Iris-in-use check + config fallback; disable real mode on ambiguity. |
| Photon performance is heavy on low-end GPUs. | Medium | Keep Photon profiles; camera DoF sample count configurable; document minimum hardware. |
| OptiFine users lose camera features. | Low | Document Iris as a hard requirement for real mode; keep a standalone Photon-look path. |
| Local RAW files are very large. | Low | ZIP compression; per-shot skip; disk-space check; clear file-size messaging. |

## Validation Gates

1. Bridge health and pack sentinel are correct in all four target versions.
2. Focal length, exposure, DoF, PASM, metering, and AF produce physically plausible results.
3. Capture after Iris final contains Photon lighting, no hand/HUD, and a converged still.
4. Developed PNG and RAW EXR share the same parameters; EXR opens externally with a correct Z channel.
5. Other packs and no-Iris cases degrade safely; map upload is unchanged.
6. Performance and memory stay within the measured budget on the declared hardware.

Only after these gates should the design be treated as implementation-ready.

## Codebase References

- Current capture: `fabric/src/main/java/dev/tobyscamera/fabric/TobysCameraClient.java:130`, `fabric/versions/26.3/src/main/java/dev/tobyscamera/fabric/mixin/WorldCaptureMixin.java`.
- Current viewfinder settings: `fabric/src/main/java/dev/tobyscamera/fabric/viewfinder/ViewfinderSettings.java`, `ViewfinderSettingsStore.java`.
- Current controls UI: `fabric/src/main/java/dev/tobyscamera/fabric/viewfinder/ViewfinderControlsScreen.java`.
- Map output: `fabric/src/main/java/dev/tobyscamera/fabric/camera/MapTileEncoder.java`, `CompositionCropProcessor.java`, `ResizeToGridProcessor.java`.
- Old standalone pack: `shaderpacks/TobysRealCamera/` (superseded).
- Photon DOF: `shaders/program/c2_dof.fsh`; exposure/TAA: `shaders/program/c4_taa_exposure.*`; grade/tonemap: `shaders/program/c19_color_grading.fsh`; buffers: `shaders/include/buffers.glsl`; targets: `shaders/shaders.properties`.
- Iris bridge targets: `net.irisshaders.iris.uniforms.CommonUniforms#addDynamicUniforms`, `net.irisshaders.iris.pipeline.IrisRenderingPipeline`, `net.irisshaders.iris.targets.RenderTargets`, `net.irisshaders.iris.pathways.HandRenderer`, `net.irisshaders.iris.pipeline.FinalPassRenderer`.
