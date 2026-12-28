# AGENTS.md

Notes for coding agents working in this repository. The user-facing documentation is
[README.md](README.md) (Chinese).

## Project

HyperPasskey: an LSPosed module that restores native Android behavior on Chinese HyperOS (the system
file picker and third-party passkey / password providers). It is a fork of
[freefrank/hypernative](https://github.com/freefrank/hypernative) and follows it through a daily sync.
The app still shows the upstream name, `HyperNative`.

- `src/pro/dotslash/hypernative/`:
  - `Hook.java`: libxposed entry point and all hooks (system_server, Settings, Security Center,
    Xiaomi scanner, SettingsProvider).
  - `App.java`: connection to the Xposed framework, which provides the shared preferences.
  - `Prefs.java`: preference keys. The UI writes them and the hooks read them, both through libxposed
    remote preferences.
  - `MainActivity.java`: settings page. `PasswordsActivity.java`: shortcut to the "Passwords and
    accounts" page of Settings.
- `META-INF/xposed/`: entry class, API versions and scope of the module.
- `build.sh`: builds and signs the APK without Gradle (`javac`, D8, `aapt`, pyaxml).
- `mkxml.py`: compiles the manifest and the resource XML files to binary XML.
- `tools/make_icons.py`: generates the icon layers in `res/drawable-nodpi/`.

## Package name

- The published package name is `top.lucas04.hyperpasskey`. Do not change it: installed copies could
  no longer be updated.
- The sources keep the upstream name `pro.dotslash.hypernative`. `build.sh` replaces it in a copy of
  the sources (`out/app`), which also covers files that upstream adds later. Do not rename it in the
  sources: the sync resolves conflicts in favor of upstream and could undo the rename without an error.
- Commands and documentation for users need the published name.

## Upstream sync

- `.github/workflows/sync_upstream.yml` rebases `main` onto upstream every day with `-X ours`, so
  upstream wins every conflict, and then force-pushes. Fetch before starting work, and keep changes to
  upstream files small.
- The same workflow file is used in the owner's other forks (PiliPlus, legado, legado-with-MD3,
  webrtc-turn). Keep it identical; configure it through repository variables (`UPSTREAM_*`).

## Building and verification

- `./build.sh` writes `out/hypernative.apk`. Tool paths come from environment variables, listed at the
  top of the script; `.github/workflows/build.yml` shows a complete set.
- CI builds every push to `main` and every pull request. Pushing a `v*` tag publishes a GitHub Release.
- Releases use the same signing key as Hyper eSIM, from the `KEYSTORE_BASE64` and `KEYSTORE_PASSWORD`
  secrets. Without them CI signs with a throwaway key, and such a build cannot update an installed copy.
  Never commit signing material or print it.
- A successful build does not show that the hooks work. That needs a HyperOS device; say clearly when
  a change has not been tested on one.
- When updating dependencies, use the latest stable versions, and Java LTS releases.

## Planned: Miuix migration

The UI is to move to Miuix, as in Hyper eSIM. It has not started: the current UI uses Android Views.
Do not start it as part of another task.

- Miuix is a Kotlin / Compose library, which `build.sh` cannot build. The migration needs a Gradle build
  first, including the package name replacement, signing, `META-INF/xposed` and CI.
- Use Hyper eSIM (`Lucas04-nhr/Hyper-eSIM`) as the reference for the build setup, the shared UI code
  (`probe/ui`) and the UI conventions in its `AGENTS.md`. Its code is under GPL-3.0 and partly comes from
  other projects: keep the notices of copied files and add them to `NOTICE`.
- After the migration:
  - Every page is written in Compose with Miuix components. Do not add Material 3.
  - Page state lives in model classes, not in the composables.
  - Use the system `Toast` for messages, and pull-to-refresh instead of refresh buttons.
  - Status colors follow SukiSU: green for working, red for not working.
- Keep UI code out of `Hook.java`, which runs inside system processes, and keep the preference keys so
  that users do not lose their settings.

## Licensing

- Upstream has no license. The AGPL-3.0 in `LICENSE` covers only the changes made in this fork. Do not
  describe the whole project as AGPL-3.0, and do not add license headers to upstream files.
- New source files of this fork start with `SPDX-License-Identifier: AGPL-3.0-or-later` and
  `Copyright (C) 2026 Lucas04-nhr`.
- List bundled third-party code in `NOTICE`.

## Git

- Never commit, amend, rebase or push without the user's explicit approval for that action. Propose
  the commit message first.
- Do not add `Co-authored-by` or AI attribution trailers.
- Commit messages: Conventional Commits in English (`feat:`, `fix:`, `ci:`, `docs:`).
- Remotes: `origin` is this fork, `upstream` is the original repository. Never push to `upstream`.

## Writing style

- Reply to the user in the language they use (usually Chinese).
- Code comments, commit messages and this file are in English. The README and the UI are in Chinese.
- No emoji in code, comments, docs or commit messages.
