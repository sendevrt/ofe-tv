# Release Signing & Distribution Guide

OFE TV supports both **local release signing** (via a gitignored `keystore.properties` file) and **automated GitHub Actions releases** (via repository secrets).

> [!CAUTION]
> Never commit `*.jks`, `*.keystore`, or `keystore.properties` to Git. All three are listed in `.gitignore`. Keep a secure offline backup of your release keystore — Android requires the same signing key to install upgrades over an existing version.

---

## 1. Local Release Signing

Create a `keystore.properties` file in the repository root (already gitignored):

```properties
storeFile=ofe-tv-release.jks
storePassword=YOUR_STORE_PASSWORD
keyAlias=ofe-tv-release
keyPassword=YOUR_KEY_PASSWORD
```

Then build the signed, R8-minified release APK:

```bash
./gradlew assembleRelease
```

Output: `app/build/outputs/apk/release/app-release.apk`

---

## 2. Automated GitHub Releases Signing

To have GitHub Actions automatically sign and publish `ofe-tv-vX.Y.Z.apk` + `SHA256SUMS.txt` whenever you push a `v*` tag:

1. Base64-encode your local keystore (macOS):
   ```bash
   base64 -i ofe-tv-release.jks | pbcopy
   ```
2. In your GitHub repository, go to **Settings → Secrets and variables → Actions** and add these repository secrets:
   - `OFE_TV_KEYSTORE_BASE64` — the base64 output copied above
   - `OFE_TV_KEYSTORE_PASSWORD` — your keystore password
   - `OFE_TV_KEY_ALIAS` — e.g. `ofe-tv-release`
   - `OFE_TV_KEY_PASSWORD` — your key password
   - `OFE_TV_POSTHOG_API_KEY` *(optional)* — your PostHog project API key (`phc_...`); all events automatically include `system = "ofe-tv-android"`
   - `OFE_TV_POSTHOG_HOST` *(optional)* — defaults to `https://us.i.posthog.com` (set `https://eu.i.posthog.com` for EU Cloud or your self-hosted URL)
   - `OFE_TV_SENTRY_DSN_ANDROID` *(optional)* — Sentry Client Key (DSN) from your `ofe-tv-android` project (Android Mobile + TV)
   - `OFE_TV_SENTRY_DSN_DESKTOP` *(optional)* — Sentry Client Key (DSN) from your `ofe-tv-desktop` project (macOS + Windows)
   - `SENTRY_AUTH_TOKEN` *(optional)* — Sentry Org Auth Token (`project:releases`, `project:write`, `org:read`) to auto-upload Android R8/ProGuard mappings on release builds
   - `SENTRY_ORG` *(optional)* — your Sentry organization slug
   - `SENTRY_PROJECT_ANDROID` *(optional)* — defaults to `ofe-tv-android`
3. Merge or push your changes to `main` — both GitHub Actions workflows (`build-apk.yml` and `build-desktop.yml`) trigger **exclusively on pushes to `main`**, automatically read the version from `app/build.gradle.kts` / `desktop/build.gradle.kts`, and publish/attach all three platform installers (`ofe-tv-vX.Y.Z.apk`, `ofe-tv-vX.Y.Z-macos.dmg`, `ofe-tv-vX.Y.Z-windows.msi`) to GitHub Release `vX.Y.Z`.

The in-app updater (**Settings → App Updates**) automatically checks `https://api.github.com/repos/sendevrt/ofe-tv/releases/latest` and downloads the attached `.apk`.

---

## 3. One-Command Local Release (Bypass GitHub Actions Queue)

If GitHub Actions hosted runners are backed up, you can build and publish the signed Android APK + macOS `.dmg` directly from your Mac in one command:

```bash
./scripts/release-local.sh          # auto-detects versionName (e.g. v1.3.4)
# or specify an explicit tag:
./scripts/release-local.sh v1.3.4
```

This runs tests, builds the signed Android release APK and macOS `.dmg`, generates `SHA256SUMS.txt`, and creates/updates the GitHub Release via `gh`. On a Windows machine, you can build and attach the `.msi` to the same release with:

```powershell
.\gradlew.bat :desktop:packageMsi
gh release upload v1.3.4 desktop\build\compose\binaries\main\msi\*.msi --clobber
```
