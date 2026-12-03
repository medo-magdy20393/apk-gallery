# Signing setup — owner runbook (Phase 0 gate G0.3)

Everything on this page is done **by the owner, on the owner's PC**. Never create
keystores or passwords anywhere else, and never paste key material or passwords
into chat, tickets, issues, or commits.

## 1. Create the apk-gallery release keystore (PC only)

```bat
keytool -genkeypair -v -keystore apk-gallery-release.jks -alias apk-gallery ^
  -keyalg RSA -keysize 2048 -validity 10000
```

Use a strong password you store in your password manager. The same keystore signs
every future release — if it is lost, the app can never be updated in place.

## 2. Back it up twice + prove a restore

- Copy `apk-gallery-release.jks` to **two** separate backup locations.
- Prove one backup restores: copy it back to a scratch folder and run
  `keytool -list -v -keystore <restored-copy>` — it must list the cert.

## 3. Get the public SHA-256 fingerprint (safe to share)

```bat
keytool -list -v -keystore apk-gallery-release.jks -alias apk-gallery
```

Copy the `SHA256:` fingerprint value. This public fingerprint becomes the
`EXPECTED_CERT_SHA256` repository variable and is also what the Esso Builder app
verifies on the phone (T11/T12). The fingerprint is public; the keystore and its
passwords are not.

## 4. Create the GitHub `release` environment

Repo → Settings → Environments → New environment: `release`

- Deployment branches: **only `main`** (the exact default branch).
- Required reviewers: leave **disabled** for the phone flow; make sure
  **Prevent self-reviews** stays **OFF**.
- Environment secrets (Settings → Environments → release → Add secret):
  - `ANDROID_KEYSTORE_B64` — the keystore file encoded:
    `certutil -encode apk-gallery-release.jks keystore.b64` (Windows) and paste
    the base64 body (or `base64 -w0 apk-gallery-release.jks` on Linux).
  - `ANDROID_KEYSTORE_PASSWORD`
  - `ANDROID_KEY_ALIAS` — `apk-gallery`
  - `ANDROID_KEY_PASSWORD`
- Environment variable: `EXPECTED_CERT_SHA256` = the fingerprint from step 3.

## 5. Done criteria (G0.3 evidence)

- [ ] Keystore created on the PC; two backups exist; restore test passed.
- [ ] Public SHA-256 fingerprint recorded (it goes in the Phase 0 checklist).
- [ ] `release` environment exists, restricted to `main`, 4 secrets + 1 variable set.
- [ ] First signed CI build produces an APK whose `apksigner verify --print-certs`
      fingerprint matches `EXPECTED_CERT_SHA256`.

Until then, the `Build Android Release` workflow **fails closed at the sign job**
— that is intentional. The unsigned build job still proves `assembleRelease`.
