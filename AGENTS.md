# AGENTS.md

Notes for coding agents working in this repository. The user-facing documentation is
[README.md](README.md) (Chinese).

## Project

Hyper Passkey: an LSPosed module that restores native Android behavior on Chinese HyperOS (the system
file picker and third-party passkey / password providers). It started as a fork of
[freefrank/hypernative](https://github.com/freefrank/hypernative) and no longer syncs with it
automatically. The displayed name is `Hyper Passkey`; the log tag is still `HyperNative`.

- `src/pro/dotslash/hypernative/`: `Hook.java` (libxposed entry point and all hooks: system_server,
  Settings, Security Center, Xiaomi scanner, SettingsProvider) and `Prefs.java` (preference keys. The UI
  writes them and the hooks read them, both through libxposed remote preferences).
- `res/`: icons and shortcuts. The icons of the app and of the passwords shortcut are vector layers
  (`res/drawable/ic_launcher_*.xml`, `ic_passwords_*.xml`) in the system dynamic colors.
- `META-INF/xposed/`: entry class, API versions and scope of the module. With
  `staticScope=true` users can turn each app in `scope.list` on or off, but cannot add others. A newly
  hooked app must be added to that list.
- `buildSrc/`: copies the three folders above to `out/upstream` with the published package name, and
  fills in the hook fingerprint.
- `app/`: the app (Compose with Miuix), updates, strings and unit tests.
- `ui/`: UI code shared with Hyper eSIM (its `probe/ui`), with the package name unchanged.

## Package name

- The published package name is `top.lucas04.hyperpasskey`. Do not change it: installed copies could
  no longer be updated.
- `src/`, `res/` and `META-INF/` keep the upstream name `pro.dotslash.hypernative`, so that upstream
  commits can still be picked by hand. The build replaces it in the copy.
- Commands and documentation for users need the published name.

## Hooks and restarts

- Updates that only change the UI must not ask for a restart. The build hashes the code of `Hook`, of every
  app class it uses, and `META-INF/xposed/`. The hooks in system_server return this fingerprint to the
  app (`HOOK_PRINT_KEY`), which compares it with its own in `ModuleStatus`.
- Keep UI code out of `Hook.java`, which runs inside system processes. A class that `Hook` uses becomes part
  of the fingerprint, so do not let it use classes that change with the UI.
- The troubleshooting page reads the hook results from the log (`HookLog.java`). Keep the format of the
  messages in `Hook.java`: `<process>: <name> hooks=<count>` and `<process>: <name> hook failed`.
- Keep the preference keys, so that users do not lose their settings.

## UI

- Every page is written in Compose with Miuix components. Do not add Material 3.
- Page state lives in model classes (`MainUiState`), not in the composables.
- Use the system `Toast` for messages, and pull-to-refresh instead of refresh buttons.
- Status colors follow SukiSU: green for working, red for not working.
- All visible text is in `app/src/main/res` in four languages: `values` (English), `values-zh`,
  `values-b+zh+Hant` and `values-ja`. Change them together.

## First run and agreement

- `Onboarding.java` holds the first-run pages and the legal and privacy statement, shown by
  `OnboardingActivity` (first launch) and `LegalActivity` (About page). Keep the statement true: change it in
  all four languages when the app reads, stores or sends other data or needs other permissions, and raise
  `STATEMENT_VERSION` when users have to agree again.
- Make no network request before `Onboarding.isAccepted`.
- Agreeing needs scrolling to the end and typing the code (`AgreementCode`), which appears after 10 seconds.
- `Onboarding.withdraw` turns all switches off through the remote preferences, so it needs neither root nor a
  restart. `Onboarding.restoreFeatures` brings them back after the user has agreed again.
- For tests, seven taps on the first text of the statement in `LegalActivity` open the first-run pages with the
  code and keep the saved agreement.

## Local builds

- Do not build or test locally unless the user explicitly asks for it. This covers every Gradle task,
  including unit tests. Permission for one build does not cover later ones.
  Otherwise, stop at the edits, say clearly that the change has not been built or tested, and leave it to CI.
- Do not download or install a toolchain (JDK, Gradle, Android SDK packages, container images) without asking
  first, not even into a temporary folder.
- The build number follows the same rule as CI: the highest `refs/build-number/<number>` on `origin`
  plus one, the number that CI would take for the next commit. Read it, but never create the ref locally:

  ```sh
  git ls-remote origin 'refs/build-number/*' | sed 's|.*/||' | sort -n | tail -n 1
  ```

  Pass the next number in `BUILD_VERSION_CODE`.
- The version name of a local build always ends in `-debug`, never in `-nightly` or `-stable`.
  `app/build.gradle.kts` does not do this yet: it adds `-nightly` outside CI too. Before the first
  local build, make it add `-debug` when `GITHUB_ACTIONS` is not `true`, and let `Versions.java` accept that
  suffix and treat it like a nightly, because the update check rejects it now. HyperBackport has both changes.
- Name a copy of the APK `HyperPasskey-v<version>-debug.<number>.apk`, such as
  `HyperPasskey-v2.0.1-debug.1009.apk`.
- Sign local builds, debug builds included, with the release key, so that they can replace an installed CI
  build. Gradle reads it from `signing.*` in `local.properties`, which Git ignores. Without these entries it
  falls back to the debug key: stop and tell the user instead. Never commit or print signing material.

## Building and verification

- `gradle :app:testDebugUnitTest :app:assembleRelease` with JDK 21 and the Gradle version in `nightly.yml`.
  See "Local builds" before running it.
- `.github/workflows/nightly.yml` is the only workflow. It builds nightlies for pushes and once a day, and
  a stable GitHub Release for a version tag. Nightlies are workflow artifacts, not Releases.
- `versionName` in `app/build.gradle.kts` is the next stable version and always has three numbers. Raise it
  after each release. Do not change the APK names: the update check (`Versions.java`) reads them.
- nightly.link only serves zip artifacts, so CI uploads the APK and its SHA-256 in a zip of the same name
  (`UpdateArchive.java` unpacks it). Releases contain the bare APK.
- Add user-visible changes to `CHANGELOG.md` and its three translations. The update dialog shows them.
- Builds use the same signing key as Hyper eSIM, from the `KEYSTORE_BASE64` and `KEYSTORE_PASSWORD`
  secrets. Never commit signing material or print it.
- A successful build does not show that the hooks work. That needs a HyperOS device; say clearly when
  a change has not been tested on one.
- When updating dependencies, use the latest stable versions, and Java LTS releases. Miuix is a release
  candidate, the same as in Hyper eSIM.

## Licensing

- Upstream has no license. The GPL-3.0 in `LICENSE` covers only the changes made in this fork. Do not
  describe the whole project as GPL-3.0, and do not add license headers to upstream files.
- New source files of this fork start with `SPDX-License-Identifier: GPL-3.0-or-later` and
  `Copyright (C) 2026 Lucas04-nhr`.
- Files copied from Hyper eSIM keep their headers (GPL-3.0-or-later and others). List bundled third-party
  code in `NOTICE`.

## Git

- Never commit, amend, rebase or push without the user's explicit approval for that action. Propose
  the commit message first.
- Do not add `Co-authored-by` or AI attribution trailers.
- Commit messages: Conventional Commits in English (`feat:`, `fix:`, `ci:`, `docs:`).
- Remotes: `origin` is this fork, `upstream` is the original repository. Never push to `upstream`.

## Writing style

- Reply to the user in the language they use (usually Chinese).
- Code comments, commit messages and this file are in English. The README is in Chinese.
- No emoji in code, comments, docs or commit messages.
