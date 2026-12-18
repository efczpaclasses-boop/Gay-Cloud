# Gay Cloud

18+ only. CloudStream extensions built from source, replacing the prebuilt `.cs3` files in GayXXX.

| Plugin | Site |
|---|---|
| EpornerGay | eporner.com (official API) |
| XvideosGay | xvideos.com gay section |
| XhamsterGay | xhamster.com gay section |
| BoyfriendTV | boyfriendtv.com |

## Install
In CloudStream: Settings → Extensions → Add repository →
`https://raw.githubusercontent.com/efczpaclasses-boop/Gay-Cloud/builds/repo.json`

## Build
Every push to `main` builds all plugins on GitHub Actions and publishes them to the `builds` branch.
Locally: `./gradlew make makePluginsJson`.

## When a site breaks
Each site lives in one file: `<Plugin>/src/main/kotlin/com/gayxxx/<plugin>/*Provider.kt`.
Fix the selector or domain there, bump `version` in that plugin's `build.gradle.kts`, push.
