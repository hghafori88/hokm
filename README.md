# Hokm Android V1

Persian RTL Android prototype for the Iranian four-player Hokm card game.

## Current scope
- Jetpack Compose Persian UI
- Independent Kotlin game-engine module (deck, 5+8 deal, trick evaluation, scoring)
- Initial unit tests
- GitHub Actions workflow builds a debug APK

## Build
Requires JDK 17, Android SDK 35, and Gradle 8.9:
```bash
gradle :core:game-engine:test
gradle :app:assembleDebug
```

## Important implementation status
This is an early UI and rules-engine prototype, **not yet a playable four-player game**. Google Nearby Connections, complete match state machine, table gameplay UI, and reconnection handling are not implemented yet. The debug APK, when built, is for UI/prototype evaluation only.

## Game flow
Each hand ends as soon as a team wins seven tricks. The current hakim remains hakim for the next hand and selects trump again. A 7–0 win by the hakim's team is scored as a kot (3 points).
