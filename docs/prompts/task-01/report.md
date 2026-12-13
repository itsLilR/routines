# Task 1 report

Implemented: Gradle wrapper, version catalog, root/app build files, manifest, RoutinesApp, MainActivity ("Routines" text), signing config (reads %USERPROFILE%\.routines\keystore.properties, falls back to debug signing), scripts/release.ps1 (-Version, plus -SkipPublish switch for dry runs).

Versions: Gradle 9.9.4, AGP 9.5.3, Kotlin 2.5.0 (AGP 9 built-in Kotlin; only kotlin compose plugin applied), KSP 2.3.15, Compose BOM 2026.06.01, core-ktx 1.17.0, activity-compose 1.12.4, lifecycle 2.10.0, Room 2.8.5, DataStore 1.3.0, Glance 1.2.0, play-services-location 21.4.0, osmdroid 6.1.20, coroutines 1.11.0, JUnit 4.13.2.
Deviation: newest BOM (2026.12.00), core-ktx 1.19.x, lifecycle 2.11.x demand compileSdk 37, so those were pinned to the newest releases compatible with compileSdk 36 (BOM 2026.06.01 verified building; later BOMs 2026.08-2026.11 not tested).

Ran: assembleDebug BUILD SUCCESSFUL; testDebugUnitTest BUILD SUCCESSFUL (NO-SOURCE, no tests yet); assembleRelease -PversionName=0.1.0 -PversionCode=100 BUILD SUCCESSFUL (debug-signed fallback); release.ps1 -Version 0.1.0 -SkipPublish built routines-v0.1.0.apk (deleted afterwards). gh release create not run.

Skipped per rulings: keystore creation (R1), phone install (R2: pending device check), step 8 backup notice (keystore pending).

Notes: no build warnings seen in the greps; osmdroid will need INTERNET permission for tiles later, conflicting with the "no network permission" constraint (future task). Wrapper commit gradlew emitted LF->CRLF autocrlf warning. app/src/test holds a .gitkeep.

## Fix report (review finding: debug-signed publish)
Changes: scripts/release.ps1 now throws before building when -SkipPublish is not set and %USERPROFILE%\.routines\keystore.properties is absent. Gradle debug fallback kept. gradlew marked executable in git (update-index --chmod=+x).
Verified: `release.ps1 -Version 0.1.0` -> "ERROR: Signing key missing: C:\Users\Rahul\.routines\keystore.properties not found ... refusing to publish a debug-signed APK." (no build ran). `release.ps1 -Version 0.1.0 -SkipPublish` -> BUILD SUCCESSFUL, "Built ...routines-v0.1.0.apk (versionCode 100)" (APK removed afterwards).
