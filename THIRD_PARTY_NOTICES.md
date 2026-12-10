# Third-Party Notices & License Compatibility

All dependencies bundled in **Audio Studio** use permissive open-source licenses compatible with proprietary, closed-source, commercial Android applications. No GPL or LGPL code is linked or bundled.

| Component | Repository / Source | License | Usage in Audio Studio |
|---|---|---|---|
| **Signalsmith Stretch** | `Signalsmith-Audio/signalsmith-stretch` | **MIT License** | Real-time & offline polyphonic time-stretching and pitch-shifting (C++11 headers in `app/src/main/cpp/third_party/signalsmith-stretch/`) |
| **Signalsmith Linear** | `Signalsmith-Audio/linear` | **MIT License** | STFT & FFT DSP primitives required by Signalsmith Stretch (`app/src/main/cpp/third_party/signalsmith-linear/`) |
| **Google Oboe** | `google/oboe` (`com.google.oboe:oboe:1.11.2`) | **Apache License 2.0** | Low-latency native Android audio output via AAudio / OpenSL ES |
| **Android MediaCodec / MediaExtractor / MediaMuxer** | Android Open Source Project (Platform SDK) | **Apache License 2.0** | Hardware-accelerated audio decoding and AAC M4A encoding |
| **Jetpack Compose, AndroidX, Coil, Kotlin Coroutines** | Google / JetBrains / Coil | **Apache License 2.0** | UI framework, lifecycle, artwork loading, concurrency |

> **Note on Resound (`MikereDD/Resound`)**: Studied solely as an architectural reference for Android waveform editing UX; Audio Studio does **not** incorporate FFmpeg or any GPL/LGPL binaries.
