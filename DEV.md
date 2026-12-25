# Development Shortcuts
Contains some shortcuts that i often need for development, like gradle tasks.


## Run Clients
- `./gradlew :challenge-fabric:runFabricClient` - MChallenge client run
- `./gradlew :challenge-fabric:runFabricClient2` - Second MChallenge client (`Player2`, same run folder)
- `./gradlew :challenge-dev:runVanillaClient`   - Vanilla client for testing

## Run Servers
- `./gradlew :challenge-fabric:runFabricServer`
- `./gradlew :challenge-paper:runServer`


## Building
- `./gradlew build` - Builds & runs all tests

## Publishing
Bump `version` / `timerVersion` and update `changelog` / `timerChangelog` in `gradle.properties` first!!! DINK DONK
- `./gradlew publishChallenge` - MChallenge Paper & Fabric to Modrinth
- `./gradlew publishTimer`     - MTimer Paper & Fabric to Modrinth
- `./gradlew craftReadme`      - Regenerates README + Modrinth page text

---

## Testing
- `./gradlew :challenge-fabric:runGameTest`       - Server tests
- `./gradlew :challenge-fabric:runClientGameTest` - Client tests

Run for specific Challenge (e.g. LOW_VISION)
- `./gradlew :challenge-fabric:runClientGameTest -Pchallenge=LOW_VISION`
- `./gradlew :challenge-fabric:runClientGameTest -Pchallenge=LOW_VISION -Psodium` - with sodium
- `gamescope --backend headless -W 1280 -H 720 -- ./gradlew :challenge-fabric:runClientGameTest -Pchallenge=LOW_VISION` - hidden background

Only UI changes (core tests: login, menu, packets, no challenges)
- `./gradlew :challenge-fabric:runClientGameTest -Pcore`


