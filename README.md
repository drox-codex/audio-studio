# Audio Studio

**Audio Studio** is a commercial-ready, closed-source compatible Android Music Player and Real-Time Audio Editor built with **Kotlin**, **Jetpack Compose (Material 3)**, **Android NDK (C++17 / CMake / JNI)**, **Google Oboe**, **Signalsmith Stretch**, and **Android MediaCodec**.

## Features

### Music Player
- Browse device audio via `MediaStore` across **Songs**, **Albums**, **Artists**, and **Folders**
- Import any local audio file via Android Storage Access Framework (`OpenDocument`)
- Instant real-time search across songs, artists, albums, and folders
- Album artwork display, track info dialog, Play Next queue, Shuffle, Repeat (Off / All / One), and background media service
- Fixed bottom **Mini Player** that expands into the full Audio Studio workspace

### Audio Editor (Expanded Studio)
- **Time-Stretching (Speed `0.25x` – `4.00x`)** without changing pitch via **Signalsmith Stretch**
- **Independent Pitch Shifting (`-12.0` to `+12.0` semitones)** via **Signalsmith Stretch**
- **Varispeed Mode** linking playback rate and pitch with cubic fractional resampling
- **Interactive Waveform** decoded from real PCM frames via `MediaExtractor` + `MediaCodec`, with draggable `A` / `B` selection handles and tap/drag playhead scrubbing
- **A-B Loop** with sample-accurate looping in the native C++ Oboe callback
- **Trim & Cut** with splice crossfading and multi-step Undo
- **Fade In & Fade Out** (`0.0s` – `10.0s` raised-cosine envelopes)
- **5-Band Studio Equalizer** (`60Hz`, `230Hz`, `910Hz`, `3.6kHz`, `14kHz`) with presets (`Flat`, `Bass Boost`, `Vocal`, `Treble`, `Electronic`, `Studio`)
- **Master Volume (`0%` – `150%`)** with soft limiter and **Reverse** playback
- **Audio Export** to **M4A (AAC 192 kbps via MediaCodec + MediaMuxer)** or **WAV (16-bit Lossless PCM)** saved to `Music/AudioStudio/`

## Architecture

- `app/src/main/cpp/` — Native C++17 DSP & Oboe low-latency audio engine (`AudioEngine.cpp`, `BiquadEq.h`, `JniBridge.cpp`, `CMakeLists.txt`)
- `app/src/main/java/com/example/audio/` — JNI bridge (`NativeAudioEngine`), streaming `MediaCodecAudioDecoder`, `AudioExporter`, and `AudioPlaybackService`
- `app/src/main/java/com/example/data/` — `AudioLibraryRepository` (`MediaStore` queries + grouping + SAF metadata)
- `app/src/main/java/com/example/ui/` — `AudioStudioViewModel` and Jetpack Compose Material 3 screens (`LibraryScreen`, `MiniPlayerBar`, `ExpandedAudioEditorSheet`, `InteractiveWaveform`)

## Building & Release Signing

1. Run unit & Robolectric tests:
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```
2. Configure GitHub Secrets for `.github/workflows/release.yml`:
   - `SIGNING_KEYSTORE_BASE64`: Base64-encoded JKS keystore containing key alias `upload`
   - `SIGNING_STORE_PASSWORD`: Keystore password
   - `SIGNING_KEY_PASSWORD`: Key password
3. Push to `main` or tag `v*` to build signed `app-release.apk` and `app-release.aab`.

## Third-Party Licenses

See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) for full license compatibility details (all MIT / Apache-2.0, zero GPL/LGPL dependencies).
