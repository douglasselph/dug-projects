"""Small independent tests for the V38-4 evidence gate (no Gradle required)."""
import importlib.util
from pathlib import Path
from tempfile import TemporaryDirectory
from xml.etree.ElementTree import Element, ElementTree, SubElement
import unittest

MODULE_PATH = Path(__file__).resolve().parents[1] / "verify_v38_junit.py"
SPEC = importlib.util.spec_from_file_location("verify_v38_junit", MODULE_PATH)
module = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(module)


class V38JunitGateTest(unittest.TestCase):
    def make_results(self, root, omit=None, fail=None, duplicate=None):
        targeted = root / "targeted"
        full = root / "full"
        targeted.mkdir()
        suite = Element("testsuite", name="v38")
        for players, structure in sorted(module.MATRIX):
            key = (players, structure)
            if key == omit:
                continue
            name = f"{players} players / {structure} / standard 3-2-2"
            case = SubElement(suite, "testcase", classname=f"x.{module.TARGET_CLASS}", name=name)
            if key == fail:
                SubElement(case, "failure", message="expected failure")
            if key == duplicate:
                SubElement(suite, "testcase", classname=f"x.{module.TARGET_CLASS}", name=name)
        ElementTree(suite).write(targeted / "TEST-v38.xml")
        for task in ("test", "integrationTest", "simulationTest"):
            destination = full / task
            destination.mkdir(parents=True)
            sample = Element("testsuite", name=task)
            SubElement(sample, "testcase", classname="x.SomeOtherTest", name="passes")
            ElementTree(sample).write(destination / "TEST-sample.xml")
        return targeted, full

    def test_complete_six_case_matrix_and_full_suite_pass(self):
        with TemporaryDirectory() as temp:
            targeted, full = self.make_results(Path(temp))
            report = module.evaluate(targeted, full)
            self.assertEqual("PASS", report["gate"])
            self.assertEqual(6, report["counts"]["targeted"]["passed"])
            self.assertEqual(6, len(report["matrix"]))

    def test_missing_case_fails(self):
        with TemporaryDirectory() as temp:
            targeted, full = self.make_results(Path(temp), omit=(4, "THREE_ENGAGEMENTS"))
            report = module.evaluate(targeted, full)
            self.assertEqual("FAIL", report["gate"])
            self.assertTrue(any("Missing required" in e for e in report["errors"]))

    def test_skipped_or_failed_case_fails(self):
        with TemporaryDirectory() as temp:
            targeted, full = self.make_results(Path(temp), fail=(3, "LEGACY_WHOLE_BATTLE"))
            self.assertEqual("FAIL", module.evaluate(targeted, full)["gate"])

    def test_duplicate_case_fails(self):
        with TemporaryDirectory() as temp:
            targeted, full = self.make_results(Path(temp), duplicate=(2, "THREE_ENGAGEMENTS"))
            self.assertEqual("FAIL", module.evaluate(targeted, full)["gate"])

    def test_missing_full_suite_fails(self):
        with TemporaryDirectory() as temp:
            targeted, full = self.make_results(Path(temp))
            (full / "integrationTest" / "TEST-sample.xml").unlink()
            report = module.evaluate(targeted, full)
            self.assertEqual("FAIL", report["gate"])
            self.assertTrue(any("integrationTest" in e for e in report["errors"]))

    def test_only_intentional_opt_in_stress_skip_is_allowed(self):
        with TemporaryDirectory() as temp:
            targeted, full = self.make_results(Path(temp))
            report_path = full / "simulationTest" / "TEST-sample.xml"
            doc = ElementTree()
            doc.parse(report_path)
            stress = SubElement(doc.getroot(), "testcase",
                classname=module.OPT_IN_SKIP[0], name=module.OPT_IN_SKIP[1])
            SubElement(stress, "skipped")
            doc.write(report_path)
            report = module.evaluate(targeted, full)
            self.assertEqual("PASS", report["gate"])
            self.assertEqual(1, report["counts"]["simulationTest"]["expected_stress_skipped"])
            self.assertEqual(0, report["counts"]["simulationTest"]["failed_or_unexpected_skipped"])

    def test_skipping_similar_but_not_whitelisted_stress_test_fails(self):
        with TemporaryDirectory() as temp:
            targeted, full = self.make_results(Path(temp))
            report_path = full / "simulationTest" / "TEST-sample.xml"
            doc = ElementTree()
            doc.parse(report_path)
            case = SubElement(doc.getroot(), "testcase",
                classname=module.OPT_IN_SKIP[0], name="an unrelated test()")
            SubElement(case, "skipped")
            doc.write(report_path)
            self.assertEqual("FAIL", module.evaluate(targeted, full)["gate"])

    def test_skipped_full_suite_fails(self):
        with TemporaryDirectory() as temp:
            targeted, full = self.make_results(Path(temp))
            report_path = full / "test" / "TEST-sample.xml"
            doc = ElementTree()
            doc.parse(report_path)
            SubElement(next(doc.getroot().iter("testcase")), "skipped")
            doc.write(report_path)
            self.assertEqual("FAIL", module.evaluate(targeted, full)["gate"])


if __name__ == "__main__":
    unittest.main()
