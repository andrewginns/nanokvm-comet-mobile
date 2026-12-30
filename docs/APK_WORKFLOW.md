# APK workflow

[Default requests](../AGENTS.md#what-the-user-means) follow one cycle in
`andrewginns/nanokvm-comet-mobile` — **edit → Comet draft → feedback → publish both**.

| App | Helper argument | Package | Tag | Production lineage |
| --- | --- | --- | --- | --- |
| Comet | `-Target comet` | `org.cometkvm.mobile` | `comet-vX.Y.Z` | `release/comet/production-signing-lineage.json` |
| NanoKVM | `-Target nano` | `org.nanokvm.mobile` | `vX.Y.Z` | `release/production-signing-lineage.json` |

## Find the right source

- Use `git worktree list` to locate the existing `dist/<tag>-handoff.json`.
  Match it to the GitHub draft. If the verified APK matches the request, reuse it.
- For new work, fetch `origin/main` and use it as the default base. Compare
  both apps' latest public tags and any active candidate. If either app has
  newer changes, reconcile them with `origin/main` before tagging. Keep
  the fast build helper and cache configuration when combining changes.
- Preserve unrelated edits. Use a clean worktree with both
  `release/targets/<target>.properties` files and target-aware scripts.
  Before packaging, check `app/src/comet` and `app/src/nano` for overrides
  of shared resources, settings text and behavior.

## Choose checks by change

For an immediate APK request, let the evidence build cover the JVM cases it
already runs. Run a class separately when reproducing a bug or iterating on
a fix. The first check below is for development feedback.

| Change | First check |
| --- | --- |
| Documentation | Review links, commands and consistency. Skip Android builds. |
| Logic | Run the affected JVM tests. No emulator needed for pure logic. |
| Gestures or UI | Exercise the changed Comet interactions. Include keyboard docking only if keyboard or bar layout behavior is affected. |
| Shared or flavor-specific code | Compile or test the affected NanoKVM paths where behavior can differ. Expand device coverage for input safety, credentials, migrations, native media or appliance-specific changes. |

For a scroll change, start with
`./gradlew --dependency-verification=strict :app:testCometDebugUnitTest --tests '*ScrollJoystickTest'`.
On the emulator, select relevant `RemoteViewportAccessibilityInstrumentedTest`
methods to check hold, reversal, cancellation and release.

**Run the guarded build once per new release candidate.** It already runs protocol,
video and selected app JVM tests, lint, APK, bundle and benchmark assembly,
profile, dependency and SBOM checks. Skip separate full `test`, lint and
`verifyDeviceBuilds` runs around it. It excludes connected tests. Never skip
helper steps or substitute another flavor's evidence.

### Faster repeat builds

On the trusted build workstation, use `-FastLocal` for routine changes.
From the clean, tagged **two-app** worktree with JDK 21 and Android SDK set,
run the following once. Set `$tag` to the new annotated candidate tag.

```powershell
.\scripts\write-unsigned-release-evidence.ps1 -Target comet -SourceTag $tag -FastLocal `
    -JavaPath "$env:JAVA_HOME\bin\java.exe" `
    -BuildToolsPath "$env:ANDROID_HOME\build-tools\36.0.0"
```

This keeps `clean`, strict dependency verification and the full target task
list. Gradle runs up to six workers with a 6 GiB daemon heap. Both invocations
use local dependencies offline. A separate task cache under
`GRADLE_USER_HOME/caches/nanokvm-mobile-release-v1` reuses matching outputs
across trusted release worktrees. Remote task caching is disabled. The JVM
tests run afresh. Keep the Gradle home private to the trusted build account.

Offline lint may report fewer dependency update suggestions. Omit `-FastLocal`
for a dependency refresh, new dependencies, toolchain changes, an untrusted
task cache or a memory-constrained host. For a confirmed offline cache miss,
retry once without the switch. Investigate verification, lint or test failures
directly. Keep independent reproducibility checks uncached.

### Emulator checks

- Reuse one healthy disposable emulator for focused checks. Specify
  `adb -s <serial>`. Isolate debug installs from signed upgrades because they
  share package IDs. Never clear user data.
- Check boot completion, unlock, foreground focus, System UI dialogs and,
  for keyboard tests, the active IME and `show_ime_with_hard_keyboard`.
- Run one release build at a time. Start an emulator only when needed and
  keep UI tests away from compilation and R8. If the host is overloaded,
  pause only an idle emulator you started for this task.
- On timeout, capture focus, relevant logcat and the failed test. Fix any
  confirmed environment issue and retry only that case once at normal settings.
  Restore temporary settings. Investigate repeat failures. Report blocked
  checks honestly and keep required failures blocking. Never relax assertions
  or timeouts to obtain a pass.

## Stage a test APK

1. Verify the target's latest public APK against its published checksum, package
   and production certificate. Record that APK as `previousProduction`. Choose
   an unused version and code higher than the public and handed-out builds.
   Also check the prior draft upgrade if the user may have installed it.
2. Update target metadata, lineage and changelog. Freeze a clean commit under
   a local annotated or signed tag. Follow the selected tree's
   [Distribution](DISTRIBUTION.md) and [Testing](TESTING.md) instructions.
   Run the [evidence build](#faster-repeat-builds), review and hash its
   evidence, then run `scripts/sign-production-apk.ps1` with the external
   production key and preceding public APK. Pass the explicit target to both.
   The shorter `build-comet-device-test.ps1` skips the release evidence needed
   to publish the tested bytes. Reserve it for explicit throwaway tests.
3. Verify package, version, production signer, v2/v3 signatures, 16 KiB
   alignment, permissions, non-debuggable state and in-place upgrade.
   For local delivery, return the verified APK and checksum and stop here.
   For GitHub, upload both to an **unpublished draft** and keep new tags local
   until publication is authorized. Download both assets with authentication
   and compare their hashes with the local files.
4. Save the tag, commit, draft and asset IDs, safe URLs, version/code, package,
   APK and evidence hashes, signer, predecessor, checks and gaps in ignored
   `dist/<tag>-handoff.json`.
   Return the verified direct APK link first, then version/build, draft link,
   GitHub write-access requirement and what to try. Use GitHub's actual draft
   URLs. Never share tokens, signed redirects or private evidence.

## Publish on request

1. Match the user's pass to the draft, commit and APK hash. Recheck the public
   predecessor. Preserve the tested APK and its asset ID. If the bytes must
   change, stage a new candidate for testing. If a release is already public,
   verify it and resume only missing work.
2. Reuse or prepare NanoKVM from the same reviewed changes with its own
   version, tag, key, predecessor and guarded checks. For
   `scripts/verify-apk-upgrade.ps1 -Target nano`, pass `-ExpectedSignerSha256`
   from the production lineage. The default digest is for development.
3. Complete the [release checklist](RELEASE_CHECKLIST.md) for each app.
   Record actual device coverage and resolve product-specific blockers.
   Push only the agreed source tags, verify their commits and check every
   public asset against its digest. Publish separate releases. Use
   `--latest=false` for Comet to preserve NanoKVM's `/releases/latest` link.
4. Verify anonymous APK and checksum downloads, signatures and source links.
   Update both README entries and return both verified links, Comet first.
