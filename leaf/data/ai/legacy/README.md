# Legacy trained weights (pre-v39)

These ten files were trained under v38 card meanings. They have no v39 identity header, and every learned loader rejects them. They are kept for provenance only; nothing reads them by default. Staged for deletion; git history keeps them either way.

- `4p/`: the former `data/ai/4p` policies.
- `2p/`: the Compost replay study weights (`*-original-compost`), still the default of the historical Compost replay tools.

Fresh v39 weights come from the trainers, which start from zero weights (see `doc/rules/V39_01_MIGRATION.md`).
