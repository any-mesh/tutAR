# TutAR Viewer

A single-activity Android app that shows several 3D models at once. Each model sits in its own container that can be dragged, resized, rotated, zoomed, labelled and closed independently.

**Install:** [`apk/TutAR-Viewer.apk`](apk/TutAR-Viewer.apk) (signed, Android 7.0+, 32- and 64-bit ARM)

| Button | Normal mode | Interaction mode (orange border) |
|---|---|---|
| One-finger drag | Moves the container | Rotates the model |
| Two-finger pinch | Resizes the container | Zooms the model |

## 3D library: Filament 1.72.1

I use Google's Filament with its glTF loader (gltfio) directly. It is small, runs on OpenGL ES 3.0, ships precompiled materials, and gives direct access to what this task needs: node `extras`, world transforms, the camera, and explicit resource cleanup. SceneView is built on Filament, but adds a layer between the app and those controls.

## Performance decisions

- **Render only on change.** Each container has its own `TextureView` and is redrawn only when its model changes. Dragging moves an already-rendered image, so it costs **no 3D work**. Rotating redraws one model, not five. An idle screen renders nothing.
- **3D work has its own thread.** Loading, uploading and rendering never block the UI thread, so containers can still be dragged while a model loads.
- **Cheap resizing.** The current image is stretched during a pinch and rendered once at the new size when the fingers lift. Render size is capped at 720 x 720.
- **Everything shareable is shared:** one engine, one set of materials, one 128 px environment map and one light.
- **Short pipeline.** No shadows, ambient occlusion, bloom or MSAA; just the colour pass, tone mapping and FXAA.
- **Controlled memory peaks.** Models load one at a time and are memory-mapped from the APK instead of copied to the Java heap.
- **No allocations in label drawing.** Text is measured once and layout reuses its arrays. Labels update together with the 3D frame they belong to, so they stay attached to the part.

## Measurements

Shrunk release build, five models with labels on, API 35 emulator with 2 GB RAM, four runs each:

| Scenario | 3D renders | UI frame rate |
|---|---|---:|
| Dragging a container | None | 49-55 fps |
| Rotating the heaviest model (148k triangles) | That model only | 39-45 fps |
| Idle | None | - |

Memory was stable after 11 cycles of adding and closing the solar system, plus 12 closes in the middle of loading. An emulator uses the computer's GPU, so these numbers show *how much work is done*; they do not predict the frame rate of a low-end phone.

To profile on a device, record a Perfetto trace with app tracing on for `com.tutar.viewer` and look for `ModelScene.render` and `ModelLoad.start`. The release build allows this on Android 10+.

## Trade-offs

- **One surface per container** uses more memory than a single shared surface, in exchange for free dragging and correct overlap.
- **Models ship unmodified.** The solar system's textures alone need roughly 90 MB of GPU memory once decoded, including one 4096 x 2048 image.
- **OpenGL ES instead of Vulkan**, because drivers on old GPUs are more dependable.
- **Labels remain visible when their part faces away**, so none disappear while rotating.

## With more time

- Compress textures to KTX2/ETC2, simplify the flagellum, and merge the microscope's 123 meshes by material.
- Share GPU data when the same model is added twice.
- Lower the render resolution automatically when frames run late.

## Known limitations

- Twelve labels on the microscope are crowded in a small container; enlarge it or zoom in.
- The solar system file contains a label reading "Bronchial tree", apparently left over from the lungs model. It is shown because the brief asks for every `extras.prop` label.
- `Fiagena.glb` contains animations, which are not played.
- Models are not restored if Android kills the app in the background.

## Tested on

- Android 15 (API 35) emulator, 1080 x 2400, 2 GB RAM
- Android 7.0 (API 24) emulator, 720 x 1280, 1.5 GB RAM

Not yet tested on a physical device.

## Build

Requires JDK 17+ and Android SDK 36.

```
./gradlew testDebugUnitTest assembleRelease
```

Without a `keystore.properties` file (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`), the release APK is built unsigned. To run the release build on an emulator, use `assembleEmulatorRelease`.

**Code map:** `engine/` Filament, loading and rendering · `ui/` containers, canvas and labels · `gesture/` mode-safe touch routing · `math/` camera, projection and layout (unit tested)

Environment lighting: "Studio Small 02" from [Poly Haven](https://polyhaven.com/a/studio_small_02), CC0.
