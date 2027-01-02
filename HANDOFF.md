# HANDOFF — status pointer only (as of 2026-10-14)

> This file is not a knowledge store. Binding: `AGENTS.md` + `docs/INDEX.md`.
> New knowledge belongs in `docs/`, never here.

## Where to find what

- Rules/gates/prohibitions: `AGENTS.md`
- Documentation map: `docs/INDEX.md`
- Building/emulator/box: `docs/BUILD.md`
- Architecture: `docs/ARCHITECTURE.md`
- Naming freeze + brand: `docs/BRANDING.md`
- Sports Hub + matching: `docs/SPORTS_HUB.md` (details: `sport-hub-plan.md`, `sport-channel-matching.md`)
- i18n: `docs/i18n-gate.md`
- Release/signing: `docs/RELEASE.md`

## Status

- 2026-10-14: DPTVPlayer set up as a standalone project (repo `dpacecca/DPTVPlayer`).
  The core library is in `core-lib/` (composite build, no external Maven any more except libmpv).
  Rugby Union (25 competitions) + Rugby League (NRL) in the Sports Hub. Its own icon/banner/wordmark
  from `tools/brand/make_dptv_brand.py`. No release yet, no signing keystore of its own.
