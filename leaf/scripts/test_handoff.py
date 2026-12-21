"""Isolated filesystem checks. Run with python3 scripts/test_handoff.py."""
import os
from pathlib import Path
import shutil
import subprocess
import tarfile
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]


class HandoffTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.home = Path(temp.name)
        self.root = self.home / "leaf"
        shutil.copytree(ROOT / "scripts", self.root / "scripts")
        for name in ("bin", "doc", "src", "gradle", "data/research", "output/handoff", "output/pg06-buy"):
            (self.root / name).mkdir(parents=True)
        for name in ("README.md", "gradlew", "gradlew.bat", "build.gradle.kts",
                     "settings.gradle.kts", "output/handoff/example", "output/secret"):
            (self.root / name).write_text("example")
        self.archive = self.home / "Downloads/leaf.tgz"

    def call(self, tool, *args, fail=False):
        result = subprocess.run([self.root / "scripts" / tool, *args], cwd=self.home,
                                env=dict(os.environ, HOME=str(self.home)), capture_output=True, text=True)
        self.assertEqual(result.returncode != 0, fail, result.stderr)
        return result.stdout

    def test_package(self):
        self.call("pack_leaf")
        with tarfile.open(self.archive) as f:
            self.assertIn("output/handoff/example", f.getnames())
            self.assertIn("scripts/pack_leaf", f.getnames())
            self.assertNotIn("output/secret", f.getnames())
        self.call("pack_leaf", "--source-only")
        with tarfile.open(self.archive) as f:
            self.assertFalse(any(x.startswith("output/") for x in f.getnames()))
        before = self.archive.read_bytes()
        self.call("pack_leaf", "--include", "output/../data", fail=True)
        self.assertEqual(before, self.archive.read_bytes())
        self.call("pack_leaf", "--include", "output/secret")
        with tarfile.open(self.archive) as f:
            self.assertIn("output/secret", f.getnames())

    def test_publish(self):
        args = ["publish", "2", "RS-02", "run-001", "handoff", "example",
                "--note", "test", "--revision", "test"]
        self.call("publish_results", *args, "--dry-run")
        self.assertIn("Verified 0", self.call("publish_results", "verify"))
        self.call("publish_results", *args)
        self.call("publish_results", *args, fail=True)
        self.call("publish_results", *args[:5], "../secret", *args[6:], fail=True)
        shutil.rmtree(self.root / "output")
        self.assertIn("Verified 1", self.call("publish_results", "verify"))
        (self.root / "data/research/2p/results/RS-02/run-001/files/example").write_text("changed")
        self.call("publish_results", "verify", fail=True)

    def test_pg06(self):
        w = Path("data/ai/2p/buy-trained-against-HB-v39-02-C.weights")
        (self.root / w).parent.mkdir(parents=True)
        shutil.copyfile(ROOT / w, self.root / w)
        folder = self.root / "output/pg06-buy"
        for name in ("train-probe.log", "eval-probe.log", "train-bounded.log",
                     "eval-bounded.log", "probe.weights", "bounded.weights"):
            (folder / name).write_text("test fixture")
        self.call("publish_results", "pg06", fail=True)
        shutil.copyfile(ROOT / w, folder / "bounded.weights")
        self.call("publish_results", "pg06")
        shutil.rmtree(self.root / "output")
        self.assertIn("Verified 1", self.call("publish_results", "verify"))
        self.call("pack_leaf")
        with tarfile.open(self.archive) as f:
            self.assertTrue(any(p.endswith("/files/train-bounded.log") for p in f.getnames()))

    def test_archive(self):
        self.call("archive_output", str(self.root / "output/archive"), fail=True)
        self.call("archive_output")
        archive = next(self.home.glob("leaf-research-archives/*/output.tgz"))
        with tarfile.open(archive) as f:
            self.assertIn("output/secret", f.getnames())
        self.assertTrue((self.root / "output/secret").exists())


if __name__ == "__main__":
    unittest.main()
