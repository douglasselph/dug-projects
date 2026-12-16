# A03 protected-boundary guard · retired 16 Dec 2026

The A03 guard (`bin/a03_verify_boundaries.py`, its test, and `doc/tools/a03_accept_reviewed.py`) compared protected files (mechanics, card data, learned policies, research launchers) with `PROTECTED_BASELINE.json`. That baseline predates the v39 migration, so the guard flagged every v39 engine change and could no longer separate intended changes from accidental ones.

The designer retired it in task R-04 (see `TASKS.md` and `doc/rules/V39_01_MIGRATION.md`). The files in this folder are kept as history. Recover the tools from git history (they are present at commit `4351cf78`, for example) if a boundary guard is ever needed again.

What now guards these surfaces:
- the permanent `CardEffectReadiness` full-game guard;
- the catalog digest in `ResearchIdentity` (Kotlin) and the research provenance in `bin/lib/research_ruleset_provenance.py`;
- run identity recorded and enforced in study outputs (R-03);
- the unit, integration, simulation and Python test suites.
