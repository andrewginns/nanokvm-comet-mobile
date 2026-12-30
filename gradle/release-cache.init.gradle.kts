// Loaded only by the guarded -FastLocal build. Keep ordinary development and
// remote task outputs out of the cache shared by trusted release worktrees.
settingsEvaluated {
    buildCache {
        local {
            directory = gradle.gradleUserHomeDir.resolve("caches/nanokvm-mobile-release-v1")
        }
        remote?.isEnabled = false
    }
}

beforeProject {
    tasks.withType<Test>().configureEach {
        outputs.doNotCacheIf("Collect fresh JVM results for each release candidate") { true }
    }
}
