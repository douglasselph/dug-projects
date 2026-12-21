# Publishing research evidence and handing off source

Run from leaf/ on Ubuntu with Bash, GNU tar, coreutils and Python 3.10+. These tools do not run games, change players, stage files, push to Git or delete working evidence. Publishing means copying selected evidence into the repository for review. It never changes the player registry or the assessment of a study.

## First use on the December 21 checkout

1. Stop writers. Complete a checkpoint if needed. Inspect the contents for private paths or secrets before sharing. Run `scripts/archive_output`. It writes a timestamped folder under ~/leaf-research-archives/ or an external directory passed as its only argument, compares the tarball to live files and verifies a SHA-256 sidecar. An error means keep the originals. Store a second independent copy. From a backup folder use `sha256sum -c SHA256SUMS` and test restoration into an empty directory. Symlinks are preserved as links, not copies of external targets.
2. Run `scripts/publish_results pg06 --dry-run` then `scripts/publish_results pg06`. This requires all six nonempty files from output/pg06-buy/. It copies train/eval logs for both runs and probe.weights. It checks bounded.weights against the pinned LB-v39-02-A artifact and records a reference instead of duplicating it. Review the logs for completeness. Checksums cannot establish that a training run finished correctly.
3. Run `scripts/publish_results verify` and `scripts/publish_results list`. The latter is a JSON index derived from the versioned manifests. A zero count means no publications were found. Expect the PG-06 entry before retiring that run. Review `git status --short --untracked-files=all -- scripts data/research/2p/results`. Check ignore rules for scripts, logs and weights. Only add reviewed paths. If necessary, use git check-ignore -v and narrowly scoped exceptions or git add -f for those specific files. Verify in a clean checkout after committing. A source package includes local files even when Git ignores them.
4. Inspect the older output/r20-pipeline and output/r20b-buy logs and weights. They document earlier buyers and may be worth retaining as historical evidence. The current frozen roster does not need these folders. Keep them in the backup or publish selected files with explicit provenance. The December smoke results are diagnostics. Historical output/ai and frozen-policy-candidates can contain unique training work.
5. Only after backup, verification and review, move output/ aside outside the checkout and create an empty output/. Check normal workflows and any jobs that resume by path. Restore needed checkpoints before continuing. Retire the old directory only when no active run, unpromoted player or unique evidence depends on it. Do not merge a restored run with newer output.

## Routine handoff

Use `scripts/pack_leaf` in place of ~/bin/pack_leaf. It locates the repository from its own path. To keep the short command, back up the old script and symlink ~/bin/pack_leaf to the absolute new path. Repoint the link if the checkout moves.

- Default creates ~/Downloads/leaf.tgz with source, Gradle files, root Markdown, bin, scripts, doc, data and output/handoff/ if present. The previous archive is replaced after a successful tar listing. Exclusions include cache, build, out and temporary names. Never store durable evidence under excluded names.
- `scripts/pack_leaf --source-only` excludes all output, including handoff. Published evidence in data stays included.
- `scripts/pack_leaf --include output/pg06-buy` includes that extra path. Repeat --include for other selected paths. Use paths relative to leaf/. Avoid overlapping selections. For the December transition, --recent selects pg06-buy, r20b-buy and r20-pipeline if present. It is a fixed convenience list, not a date filter.
- Place additional files deliberately in output/handoff/. Remove stale selections yourself after review. The packer prints the size of each extra path. Check `tar -tzf ~/Downloads/leaf.tgz` before sharing. Send full experiment archives separately.

## Publication for a new study

The working run remains under output/. Select compact summaries, run identity, the original experiment manifest, per-game outcomes, exceptions and any representative traces. Include a pointer and checksum for separately stored raw evidence in the selected material. Example using hypothetical filenames, replacing the revision with the original run revision:

```bash
scripts/publish_results publish 2 RS-02 run-001 experiments/RS-02/run-001 \
  manifest.json summary.json games.csv exceptions.json \
  --revision ORIGINAL_REVISION --note 'Matched Full Growth Pop comparison, initial roster' --dry-run
```

Remove --dry-run after review. The source directory is relative to output/ and listed files are relative to that directory. Use one immutable run ID for each publication. Files must be present, nonempty, regular and below the source directory. A 10 MiB initial limit protects Git. Use compact extracts and keep larger evidence in the external archive. No implicit selection of intermediate files.

Destination: `data/research/<count>p/results/<study>/<run>/`. The manifest stores file digests, byte counts, publication date, the supplied experiment revision and a separate checkout revision when available. It does not infer run provenance. Keep the original experiment settings and seeds with the evidence. Link a reviewed assessment under `doc/research/studies/<study>/` from TASKS and the coverage register. Record which hypotheses remain open. Study completion still follows [STUDIES.md](STUDIES.md).

Run `python3 scripts/test_handoff.py` for isolated tests. No repository output is needed.
