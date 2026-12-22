#!/usr/bin/env python3
"""Regression coverage for Human Baseline candidate records (bin/human_baseline_candidate.py).

Each test builds a small Git repository with a leaf/ folder shaped like the real checkout, so the record, compare and
verify paths run end to end without Gradle.
"""
import datetime as dt
import hashlib
import importlib.util
import json
from pathlib import Path
import subprocess
import tempfile
import unittest

SCRIPT = Path(__file__).resolve().parents[1] / "human_baseline_candidate.py"
spec = importlib.util.spec_from_file_location("human_baseline_candidate", SCRIPT)
mod = importlib.util.module_from_spec(spec)
spec.loader.exec_module(mod)

KOTLIN = "src/main/kotlin/dugsolutions/leaf/v35"
DIRECTOR = "\n".join(
    [f"    internal val {area} = {cls}(" for area, cls in mod.DECISION_AREAS.items()]
    + ["    internal val policy: HumanBaselinePolicy = HumanBaselinePolicy.active(),",
       "    fun createDirector(): DecisionDirector = DecisionDirector("]
    + [f"        {area} = {area}," for area in mod.DECISION_AREAS]
    + ["        considersNoEffectActivations = true", "    )"])


def sha(text):
    return hashlib.sha256(text.encode()).hexdigest()


class CandidateRecordTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.repo = Path(self.tmp.name) / "repo"
        self.leaf = self.repo / "leaf"
        self.out = Path(self.tmp.name) / "records"
        cards = {rel: f"name,cost\n{Path(rel).stem},5\n" for rel in mod.CARD_FILES}
        files = {
            f"{KOTLIN}/player/decision/baseline/scoring/PipEquivalents.kt":
                'val KEYS: List<String> = listOf(\n    "vp", "bee.held"\n)\n',
            f"{KOTLIN}/game/BattleStructure.kt": "enum class BattleStructure { THREE_ENGAGEMENTS, LEGACY_WHOLE_BATTLE }\n",
            f"{KOTLIN}/player/decision/baseline/HumanBaselineDecisionDirector.kt": DIRECTOR + "\n",
            f"{KOTLIN}/player/decision/baseline/HumanBaselinePolicy.kt": "const val RESERVE_BEES = 2\n",
            mod.PIP_FILE: "# weights\nvp=5.0\nbee.held=3\n",
            mod.BATTLE_FILE: "battle.structure=THREE_ENGAGEMENTS\n",
            mod.CATALOG: json.dumps({"catalog_set_fingerprint": "f00", "catalog_sha256": {k: sha(v) for k, v in cards.items()}}),
            "doc/playground/evidence/pg02-candidate/SHA256SUMS": "abc  chronicle-2p-pilot-19121-29121.txt\n",
            "README.md": "readme\n",
            **{rel: f"{rel}\n" for rel in mod.BUILD_FILES},
            **cards,
        }
        for rel, text in files.items():
            self.write(rel, text)
        self.git("init", "-q")
        self.commit("initial")

    def tearDown(self):
        self.tmp.cleanup()

    def write(self, rel, text):
        path = self.leaf / rel
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(text)

    def git(self, *args):
        return subprocess.run(["git", "-c", "user.name=t", "-c", "user.email=t@example.invalid", *args],
                              cwd=self.repo, check=True, capture_output=True, text=True).stdout.strip()

    def commit(self, message):
        self.git("add", "-A")
        self.git("commit", "-q", "-m", message)

    def record(self, out=None, now=None):
        return mod.record(self.leaf, out or self.out, "doc/playground/evidence/pg02-candidate", now)

    # Identity

    def test_unchanged_inputs_give_the_same_identity_on_another_day_and_commit(self):
        first, created = self.record(now=dt.datetime(2026, 12, 21, tzinfo=dt.timezone.utc))
        self.assertTrue(created)
        self.write("README.md", "unrelated documentation change\n")
        self.commit("docs only")
        second, created_again = self.record(out=Path(self.tmp.name) / "other",
                                            now=dt.datetime(2027, 1, 5, tzinfo=dt.timezone.utc))
        self.assertTrue(created_again)
        self.assertEqual(first.name, second.name)
        self.assertEqual((first / "identity.json").read_bytes(), (second / "identity.json").read_bytes())
        one, two = (json.loads((f / "record.json").read_text()) for f in (first, second))
        self.assertNotEqual(one["created_utc"], two["created_utc"])
        self.assertNotEqual(one["recovery"]["commit"], two["recovery"]["commit"])
        self.assertNotIn("created_utc", (first / "identity.json").read_text())

    def test_a_record_is_written_once_and_keeps_its_creation_time(self):
        folder, _ = self.record(now=dt.datetime(2026, 12, 21, tzinfo=dt.timezone.utc))
        before = (folder / "record.json").read_bytes()
        again, created = self.record(now=dt.datetime(2027, 3, 1, tzinfo=dt.timezone.utc))
        self.assertFalse(created)
        self.assertEqual(folder, again)
        self.assertEqual(before, (folder / "record.json").read_bytes())
        self.assertEqual("draft", json.loads(before)["status"])

    def test_an_altered_record_is_rejected(self):
        folder, _ = self.record()
        identity = json.loads((folder / "identity.json").read_text())
        identity["settings"]["pip_equivalents"]["vp"] = "9.0"
        (folder / "identity.json").write_text(json.dumps(identity))
        with self.assertRaisesRegex(mod.CandidateError, "altered"):
            mod.load_record(folder)

    # Detected changes

    def test_a_weight_change_is_a_new_identity_and_compare_names_it(self):
        folder, _ = self.record()
        self.write(mod.PIP_FILE, "vp=5.5\nbee.held=3\n")
        diffs = mod.compare(self.leaf, folder)
        self.assertIn("changed settings.pip_equivalents.vp: '5.0' -> '5.5'", diffs)
        self.assertTrue(any(d.startswith(f"changed inputs.runtime_assets.{mod.PIP_FILE}") for d in diffs))

    def test_a_policy_dependency_change_is_detected(self):
        folder, _ = self.record()
        self.write(f"{KOTLIN}/player/decision/baseline/HumanBaselinePolicy.kt", "const val RESERVE_BEES = 1\n")
        self.write(f"{KOTLIN}/player/decision/baseline/NewHelper.kt", "object NewHelper\n")
        diffs = mod.compare(self.leaf, folder)
        self.assertTrue(any(d.startswith(f"changed inputs.code.{KOTLIN}/player/decision/baseline/HumanBaselinePolicy.kt")
                            for d in diffs), diffs)
        self.assertIn(f"added inputs.code.{KOTLIN}/player/decision/baseline/NewHelper.kt", diffs)

    def test_a_battle_structure_change_is_detected(self):
        folder, _ = self.record()
        self.write(mod.BATTLE_FILE, "battle.structure=LEGACY_WHOLE_BATTLE\n")
        self.assertIn("changed settings.battle.structure: 'THREE_ENGAGEMENTS' -> 'LEGACY_WHOLE_BATTLE'",
                      mod.compare(self.leaf, folder))

    def test_an_unsupported_catalog_change_fails(self):
        self.write("data/Round_Cards.csv", "name,cost\nedited,6\n")
        with self.assertRaisesRegex(mod.CandidateError, "Unsupported catalog change.*Round_Cards"):
            mod.build_identity(self.leaf)

    def test_stale_decision_wiring_fails(self):
        path = f"{KOTLIN}/player/decision/baseline/HumanBaselineDecisionDirector.kt"
        self.write(path, DIRECTOR.replace("= HumanBaselineBuyStrategy(", "= LearnedBuy(") + "\n")
        with self.assertRaisesRegex(mod.CandidateError, "'buy' is no longer built as HumanBaselineBuyStrategy"):
            mod.build_identity(self.leaf)
        self.write(path, DIRECTOR.replace("considersNoEffectActivations = true", "considersNoEffectActivations = false"))
        with self.assertRaisesRegex(mod.CandidateError, "considersNoEffectActivations"):
            mod.build_identity(self.leaf)

    # Missing files and ambiguous defaults

    def test_missing_input_files_fail(self):
        for rel in ("data/Wisp_Cards.csv", mod.PIP_FILE, mod.BATTLE_FILE, "gradle/wrapper/gradle-wrapper.jar"):
            with self.subTest(rel=rel):
                path = self.leaf / rel
                saved = path.read_bytes()
                path.unlink()
                with self.assertRaisesRegex(mod.CandidateError, "Missing input file"):
                    mod.build_identity(self.leaf)
                path.write_bytes(saved)

    def test_a_silent_battle_structure_default_fails(self):
        for text in ("# nothing selected\n", "battle.structure=\n"):
            with self.subTest(text=text):
                self.write(mod.BATTLE_FILE, text)
                with self.assertRaisesRegex(mod.CandidateError, "silently default"):
                    mod.build_identity(self.leaf)
        self.write(mod.BATTLE_FILE, "battle.structure=CANONICAL\n")
        with self.assertRaisesRegex(mod.CandidateError, "unsupported battle.structure"):
            mod.build_identity(self.leaf)

    def test_ambiguous_or_incomplete_weights_fail(self):
        cases = {"vp=5\nvp=6\nbee.held=3\n": "duplicate key 'vp'",
                 "vp=5\n": r"missing keys \['bee.held'\]",
                 "vp=5\nbee.held=3\nextra=1\n": r"unknown keys \['extra'\]",
                 "vp=five\nbee.held=3\n": "not a number"}
        for text, message in cases.items():
            with self.subTest(text=text):
                self.write(mod.PIP_FILE, text)
                with self.assertRaisesRegex(mod.CandidateError, message):
                    mod.build_identity(self.leaf)

    # Clean checkout

    def test_uncommitted_changes_block_a_record(self):
        self.write(mod.PIP_FILE, "vp=6.0\nbee.held=3\n")
        with self.assertRaisesRegex(mod.CandidateError, "uncommitted changes"):
            self.record()

    def test_untracked_or_ignored_inputs_block_a_record(self):
        self.write(f"{KOTLIN}/Stray.kt", "object Stray\n")
        with self.assertRaisesRegex(mod.CandidateError, "(?s)not recoverable.*Stray.kt"):
            self.record()
        (self.leaf / f"{KOTLIN}/Stray.kt").unlink()
        self.write(".gitignore", "*.local.kt\n")
        self.commit("ignore rule")
        self.write(f"{KOTLIN}/Secret.local.kt", "object Secret\n")
        with self.assertRaisesRegex(mod.CandidateError, "(?s)not recoverable.*Secret.local.kt"):
            self.record()

    def test_untracked_files_outside_the_inputs_do_not_block(self):
        self.write("notes/scratch.txt", "local notes\n")
        folder, created = self.record()
        self.assertTrue(created)

    # Reconstruction

    def test_verify_rebuilds_the_identity_from_a_clean_copy_of_the_revision(self):
        folder, _ = self.record()
        self.write(mod.PIP_FILE, "vp=7.0\nbee.held=3\n")
        self.commit("later weight change")
        self.assertTrue(mod.compare(self.leaf, folder))
        report = mod.verify(self.leaf, folder, replay=False)
        self.assertTrue(report["verified"], report)
        self.assertEqual([], report["identity_differences"])
        self.assertFalse(Path(report["location"]).exists())
        meta = json.loads((folder / "record.json").read_text())
        self.assertEqual("leaf/", meta["recovery"]["path_in_repository"])
        self.assertEqual("draft", meta["status"])

    def test_verify_fails_when_the_revision_cannot_be_found(self):
        folder, _ = self.record()
        meta = json.loads((folder / "record.json").read_text())
        meta["recovery"]["commit"] = "0" * 40
        (folder / "record.json").write_text(json.dumps(meta))
        with self.assertRaises(mod.CandidateError):
            mod.verify(self.leaf, folder, replay=False)

    def test_the_record_carries_the_replay_reference_from_the_evidence(self):
        folder, _ = self.record()
        evidence = json.loads((folder / "record.json").read_text())["evidence"]
        self.assertEqual("abc", evidence["replay"]["chronicle_sha256"])
        self.assertEqual(["bin/baseline-game", "--detail", "--players", "2", "--grove", "213414324", "19121", "29121"],
                         evidence["replay"]["command"])


    # Named references

    def registered(self):
        folder, _ = self.record(out=self.leaf / "records")
        mod.register(self.leaf, "HB-v39-02-A", folder, "provisional", "test", None, "2", today="2026-12-21")
        return folder

    def second_record(self):
        self.write(mod.PIP_FILE, "vp=6.0\nbee.held=3\n")
        self.commit("descendant weights")
        folder, _ = self.record(out=self.leaf / "records")
        return folder

    def test_register_binds_a_name_once_and_repeats_are_no_ops(self):
        folder = self.registered()
        self.assertFalse(mod.register(self.leaf, "HB-v39-02-A", folder, "provisional", "test", None, "2"))
        entry = mod.read_registry(self.leaf)["HB-v39-02-A"]
        self.assertEqual(folder.name, entry["candidate"])
        self.assertEqual("provisional", entry["status"])
        self.assertEqual("2026-12-21", entry["registered"])

    def test_a_name_is_never_reused_for_different_contents(self):
        self.registered()
        other = self.second_record()
        with self.assertRaisesRegex(mod.CandidateError, "never reused"):
            mod.register(self.leaf, "HB-v39-02-A", other, "provisional", "test", None, "2")

    def test_one_candidate_cannot_carry_two_names(self):
        folder = self.registered()
        with self.assertRaisesRegex(mod.CandidateError, "already registered as HB-v39-02-A"):
            mod.register(self.leaf, "HB-v39-02-B", folder, "provisional", "test", None, "2")

    def test_registering_another_name_changes_no_identity(self):
        folder = self.registered()
        other = self.second_record()
        mod.register(self.leaf, "HB-v39-02-B", other, "provisional", "descendant", "HB-v39-02-A", "2")
        self.assertEqual([], mod.compare(self.leaf, other))
        self.assertTrue(mod.compare(self.leaf, folder))
        self.assertEqual(folder.name, mod.read_registry(self.leaf)["HB-v39-02-A"]["candidate"])

    def test_a_personality_makes_a_separate_player_of_the_same_record(self):
        folder, _ = self.record(out=self.leaf / "records")
        mod.register(self.leaf, "HB-v39-02-A", folder, "provisional", "reference", None, "2")
        mod.register(self.leaf, "HB-v39-02-B", folder, "provisional", "variant", "HB-v39-02-A", "2",
                     personality="water-mulch-no-sunlight")
        entries = mod.read_registry(self.leaf)
        self.assertNotIn("personality", entries["HB-v39-02-A"])
        self.assertEqual("water-mulch-no-sunlight", entries["HB-v39-02-B"]["personality"])
        self.assertEqual(entries["HB-v39-02-A"]["candidate"], entries["HB-v39-02-B"]["candidate"])
        with self.assertRaisesRegex(mod.CandidateError, "with personality water-mulch-no-sunlight is already"):
            mod.register(self.leaf, "HB-v39-02-C", folder, "provisional", "again", None, "2",
                         personality="water-mulch-no-sunlight")
        with self.assertRaisesRegex(mod.CandidateError, "Unknown resource personality"):
            mod.register(self.leaf, "HB-v39-02-C", folder, "provisional", "neutral", None, "2", personality="neutral")

    def test_a_learned_buyer_binds_its_weights_file_by_digest(self):
        folder, meta = self.record(out=self.leaf / "records")
        weights = self.leaf / "data" / "ai" / "2p" / "buy.weights"
        weights.parent.mkdir(parents=True, exist_ok=True)
        body = "formatVersion=3\npolicy=buy-v1\ntrainingStatus=trained\nbias=0.5\n"
        weights.write_text(f"# leaf-weights-v1 rules=v39-02 mode=FULL catalog=abc\n{body}")
        mod.register(self.leaf, "LB-v39-02-A", folder, "provisional", "learned", None, "2", weights=weights)
        entry = mod.read_registry(self.leaf)["LB-v39-02-A"]
        self.assertEqual(("learned-buy", "learned-buy", "data/ai/2p/buy.weights", folder.name),
                         (entry["family"], entry["implementation"], entry["weights"], entry["candidate"]))
        self.assertEqual(hashlib.sha256(weights.read_bytes()).hexdigest(), entry["weights_sha256"])
        with self.assertRaisesRegex(mod.CandidateError, "with weights .* is already registered as LB-v39-02-A"):
            mod.register(self.leaf, "LB-v39-02-B", folder, "provisional", "again", None, "2", weights=weights)
        with self.assertRaisesRegex(mod.CandidateError, "takes no personality"):
            mod.register(self.leaf, "LB-v39-02-B", folder, "provisional", "x", None, "2", weights=weights,
                         personality="water-keeper")
        other = self.leaf / "data" / "ai" / "2p" / "old.weights"
        other.write_text(f"# leaf-weights-v1 rules=v38 mode=FULL catalog=abc\n{body}")
        with self.assertRaisesRegex(mod.CandidateError, "is not a v39-02 weights file"):
            mod.register(self.leaf, "LB-v39-02-B", folder, "provisional", "x", None, "2", weights=other)
        other.write_text("# leaf-weights-v1 rules=v39-02 mode=FULL catalog=abc\npolicy=buy-v1\ntrainingStatus=smoke\n")
        with self.assertRaisesRegex(mod.CandidateError, "not a trained learned Buy policy"):
            mod.register(self.leaf, "LB-v39-02-B", folder, "provisional", "x", None, "2", weights=other)
        scratch = self.leaf / "output" / "buy.weights"
        scratch.parent.mkdir(parents=True, exist_ok=True)
        scratch.write_bytes(weights.read_bytes())
        with self.assertRaisesRegex(mod.CandidateError, "output/ is not tracked"):
            mod.register(self.leaf, "LB-v39-02-B", folder, "provisional", "x", None, "2", weights=scratch)

    def test_an_opening_profile_binds_its_file_by_digest(self):
        folder, meta = self.record(out=self.leaf / "records")
        mod.register(self.leaf, "HB-v39-02-A", folder, "provisional", "reference", None, "2")
        profile = self.leaf / "data" / "players" / "opening" / "dice-first.properties"
        profile.parent.mkdir(parents=True, exist_ok=True)
        profile.write_text("# leaf-opening-profile-v1 rules=v39-02\nid=dice-first\n")
        mod.register(self.leaf, "DF-v39-02-A", folder, "provisional", "opening", "HB-v39-02-A", "2", opening=profile)
        entry = mod.read_registry(self.leaf)["DF-v39-02-A"]
        self.assertEqual(("human-baseline", "opening-profile", "data/players/opening/dice-first.properties", folder.name),
                         (entry["family"], entry["implementation"], entry["opening"], entry["candidate"]))
        self.assertEqual(hashlib.sha256(profile.read_bytes()).hexdigest(), entry["opening_sha256"])
        with self.assertRaisesRegex(mod.CandidateError, "with opening profile .* is already registered as DF-v39-02-A"):
            mod.register(self.leaf, "DF-v39-02-B", folder, "provisional", "again", None, "2", opening=profile)
        with self.assertRaisesRegex(mod.CandidateError, "takes no personality or weights"):
            mod.register(self.leaf, "DF-v39-02-B", folder, "provisional", "x", None, "2", opening=profile,
                         personality="water-keeper")
        other = self.leaf / "data" / "players" / "opening" / "old.properties"
        other.write_text("# leaf-opening-profile-v1 rules=v38\n")
        with self.assertRaisesRegex(mod.CandidateError, "is not a v39-02 opening profile"):
            mod.register(self.leaf, "DF-v39-02-B", folder, "provisional", "x", None, "2", opening=other)
        second = self.leaf / "data" / "players" / "opening" / "dice-first-moderate.properties"
        second.write_text("# leaf-opening-profile-v2 rules=v39-02\nid=dice-first-moderate\n")
        mod.register(self.leaf, "DF-v39-02-B", folder, "provisional", "moderate", "HB-v39-02-A", "2", opening=second)
        self.assertEqual("opening-profile", mod.read_registry(self.leaf)["DF-v39-02-B"]["implementation"])
        elsewhere = self.leaf / "data" / "growth.properties"
        elsewhere.write_text("# leaf-opening-profile-v1 rules=v39-02\n")
        with self.assertRaisesRegex(mod.CandidateError, "lives under data/players/opening/"):
            mod.register(self.leaf, "DF-v39-02-C", folder, "provisional", "x", None, "2", opening=elsewhere)

    def test_archiving_needs_a_reason_and_keeps_the_candidate(self):
        folder, meta = self.record(out=self.leaf / "records")
        mod.register(self.leaf, "HB-v39-02-A", folder, "provisional", "test", None, "2")
        mod.publish(self.leaf, "HB-v39-02-A", "designer, 22 Dec 2026: approved")
        with self.assertRaisesRegex(mod.CandidateError, "needs a reason"):
            mod.archive(self.leaf, "HB-v39-02-A", " ")
        mod.archive(self.leaf, "HB-v39-02-A", "superseded by HB-v39-02-B")
        entry = mod.read_registry(self.leaf)["HB-v39-02-A"]
        self.assertEqual(("archive-only", "superseded by HB-v39-02-B", folder.name),
                         (entry["status"], entry["archived"], entry["candidate"]))
        self.assertEqual("designer, 22 Dec 2026: approved", entry["approval"])
        with self.assertRaisesRegex(mod.CandidateError, "only a provisional or published name"):
            mod.archive(self.leaf, "HB-v39-02-A", "again")
        with self.assertRaisesRegex(mod.CandidateError, "only a provisional name can be published"):
            mod.publish(self.leaf, "HB-v39-02-A", "again")

    def test_a_new_name_cannot_start_published_and_publishing_needs_approval(self):
        folder, _ = self.record(out=self.leaf / "records")
        with self.assertRaisesRegex(mod.CandidateError, "approval"):
            mod.register(self.leaf, "HB-v39-02-A", folder, "published", "test", None, "2")
        mod.register(self.leaf, "HB-v39-02-A", folder, "provisional", "test", None, "2")
        with self.assertRaisesRegex(mod.CandidateError, "approval text"):
            mod.publish(self.leaf, "HB-v39-02-A", "  ")
        mod.publish(self.leaf, "HB-v39-02-A", "designer, 22 Dec 2026: approved")
        entry = mod.read_registry(self.leaf)["HB-v39-02-A"]
        self.assertEqual(("published", "designer, 22 Dec 2026: approved"), (entry["status"], entry["approval"]))
        with self.assertRaisesRegex(mod.CandidateError, "only a provisional name"):
            mod.publish(self.leaf, "HB-v39-02-A", "again")

    def test_a_record_outside_the_checkout_cannot_be_registered(self):
        folder, _ = self.record()
        with self.assertRaisesRegex(mod.CandidateError, "inside the checkout"):
            mod.register(self.leaf, "HB-v39-02-A", folder, "provisional", "test", None, "2")

    def test_registry_rejects_bad_names_unknown_parents_and_repeated_fields(self):
        folder, _ = self.record(out=self.leaf / "records")
        with self.assertRaisesRegex(mod.CandidateError, "Invalid name"):
            mod.register(self.leaf, "HB T", folder, "provisional", "test", None, "2")
        with self.assertRaisesRegex(mod.CandidateError, "carries its rules version"):
            mod.register(self.leaf, "HB-2026-12-20-A", folder, "provisional", "test", None, "2")
        with self.assertRaisesRegex(mod.CandidateError, "carries its rules version"):
            mod.register(self.leaf, "HB-v39-01-A", folder, "provisional", "test", None, "2")
        with self.assertRaisesRegex(mod.CandidateError, "Unknown parent"):
            mod.register(self.leaf, "HB-v39-02-A", folder, "provisional", "test", "HB-none", "2")
        self.write(mod.REGISTRY, "HB-X.status=provisional\nHB-X.status=published\n")
        with self.assertRaisesRegex(mod.CandidateError, "duplicate key"):
            mod.read_registry(self.leaf)


if __name__ == "__main__":
    unittest.main()
