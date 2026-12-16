"""B08 regression: parity audit passes source baseline and fails on incompatible edits."""
import importlib.util
import pathlib
import shutil
import tempfile
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
spec = importlib.util.spec_from_file_location('b08_parity', ROOT / 'bin/check_sunlight_rule_parity.py')
module = importlib.util.module_from_spec(spec)
spec.loader.exec_module(module)

class B08SunlightParityTest(unittest.TestCase):
    def test_current_source_passes(self):
        self.assertEqual([], module.audit(ROOT))

    def test_obsolete_converter_and_executable_path_are_detected(self):
        with tempfile.TemporaryDirectory() as tmp:
            base = pathlib.Path(tmp)
            for relative in ('data/Round_Cards.csv',):
                dest = base / relative
                dest.parent.mkdir(parents=True, exist_ok=True)
                shutil.copyfile(ROOT / relative, dest)
            for folder in ('src/main/kotlin', 'src/simulation/kotlin'):
                shutil.copytree(ROOT / folder, base / folder)
            path = base / 'src/main/kotlin/dugsolutions/leaf/v35/effect/DefaultGameEffectExecutor.kt'
            path.write_text(path.read_text().replace('require(effective.effect != GameEffect.RAISE_DIE_PLUS_3)', 'check(effective.effect != GameEffect.RAISE_DIE_PLUS_3)'))
            errors = module.audit(base)
            self.assertTrue(any('executor must reject' in e for e in errors), errors)
            path = base / 'data/Round_Cards.csv'
            path.write_text(path.read_text().replace('Cultivation,Sunlight,Gain Sunlight token', 'Cultivation,Sunlight,Raise a die +3', 1))
            errors = module.audit(base)
            self.assertTrue(any('Sunlight Round text/phase' in e for e in errors), errors)

if __name__ == '__main__':
    unittest.main()
