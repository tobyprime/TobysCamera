# Real Camera Shader Contract

This document is the interface between the TobysCamera Fabric client and any Iris
shader pack that wants to provide real-camera rendering. A pack is supported as
soon as it implements this contract; it does not have to be listed in the mod
source. The mod ships a small catalog of known implementations only to tell
"this pack is expected to have a camera but does not write data" apart from
"this pack is unrelated".

## Supported implementations

| Pack | Notes |
| --- | --- |
| Photon-derived `TobysRealCamera` | Reference implementation. Camera sections live in `include/camera.glsl`, `program/c2_dof.fsh`, `program/c4_taa_exposure.*`, `program/c19_color_grading.*`, and `program/camera_meter.fsh`. |
| `Eclipse-Shader` | Implementation under `shaders/lib/camera.glsl`, `shaders/dimensions/composite11.fsh`, and the `composite13` meter pass. The changes were checked statically against this contract but have not yet been compiled or rendered in a running Iris client. |
| Any other Iris pack | Supported when it follows the contract below. |

The catalog entries above are diagnostic only: a pack that writes the sentinel is
accepted even when its folder name is not listed, and an unlisted pack that fails
to write the sentinel is reported as not implementing the contract.

## Downward uniforms (mod to pack)

The client registers these uniforms into every Iris program each frame. They are
zero when the bridge is absent, so every use must be guarded by
`camera_in_use()`. The neutral values below are sent whenever real-camera mode
is off:

```
uniform float toby_bridge_present;          // 1.0 while the bridge is alive
uniform float toby_real_mode;               // 1.0 when real camera mode is enabled
uniform float toby_viewfinder_open;         // 1.0 while the viewfinder is open
uniform float toby_capture_active;          // 1.0 while the shutter is exposing
uniform float toby_capture_sample_seconds;  // simulated seconds per frame while exposing
uniform float toby_flash_enabled;           // 0 or 1
uniform float toby_flash_strength;          // 0..4, default 1.5
uniform float toby_flash_energy;            // fraction of the exposure covered by the flash
uniform float toby_mode;                    // 0 M, 1 A, 2 S, 3 P
uniform float toby_aperture_fstop;
uniform float toby_shutter_seconds;
uniform float toby_iso;
uniform float toby_focal_length_mm;
uniform float toby_focus_distance_m;       // 1e9 means infinity
uniform float toby_sensor_width_mm;
uniform float toby_sensor_height_mm;
uniform float toby_coc_limit_mm;
uniform float toby_exposure_stops;         // scene exposure relative to f/5.6 1/125 ISO100
uniform float toby_ev_comp;
uniform float toby_white_balance_k;
uniform float toby_grain_amount;           // 0..1
uniform float toby_vignette_amount;        // 0..1
uniform float toby_dof_enabled;
uniform float toby_motion_blur_amount;     // currently always 0 during stills
uniform float toby_dof_max_radius_px;
uniform float toby_debug_view;
```

The pack applies `2^toby_exposure_stops` to scene-linear radiance instead of its
own auto exposure while `camera_in_use()` is true. DoF must use the thin-lens
circle of confusion from the supplied focal length, aperture, focus distance,
and sensor height. White balance, sensor noise, grain, and optical vignette are
only applied while the camera is in use.

## Upward target (pack to mod)

The pack writes a 1x1 RGBA16F result into **colortex19** every frame:

| Channel | Value |
| --- | --- |
| R | metered exposure in stops, `log2(calibration / average_luminance)` |
| G | average log2 luminance of the scene |
| B | centre view-space depth in blocks, 0 for sky |
| A | contract identity, exactly `1.0` |

`calibration` is `12.5 / 100.0 / 1.2`, the same photometric baseline used by the
client solver. The client reads this target back with a blocking 1x1
`glGetTexImage` on the client thread, polled at a reduced cadence (every 4 ticks
while the viewfinder is open, otherwise every 20 ticks). It is also the
pack-presence sentinel. A pack that does not write `A = 1.0` is treated as not
implementing the contract.

Required Iris setup:

* `const int colortex19Format = RGBA16F;`
* `const bool colortex19Clear = false;`
* `size.buffer.colortex19 = 1 1` in `shaders.properties`
* a program with `/* RENDERTARGETS: 19 */` that runs every frame

colortex17 (full resolution) is reserved for shutter exposure accumulation and
colortex20 (full resolution) for linear depth if the pack implements RAW output.
Both are optional in the current client.

## Integration checklist

1. Declare the uniforms above and a `camera_in_use()` guard.
2. Add the 1x1 meter pass. Sample the scene-linear scene buffer (the TAA result),
   average log luminance over a coarse tile grid, and fetch the centre depth.
3. Replace screen-space auto-focus DoF with the physical CoC while the camera is
   in use. Keep the pack's own DoF path for non-camera use.
4. Override exposure, white balance, and vignette from the uniforms. Apply
   sensor noise before the tone curve and grain after it.
5. During capture, integrate scene radiance over `toby_shutter_seconds`; use
   `toby_capture_sample_seconds` when the client supplies a fixed simulated
   frame interval.
6. Keep the pack's normal look untouched when `toby_bridge_present` or
   `toby_real_mode` is zero.

## Client behaviour

* The client accepts any pack whose colortex19 carries the sentinel; the
  pack-name catalog is not a whitelist.
* A known pack without a sentinel is reported as "pack expected to support the
  real camera but wrote no metering data".
* Unknown packs are reported as not implementing the contract while their
  normal rendering and photo capture path stay available.
