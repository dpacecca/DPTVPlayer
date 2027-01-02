# AGENTS.md — binding for all agents

DPTVPlayer (personal OwnTV fork, TV + Sports). Language with the user: English.
Keep answers short, no emojis, no superlatives. Facts instead of assumptions.

## 1. Reading order (required before every task)

1. This file.
2. `docs/INDEX.md` — the documentation map; read only the file linked there.
3. Only then touch code.

`HANDOFF.md` is no longer a knowledge store, only a status pointer.
New knowledge belongs in `docs/`, never in `HANDOFF.md` or in the root.

## 2. Naming freeze (decided, not negotiable)

- What the user sees is **DPTVPlayer**: `applicationId tv.dptv.player`
  (`app/build.gradle.kts`), `app_name`, the `dptv://` scheme, branding.
- The package **tv.own.owntv** stays frozen: Kotlin packages,
  `android.namespace`, core group `tv.own.owntv`. Classes, files, stored data
  and backups use DPTV names.
- `core/migrate/LegacyNames.kt` moves data stored under the old names. Never
  remove it, and never rename a stored name without adding it there.
- Still named OwnTV on purpose: external services (`tmdb.owntv.me`, `x-owntv-*`
  headers, the OpenSubtitles proxy), the `libmpv` artifact, WorkManager work
  names, `owntv://` alarm URIs, TV home ids and copyright notices.
- No renaming of packages or the core group without an explicit request from
  the user. The reasons are in `docs/BRANDING.md`.
- New user-visible text goes in as `sport_*` in `res/values/strings.xml` +
  `values-de/`.

## 3. Documentation rules

- Root `.md` files other than `README.md` / `CHANGELOG.md`: forbidden.
  New documentation only under `docs/` + an entry in `docs/INDEX.md`.
- Old material worth keeping goes to `docs/archive/`, never delete it.
- Every documentation file: a one-sentence purpose and a status date at the top.
- Observe the status in `docs/INDEX.md`: `aktiv` (active) vs. `archiv` (archived).

## 4. Toolchain (Windows PowerShell)

- JDK: `$env:JAVA_HOME="C:\Users\<user>\OwnTV\tools-setup\jdk17-portable\jdk-17.0.11+9"`
- SDK: `$env:ANDROID_HOME="C:\Users\<user>\Android\Sdk"`
- Run the i18n gate with `tools-setup\python-embed\python.exe`, never the Python on PATH:
  `tools/i18n/check_hardcoded_strings.py verify --bootstrap`
  (app here, core in `OwnTV_Core-main/`).
- Classify new Kotlin literals (`classify-safe`) or move them to
  `strings.xml`; clean up deleted ones with `prune-safe`.
- Every `Text(..., maxLines = N)` needs `overflow = TextOverflow.Ellipsis`
  (`tools/i18n/check_text_overflow.py`).

## 5. Gates (green before every push/release)

- `:app:assembleStandardDebug` + `:app:assembleX86_64Debug`
- `:app:testStandardDebugUnitTest`
- `lintStandardDebug` (`abortOnError = true`)
- i18n `verify --bootstrap` in the app AND core repository
- Core path: `owntv.corePath=C:/Users/<user>/OwnTV/OwnTV_Core-main`
  in `C:\Users\<user>\.gradle\gradle.properties` (composite build).
  Never touch `~/.gradle/gradle.properties`.

## 6. Prohibitions

- No secrets/tokens on disk or in URLs. GitHub authentication only with
  `-c http.extraHeader=Authorization: Basic <base64(x-access-token:TOKEN)>`.
- Do not commit build artefacts (APK, ZIP, `build/`, `tools-setup/`,
  `OwnTV_Core-main/` — see `.gitignore`).
- Do not commit real provider credentials in logs or documentation.
- No `Unit` dispose that kills the running player
  (see `docs/SPORT-HUB.md`: the `stopPreview` trap on the fullscreen switch).
- Never reintroduce the guide discovery guard (`out.size < CandidateCap`
  before the EPG path) — details in `docs/SPORT-HUB.md`.

## 7. Releases after every merge (user rule, 2026-10-14)

- Releases are manual: the user runs Actions → *Android CI* → *Run workflow* on `master` with input
  `release=<choice>` (patch/minor/major). The workflow bumps the newest `vX.Y.Z` tag, builds
  the signed APKs and publishes the GitHub Release (it creates the tag; agents cannot push tags).
- Agents do not automatically ask for or trigger releases — releases are user-initiated only.

## 8. Follow every merge and build through (user rule, 2027-01-02)

After each merge, and for each build it starts: check every 5 minutes, fix any
errors and keep retrying until released. Do not stop at the first failure.
This covers GitHub checks and the Gitea builds on git.pacecca.com.

## 9. Gitea is primary (user rule, 2027-01-02)

- Branches, pull requests, merges, builds and releases happen in Gitea
  (`git.pacecca.com/damian/...`).
- GitHub is the backup: the Gitea workflows sync `master` to it. Do not push
  branches, open pull requests or merge on GitHub.
- APK releases are still copied to `DPTVPlayer-releases` on GitHub, which the
  in-app updater reads.
