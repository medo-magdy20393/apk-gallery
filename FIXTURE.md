# Controlled-failure fixture (for T09 failure-path testing)

Purpose: prove the Esso Builder app surfaces a failed job/step correctly, using a
deliberately broken build on a throwaway branch. `main` must stay green.

## Procedure

1. Create a branch from `main` named `ci-fixture-fail`.
2. Add a scratch Kotlin file that cannot compile, e.g.
   `app/src/main/java/com/eslam/apkgallery/FixtureBroken.kt`:
   ```kotlin
   package com.eslam.apkgallery

   // Intentional compile error for CI failure-path testing. Do not fix; delete with the branch.
   val fixtureBroken: Int = "this is not an int"
   ```
3. Push the branch. The `Build Android Debug` workflow triggers on
   `ci-fixture-*` branches; the `Build debug APK` step fails.
4. In the Esso Builder app (T09), open the run and record: run URL, job id, the
   failed step name, and that the log tail shows the Kotlin compile error.
5. Delete the `ci-fixture-fail` branch. No fixture code ever lands on `main`.

## Evidence to record when executed

- Run URL / run id: _(pending first execution after publish)_
- Failed job / step: _(expected: build / Build debug APK)_
- App log-tail check (T09): _(pending)_
