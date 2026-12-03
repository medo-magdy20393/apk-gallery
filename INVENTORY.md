# apk-gallery — clean source inventory (T02)

| File | Bytes |
|---|---:|
| `.gitignore` | 475 |
| `FIXTURE.md` | 1164 |
| `README.md` | 575 |
| `build.gradle.kts` | 141 |
| `gradle.properties` | 113 |
| `gradlew` | 8774 |
| `gradlew.bat` | 2894 |
| `settings.gradle.kts` | 330 |
| `.github/workflows/build-android-debug.yml` | 2714 |
| `app/build.gradle.kts` | 916 |
| `app/src/main/AndroidManifest.xml` | 994 |
| `app/src/main/java/com/eslam/apkgallery/DetailActivity.kt` | 776 |
| `app/src/main/java/com/eslam/apkgallery/GalleryAdapter.kt` | 1201 |
| `app/src/main/java/com/eslam/apkgallery/MainActivity.kt` | 1479 |
| `app/src/main/res/drawable/ic_launcher_foreground.xml` | 643 |
| `app/src/main/res/layout/activity_detail.xml` | 656 |
| `app/src/main/res/layout/activity_main.xml` | 322 |
| `app/src/main/res/layout/item_tile.xml` | 718 |
| `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` | 270 |
| `app/src/main/res/values/ic_launcher_background.xml` | 121 |
| `app/src/main/res/values/strings.xml` | 233 |
| `app/src/main/res/values/themes.xml` | 145 |
| `gradle/wrapper/gradle-wrapper.jar` | 43705 |
| `gradle/wrapper/gradle-wrapper.properties` | 250 |

**Total: 69609 bytes across 24 files.**

- No file exceeds 50 MB (largest file is the Gradle wrapper JAR, ~44 KB).
- No T02-excluded file is present (no media, no build output, no local.properties, no keystores/credentials, no google-services.json).
- All four Gradle wrapper files are tracked: `gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.jar`, `gradle/wrapper/gradle-wrapper.properties`.
- Versions: Gradle 8.13, AGP 8.7.3, Kotlin 2.0.21, JDK 17, compileSdk/targetSdk 35, minSdk 26, applicationId `com.eslam.apkgallery`.
- Provenance: clean minimal scaffold authored for the Esso Builder plan (owner's original PC checkout was unavailable); the CI/signing contracts are unaffected if the owner later swaps in the original project sources.
