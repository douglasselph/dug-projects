#!/usr/bin/env python3
import importlib.util
import io
import json
from pathlib import Path
import tarfile
import tempfile
import unittest

SCRIPT = Path(__file__).resolve().parents[1]/"compare_human_baseline_build.py"
spec=importlib.util.spec_from_file_location("compare_human_baseline_build",SCRIPT)
mod=importlib.util.module_from_spec(spec)
spec.loader.exec_module(mod)

HEAD = "game\tsequence\tround\tplayer\tround_card\tfirst_effect\tsecond_effect\tlegal_main_actions\tlegal_plants\tselected_main\tselected_plant\treference_main\treference_plant\tfirst_executable\tsecond_executable\n"
SCORED = "game\tsequence\tround\tplayer\tselected_choice\tselected_score\tcandidate\tcandidate_base\tcandidate_score\tcandidate_selected\tadjustments\n"
INVENTORY = "plant_id\tcard_title\tprinted_effect\tscorer_effect\teffect_route\tcultivation_base\tbattle_base\nRoot_05_01\tRoot Four More\tFOUR\tFOUR\tYES\t70\t40\n"
MANIFEST = """status=OBSERVED_NOT_CERTIFIED
rules=THREE_ENGAGEMENTS
round_setup=STANDARD
grove=Root_05_01
games=1
players=2
base_seed=163000
strategy_seed=263000
catalog_sha256.data/Round_Cards.csv=abc123
policy=Human Baseline (legacy Build scoring; no personality)
"""

def row(sequence, player, chosen, legal="DRAW|ROUND_EFFECT_1", effect="UPGRADE_DIE_FROM_HAND"):
    return f"1\t{sequence}\t1\t{player}\tRound Compost\t{effect}\tGAIN_WATER_TOKEN\t{legal}\t\t{chosen}\t\t{chosen}\t\ttrue\ttrue\n"

def write_fixture(path, decisions, manifest=MANIFEST, status="status=PASS_OBSERVATION_ONLY\n"):
    parts = {"./report/manifest.txt":manifest,
             "./report/build-choices.tsv":HEAD+decisions,
             "./report/scored-main-candidates.tsv":SCORED,
             "./report/official-plant-scorer-inventory.tsv":INVENTORY,
             "./status.txt":status}
    with tarfile.open(path,"w:gz") as archive:
        for name, content in parts.items():
            data=content.encode(); info=tarfile.TarInfo(name);info.size=len(data)
            archive.addfile(info,io.BytesIO(data))

class TestBuildCompare(unittest.TestCase):
    def test_compare_choices_and_legal_offers(self):
        with tempfile.TemporaryDirectory() as tmp:
            p=Path(tmp); old=p/"old.tgz";new=p/"new.tgz"
            write_fixture(old, row(10,"1","DRAW") + row(20,"2","ROUND_EFFECT_1"))
            write_fixture(new, row(11,"1","ROUND_EFFECT_1") + row(21,"2","DRAW"))
            a=mod.read_evidence(old);b=mod.read_evidence(new)
            result,rows=mod.compare(a,b)
            self.assertEqual(result["matched_positions"],2)
            self.assertEqual(result["same_offer_positions"],2)
            self.assertEqual(result["changed_actions"],2)
            self.assertEqual(result["before"]["chosen_compost"],1)
            self.assertEqual(result["after"]["chosen_compost"],1)
            self.assertEqual(result["after"]["offered_compost"],2)
            self.assertEqual(rows[0]["old_action"],"DRAW")
            self.assertEqual(rows[0]["new_action"],"COMPOST")
            self.assertIn("Not a same-state causal",mod.markdown(result,a,b))
            self.assertTrue(all(x.exists() for x in mod.write_report(a,b,p/"report")))
            data=json.loads((p/"report"/"comparison.json").read_text())
            self.assertEqual(data["changed_actions"],2)
    def test_unoffered_compost_is_not_miscounted(self):
        with tempfile.TemporaryDirectory() as tmp:
            p=Path(tmp); a=p/"a.tgz"
            write_fixture(a,row(10,"1","DRAW",legal="DRAW"))
            self.assertEqual(mod.tally(mod.read_evidence(a))["offered_compost"],0)
    def test_mismatched_seeds_rejected(self):
        with tempfile.TemporaryDirectory() as tmp:
            p=Path(tmp);a=p/"a.tgz";b=p/"b.tgz"
            write_fixture(a,row(10,"1","DRAW"))
            write_fixture(b,row(10,"1","DRAW"),manifest=MANIFEST.replace("163000","163001"))
            with self.assertRaisesRegex(mod.InvalidEvidence,"base_seed"):
                mod.compare(mod.read_evidence(a),mod.read_evidence(b))
    def test_mismatched_catalog_rejected(self):
        with tempfile.TemporaryDirectory() as tmp:
            p=Path(tmp);a=p/"a.tgz";b=p/"b.tgz"
            write_fixture(a,row(10,"1","DRAW"))
            write_fixture(b,row(10,"1","DRAW"),manifest=MANIFEST.replace("abc123","xyz123"))
            with self.assertRaisesRegex(mod.InvalidEvidence,"catalog_sha256"):
                mod.compare(mod.read_evidence(a),mod.read_evidence(b))
    def test_failed_capture_rejected(self):
        with tempfile.TemporaryDirectory() as tmp:
            p=Path(tmp)/"bad.tgz"
            write_fixture(p,row(10,"1","DRAW"),status="status=FAIL_INCOMPLETE\n")
            with self.assertRaisesRegex(mod.InvalidEvidence,"did not pass"):
                mod.read_evidence(p)

if __name__=="__main__":unittest.main()
