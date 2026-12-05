# TobysRealCamera

This shader pack is a modified build of Photon Shaders by SixthSurge:
https://github.com/sixthsurge/photon

Modifications for TobysCamera:
- Runtime camera uniforms supplied by the TobysCamera Fabric Iris bridge.
- Physical thin-lens depth of field driven by focal length, aperture and focus distance.
- Runtime camera exposure, white balance, ISO grain and optical vignette.
- A 1x1 metering/identity target (colortex19) and a camera metering composite pass.
- The Photon DOF pass is kept available for the standalone Photon path.

Photon's LICENSE is included unchanged. This build must not be redistributed on
platforms that provide direct or indirect monetary compensation to creators
without written permission from SixthSurge.
