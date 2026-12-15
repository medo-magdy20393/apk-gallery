# Signing setup — owner runbook (Phase 0 gate G0.3)

Everything on this page is done **by the owner, on the owner's PC**. Never create
keystores or passwords anywhere else, and never paste key material or passwords
into chat, tickets, issues, or commits.

The `Build Android Release` workflow builds an **unsigned** release APK in an
unprivileged job and signs it in a separate `release`-environment job. Release
signing is deliberately **not** done in Gradle; the isolated sign job uses
`apksigner` and hard-fails if the resulting certificate does not match the
approved production certificate. There is no debug-key fallback in that chain.

## 0. Preserve the existing production key

This app already has a production release certificate — the one used by the
successful release run `49539490711` and recorded by the downstream Esso Builder
approved target as the public SHA-256 fingerprint:

```
D5:CE:4F:1D:EC:DE:D3:43:AA:72:0A:F5:68:7F:FE:80:77:F9:0F:C2:AE:2C:F0:9B:61:00:38:DA:1C:78:AE:56
```

**Do not generate a new keystore or rotate the key.** Updating an installed app
in place requires the exact same certificate. The steps below are for the owner's
PC only, and are needed only if the existing keystore must be re-created from a
verified backup on a fresh machine.

## 1. Keep the apk-gallery release keystore safe (PC only)

The original runbook created the key outside the repo with:

```bat
keytool -genkeypair -v -keystore apk-gallery-release.jks -alias apk-gallery ^
  -keyalg RSA -keysize 2048 -validity 10000
```

Use the existing keystore and its existing alias. The alias is passed to CI as
`ANDROID_KEY_ALIAS`; changing it without changing the key/certificate is fine,
but generating a new key is not.

## 2. Keep two backups and prove a restore

- Keep `apk-gallery-release.jks` in **two** separate backup locations.
- Prove one backup restores: copy it back to a scratch folder and run
  `keytool -list -v -keystore <restored-copy> -alias <alias>` — it must list the
  same certificate and fingerprint as step 3.

## 3. Verify the public SHA-256 fingerprint (safe to share)

```bat
keytool -list -v -keystore apk-gallery-release.jks -alias <alias>
```

The `SHA256:` value must match the fingerprint in step 0. That public
fingerprint is the `EXPECTED_CERT_SHA256` repository variable and is also what
Esso Builder verifies on the phone. The fingerprint is public; the keystore and
its passwords are not.

## 4. Keep the GitHub `release` environment configured

Repo → Settings → Environments → `release`:

- Deployment branches: **only `main`** (the exact default branch).
- Required reviewers: leave **disabled**; keep **Prevent self-reviews OFF**.
- Environment secrets:
  - `ANDROID_KEYSTORE_B64` — base64 of the existing keystore file
    (`certutil -encode apk-gallery-release.jks keystore.b64` on Windows, or
    `base64 -w0 apk-gallery-release.jks` on Linux; paste only the body).
  - `ANDROID_KEYSTORE_PASSWORD`
  - `ANDROID_KEY_ALIAS`
  - `ANDROID_KEY_PASSWORD`
- Environment variable: `EXPECTED_CERT_SHA256` — the fingerprint from step 3 /
  step 0, never a newly created key's fingerprint.

## 5. Release contract (for the owner's records)

- Application ID: `com.eslam.apkgallery` for the production release. The Kotlin
  namespace stays `com.apkgallery`, and debug/dev builds keep `com.apkgallery`
  as their application ID so existing debug installs are not disrupted.
- Version: display name `2.0.0`. CI version code is
  `1000 + GITHUB_RUN_NUMBER * 100 + GITHUB_RUN_ATTEMPT`, with
  `GITHUB_RUN_ATTEMPT < 100` enforced so codes stay monotonic and unique. The
  build job verifies the unsigned APK's application ID, version code and version
  name with `apkanalyzer` before anything is signed.
- The signed APK, `build-info.json`, and a ZIP containing both files at its root
  are uploaded as the signed artifact. Optional GitHub Release publishing is
  limited to the default branch and adds the same ZIP asset so Esso Builder can
  verify it; the raw APK and raw `build-info.json` assets remain published too.
- The sign job downloads the exact artifact by ID, hard-fails on unsigned
  SHA-256 mismatch and on certificate mismatch, and deletes key material in an
  `if: always()` step.

## 6. Done criteria (G0.3 evidence)

- [x] Existing production keystore retained (successful signed run `49539490711`
      proves the key and environment are configured). Keep two backups and the
      restore test current on the owner's PC.
- [x] Public SHA-256 fingerprint recorded by the downstream approved target and
      matched by `EXPECTED_CERT_SHA256`.
- [x] `release` environment restricted to `main`, 4 secrets + 1 variable set.
- [ ] First signed CI build produces an APK whose `apksigner verify --print-certs`
      fingerprint matches `EXPECTED_CERT_SHA256`.

Until the last box is checked, the `Build Android Release` workflow **fails
closed at the sign job** — that is intentional. The unsigned build job still
proves `assembleRelease`.
