"""Fast structural checks; a real JVM run is still required."""
import sys
import unittest
from pathlib import Path
ROOT=Path(__file__).resolve().parents[2]
sys.path.insert(0,str(ROOT/'bin'))
import plant_question_adapt as mod

class AdaptTests(unittest.TestCase):
    def test_plans_without_existing_results(self):
        for name in ('root-four-more','sapping-snapdragon'):
            path=ROOT/f'doc/research/experiments/card-balance/questions/{name}.json'
            self.assertEqual(mod.execute(path,False,True),0)
    def test_requires_verified_official_weights(self):
        plan=mod.pair.launcher.make_plan(ROOT/'doc/research/experiments/card-balance/questions/root-four-more.json')
        from tempfile import TemporaryDirectory
        with TemporaryDirectory() as directory:
            with self.assertRaisesRegex(ValueError,'weights missing'):
                mod.stages(plan,Path(directory))

if __name__=='__main__':unittest.main()

class StageDependencyTests(unittest.TestCase):
    def test_training_failure_does_not_hash_future_champion(self):
        """A failed first training stage must fail there, not on absent future weights."""
        from tempfile import TemporaryDirectory
        from unittest.mock import patch
        from types import SimpleNamespace
        with TemporaryDirectory() as tmp:
            root=Path(tmp)
            official=root/'official'; official.mkdir()
            (official/'manifest.json').write_text('{}')
            tasks=[('adapted_training',root/'adapted', ['java','train']),
                   ('adapted_evaluation',root/'evaluation',None),
                   ('countersearch_training',root/'counter',['java','counter']),
                   ('countersearch_evaluation',root/'counter-eval',None)]
            def forbid_evaluation(*args,**kwargs):
                self.fail('future evaluation was constructed before successful training')
            fake_plan={'question_id':'test','fingerprint':'abc','units':[{'budget':{'holdout_games':1}}]}
            with patch.object(mod.pair.launcher,'make_plan',return_value=fake_plan), \
                 patch.object(mod.pair,'paired_inputs',return_value=['--output-root',str(root)]), \
                 patch.object(mod.pair,'discover_result_dir',return_value=official), \
                 patch.object(mod,'stages',return_value=(tasks,forbid_evaluation,root/'specialist',root/'unrestricted')), \
                 patch.object(mod.subprocess,'run',return_value=SimpleNamespace(returncode=7)) as run:
                with self.assertRaisesRegex(RuntimeError,'adapted_training failed'):
                    mod.execute(root/'question.json',True,True)
                self.assertEqual(run.call_count,1)
