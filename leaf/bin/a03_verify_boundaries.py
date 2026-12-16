#!/usr/bin/env python3
"""A03 guard: protect canonical mechanics, data, learned policies and research infrastructure.

Usage (at the leaf project root):
  python3 bin/a03_verify_boundaries.py
  python3 bin/a03_verify_boundaries.py --verbose
  python3 bin/a03_verify_boundaries.py \\
      --approve-path src/main/kotlin/dugsolutions/leaf/v35/effect/handler/Example.kt \\
      --reason 'Separately approved canonical mechanic correction'

Use --propose-baseline path with explicit approvals to generate a *proposal* after an
intentional protected change. Proposals do not modify the checked-in baseline.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import sys
from dataclasses import dataclass
from pathlib import Path, PurePosixPath

# The valuation scope is intentionally narrow. New shared context, mechanics,
# learner or research-launcher changes must be explicitly reviewed.
HUMAN_BASELINE_PREFIX = "src/main/kotlin/dugsolutions/leaf/v35/player/decision/baseline/"
MANIFEST_PATH = "doc/research/provenance/protected-baseline/PROTECTED_BASELINE.json"
MANIFEST_FORMAT = "leaf-a03-protected-files-v1"


def is_protected(path: str) -> bool:
    """True for simulation-critical files outside the intended valuation boundary."""
    if path.startswith("src/main/"):
        return not path.startswith(HUMAN_BASELINE_PREFIX)
    if path.startswith("data/"):
        return True  # canonical CSVs, research overrides AND frozen/trained weights
    if path.startswith("bin/"):
        if path.endswith((".pyc", ".pyo")) or "__pycache__/" in path:
            return False  # generated interpreter artifacts, not source
        return not path.startswith("bin/tests/")  # guard the A03 checker itself
    return (path in {"build.gradle.kts", "settings.gradle.kts", "gradlew", "gradlew.bat"}
            or path.startswith("gradle/"))


def guarded_category(path: str) -> str:
    if path.startswith("data/ai/") or path.endswith(".weights"):
        return "trained/frozen policy weights"
    if path.startswith("data/research/"):
        return "research overrides/inputs"
    if path.startswith("data/"):
        return "canonical game data"
    if "/decision/learned/" in path:
        return "learned decision policies"
    if path.startswith("src/main/"):
        return "non-baseline Kotlin / mechanics / rule infrastructure"
    if path.startswith("bin/"):
        return "research launchers and tools"
    return "build/toolchain configuration"


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def protected_hashes(root: Path) -> dict[str, str]:
    candidates = [root / "src" / "main", root / "data", root / "bin", root / "gradle"]
    candidates.extend(root / x for x in ("build.gradle.kts", "settings.gradle.kts", "gradlew", "gradlew.bat"))
    results: dict[str, str] = {}
    for candidate in candidates:
        if candidate.is_file() and not candidate.is_symlink():
            rel = candidate.relative_to(root).as_posix()
            if is_protected(rel):
                results[rel] = sha256_file(candidate)
        elif candidate.is_dir():
            for file in candidate.rglob("*"):
                rel = file.relative_to(root).as_posix()
                if file.is_symlink() and is_protected(rel):
                    raise ValueError(f"Protected symlink is not permitted: {rel}")
                if file.is_file() and is_protected(rel):
                    results[rel] = sha256_file(file)
    return dict(sorted(results.items()))


def read_manifest(path: Path) -> dict:
    with path.open(encoding="utf-8") as f:
        manifest = json.load(f)
    if manifest.get("format") != MANIFEST_FORMAT:
        raise ValueError(f"Unexpected manifest format in {path}")
    files = manifest.get("protected_files")
    if not isinstance(files, dict) or not files:
        raise ValueError("Manifest protected_files must be a nonempty mapping")
    for rel, digest in files.items():
        if not is_protected(rel) or not isinstance(digest, str) or len(digest) != 64:
            raise ValueError(f"Invalid protected manifest entry: {rel}")
    return manifest


@dataclass(frozen=True)
class Change:
    path: str
    status: str  # modified, added, removed


def changes_between(expected: dict[str, str], current: dict[str, str]) -> list[Change]:
    result = []
    for path in sorted(set(expected) | set(current)):
        if path not in expected:
            result.append(Change(path, "ADDED"))
        elif path not in current:
            result.append(Change(path, "REMOVED"))
        elif expected[path] != current[path]:
            result.append(Change(path, "MODIFIED"))
    return result


def validate_path(value: str) -> str:
    path = PurePosixPath(value)
    if (not value or path.is_absolute() or "\\" in value or any(c in value for c in "*?[]")
            or any(p in {"..", "."} for p in value.split("/"))
            or path.as_posix() != value or not is_protected(value)):
        raise ValueError(f"Approval must name one specific protected relative file: {value!r}")
    return value


def check(root: Path, manifest: dict, approved: set[str] | None = None):
    approved = approved or set()
    current = protected_hashes(root)
    changes = changes_between(manifest["protected_files"], current)
    blocked = [change for change in changes if change.path not in approved]
    unused = sorted(approved - {change.path for change in changes})
    return current, changes, blocked, unused


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--root", type=Path, default=Path(__file__).resolve().parent.parent,
                        help="Leaf checkout root (defaults to script's parent project)")
    parser.add_argument("--manifest", type=Path, default=None, help="Baseline manifest path (for testing)")
    parser.add_argument("--approve-path", action="append", default=[],
                        help="Exact path of an intentionally changed protected file; repeat for each path")
    parser.add_argument("--reason", help="Review reason required when any protected change is approved")
    parser.add_argument("--propose-baseline", type=Path,
                        help="Write a reviewed replacement manifest PROPOSAL to this new path")
    parser.add_argument("--verbose", action="store_true", help="Show the protected categories and their counts")
    args = parser.parse_args(argv)
    root = args.root.resolve()
    manifest_path = args.manifest or root / MANIFEST_PATH
    try:
        manifest = read_manifest(manifest_path)
        approved = {validate_path(p) for p in args.approve_path}
        if approved and (not args.reason or len(args.reason.strip()) < 10):
            raise ValueError("--approve-path requires a meaningful --reason (10+ characters)")
        if args.propose_baseline and not approved:
            raise ValueError("--propose-baseline requires explicitly approved changes and a reason")
        current, changes, blocked, unused = check(root, manifest, approved)
        if unused:
            raise ValueError("Approval path(s) were not actually changed: " + ", ".join(unused))
    except (OSError, ValueError, json.JSONDecodeError) as exc:
        print(f"A03 ERROR: {exc}", file=sys.stderr)
        return 2

    print("A03: Human Baseline change-boundary verification")
    print(f"Root: {root}")
    print(f"Reference: {manifest_path}")
    print(f"Protected files: {len(manifest['protected_files'])} reference / {len(current)} current")
    print(f"Protected changes: {len(changes)}; explicitly approved: {len(changes) - len(blocked)}")
    if args.verbose:
        from collections import Counter
        counts = Counter(guarded_category(p) for p in current)
        for cat, count in sorted(counts.items()):
            print(f"  {cat}: {count}")
    for item in changes:
        decision = "APPROVED" if item.path in approved else "BLOCKED"
        print(f"  {decision} {item.status} [{guarded_category(item.path)}] {item.path}")
    if blocked:
        print("A03 FAIL: unexpected protected changes. Review explicitly; do not silently rebaseline.")
        return 1
    if args.propose_baseline:
        proposal = args.propose_baseline.resolve()
        if proposal == manifest_path.resolve():
            print("A03 ERROR: proposal cannot overwrite the checked-in manifest", file=sys.stderr)
            return 2
        if proposal.exists():
            print("A03 ERROR: proposal path already exists", file=sys.stderr)
            return 2
        updated = dict(manifest)
        updated["protected_files"] = current
        updated["previous_baseline_digest"] = sha256_file(manifest_path)
        updated["review_reason"] = args.reason.strip()
        updated["approved_protected_paths"] = sorted(approved)
        with proposal.open("x", encoding="utf-8") as f:
            json.dump(updated, f, indent=2, ensure_ascii=False, sort_keys=True)
            f.write("\n")
        print(f"A03 proposal written: {proposal}")
        print("Review the exact protected changes before separately replacing the checked-in manifest.")
    print("A03 PASS: protected scope unchanged or explicitly approved. No effect/rule behavior was tested.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
