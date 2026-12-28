# Dropframe

Turns a track into a music video that moves with it. Pick an audio file on your phone, choose a look, and get an MP4 in your gallery.

Everything happens on the phone. The app has no internet permission.

**[Download the latest APK](../../releases/latest)** (Android 10 or newer)

## What it does

- **Listens first.** It finds the tempo, every beat, the kicks and hats, and where the breakdowns and drops are.
- **Draws the video.** Places built in 3D on the phone's graphics chip: the real Midtown Manhattan at night, a club stage, a steel hall, a room of lights, a canyon of machinery. Next to them neon, lasers, lamp walls, hard black and white shapes, an eye and a skull. They hold a pose and snap to the next one on the beat.
- **Picks what fits.** Each scene is chosen for how a passage sounds: calm or hard, heavy in bass, voices or hats.
- **Stays, then moves on.** You choose how long a scene lasts, from 15 seconds to 4 minutes. Inside it the camera flies on, turns back or zooms out. A scene comes back only after most of the others.
- **Performs on the beat.** Kicks and hats bend, split, fold and scatter the whole picture, and two clashing colors trade places every bar.
- **Never cuts hard.** Each scene melts into the next, and the middle of every transition lands on a beat.
- **Lets you steer.** Scenes, presets, palettes or your own colors, effect sliders, text, shape, quality and length.

## How it works

| Part | Where | What it does |
| --- | --- | --- |
| Analysis | `engine/Analyzer.kt` | Spectral flux per band, tempo, beat grid, song structure |
| Timeline | `engine/Timeline.kt` | Decides which scene is on when, and how hard each effect hits |
| Scenes | `assets/shaders/` | One GLSL file per scene, plus transitions, smear, glow and finish |
| Places | `assets/shaders/*.solid`, `gl/Stage.kt` | The solid part of a scene: up to six thousand blocks, placed by a vertex shader, with depth and smooth edges |
| Graphics | `gl/VisualEngine.kt` | Runs the shaders for the preview, the thumbnails and the export |
| City | `gl/City.kt`, `engine/CityPose.kt`, `tools/city` | 7,800 real buildings from [New York's 3D model](https://data.cityofnewyork.us/d/tnru-abg2), and the flights through them |
| Skull | `gl/Skull.kt` | A lit 3D model with a moving jaw, the only scene with a mesh |
| Export | `media/VideoExporter.kt`, `media/Mp4.kt` | Encodes H.265 or H.264 and AAC with the phone's own encoders, and holds them to the chosen size |
| Compress | `media/Compressor.kt` | Encodes a finished video again with less data; copies the sound as it is |
| Parts | `media/Relay.kt` | Has several parts of a video made side by side, and makes a part again if it gets stuck |
| File | `media/Film.kt` | Writes the MP4. If the app goes down, the file is continued after the last finished part |
| Unfinished videos | `media/Shelf.kt`, `media/Exports.kt`, `media/Past.kt` | Keep the waiting line on disk, work through it, and take it up again after a crash |

The preview and the export use the same code, so the file looks like what you saw.

To add a scene, write `assets/shaders/name.frag` with a `vec3 scene(vec2 p)` function, then add it to `Scene` in `engine/Look.kt` with numbers for the kind of music it suits, and give it a name in `strings.xml`. `base.glsl` lists the inputs and the helpers for moves on the beat, `common.glsl` the ones for light. A scene with solid blocks also gets a `name.solid` file; `solid.glsl` says what goes into it.

## Building

`./gradlew assembleDebug` needs JDK 17 or newer and the Android SDK.

Each push to `main` or `dev` builds the app, runs the tests, and uses it on two emulators, Android 10 and 15: it makes a video smaller while parts of it get stuck, the app is made to crash or the screen is off, exports a short track with the app closed, then opens every screen. Pictures and the exported video from the last run are on the `results-29` and `results-35` branches. The emulators draw without a graphics chip, seconds per frame, so a run can fail because the machine was too slow. A push to `main` with a new `versionName` publishes a release.

The signing key is in a draft release that only people with write access can see. Do not publish or delete it.

## Licenses

Archivo font: SIL Open Font License. Icons: Lucide, ISC License. Skull model: [Babylon.js Assets](https://github.com/BabylonJS/Assets), CC BY 4.0. Bone surface: photograph by [J. Yamashita, AIST](https://github.com/yamashita-juli/Dry-skulls-CT-and-STL), CC BY 4.0. Texts and changes are in `app/src/main/assets/licenses`. The app uses no other libraries.
