# Comet Mobile and NanoKVM Mobile

**Test on Comet. Publish both apps.** Comet is the primary platform.
Implement shared behavior once and preserve NanoKVM's smaller feature set.
Check flavor-specific resources and capabilities before describing changes.

## What the user means

| Request | Default action |
| --- | --- |
| Make a change | Implement and run focused checks. Keep it local unless delivery was requested. |
| Build a test APK | Build one production-signed **Comet** update. For GitHub delivery, stage an unpublished draft and return the verified direct download first. |
| Adjust it after a test | Continue the GitHub test cycle. For changed bytes, give Comet a fresh version, code and draft. Defer NanoKVM packaging. |
| Works great | Record a pass for the identified test APK, normally Comet. Leave it in draft unless publication was requested or already authorized on success. |
| Publish the release | Promote the exact tested Comet APK. Ship NanoKVM from the same reviewed changes. Verify both releases without asking the user to choose again. |

Explicit targets and local-only requests override these defaults. For routine
shared changes one Comet phone pass suffices. Report actual checks and gaps
for each app. Never infer a NanoKVM hardware pass.

## Before app changes or APK delivery

- Use `andrewginns/nanokvm-comet-mobile` even if an older release guide
  names the former NanoKVM-only repository. Check the active handoff and both
  products' release tags first. This checkout and `main` can lag the shared
  source. Work in a clean worktree with both `release/targets/*.properties`
  files. Preserve unrelated edits and frozen candidates.
- Follow the [APK workflow](docs/APK_WORKFLOW.md) for source selection, test
  scope, emulator recovery, signing, draft handoff and publication. Run the
  guarded build once per new signed candidate. Use `-FastLocal` on this
  trusted workstation with cached dependencies. Avoid duplicate suites and
  timing UI tests against a busy release build.

## NanoKVM development APKs only when explicitly requested

- Never hand off an APK built with Gradle's ambient JVM-home debug keystore.
  Sandboxed builds can silently select a different identity from Android Studio
  or the interactive Windows account.
- Previously shared development APKs for `org.nanokvm.mobile` use certificate
  SHA-256
  `7F2E5128EB089159536803992E381AA830D0E7A2D9601FAC0048E3821EA02746`.
  Configure its private keystore outside the repository; never commit or copy
  the keystore into the workspace.
- The dedicated `development` variant uses package
  `org.nanokvm.mobile.development`, launcher name `NanoKVM Mobile Dev`, a `-dev`
  version suffix, and the same established development certificate. It is
  release-derived and non-debuggable. It installs alongside the original app
  with its own profiles, certificate pins, and protected credentials.
- Build a shareable development update with
  `scripts/build-development-update.ps1 -Variant Development`. It requires the
  actual preceding APK, explicitly supplies the local key, and runs
  `scripts/verify-apk-upgrade.ps1` against that artifact. Its default `Debug`
  variant remains available for legacy `org.nanokvm.mobile` development updates.
- Only the dedicated development package may use `-FirstInstall` to establish
  its initial `0.3.13-dev`/code `20` baseline at the canonical output path without
  a preceding APK. This is a separate installation, not an upgrade or signing-key
  migration of the original app. Retain the handed-off
  baseline APK; subsequent development updates require it as `-PreviousApk`.
- The builder must reject keystores inside the repository and must not overwrite
  an existing versioned output with different bytes. Changed distributable bytes
  require a higher `versionCode` and a new output path.
- Before handoff, verify all of the following: package is
  `org.nanokvm.mobile.development` for the dedicated variant or
  `org.nanokvm.mobile` for legacy debug updates, the signer is the established
  development certificate, and the candidate `versionCode` is strictly greater
  than the preceding APK (except an explicit dedicated-package first install).
- Any ambient or sandbox-generated debug certificate that does not match the
  established SHA-256 above is not update-compatible and must not be used for a
  handoff artifact.
- Do not suggest uninstalling to bypass a signature mismatch without clearly
  stating that uninstalling removes profiles, certificate pins, and protected
  credentials. There is no Android manifest or Gradle workaround for a lost
  signing key.
- This development lineage is not a production signing identity. A public
  binary release still requires the protected release-signing and provenance
  process in `docs/DISTRIBUTION.md` and `docs/RELEASE_CHECKLIST.md`.
- Never commit or expose a `.jks`, `.keystore`, password, token, private key, or
  private release evidence. Guarded helpers may create ignored evidence under
  `dist/`; keep it private and out of commits and public release assets.
