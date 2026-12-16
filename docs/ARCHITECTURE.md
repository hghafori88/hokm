# Hokm Architecture

- Android: Kotlin, Jetpack Compose, minSdk 26, compileSdk 35.
- Modules: app and pure Kotlin core:game-engine.
- Game engine is platform-independent and contains deck, dealing, trick evaluation, and scoring.
- Networking will be implemented behind a transport interface; Nearby Connections is the selected transport.
- Host-authoritative state machine validates every move.
- No account, backend, or internet dependency in V1.
- Local persistence will store match history and recoverable host state in a later implementation stage.
