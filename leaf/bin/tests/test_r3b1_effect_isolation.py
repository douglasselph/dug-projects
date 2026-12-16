import importlib.machinery
import importlib.util
from pathlib import Path
import unittest

PATH=Path(__file__).resolve().parents[1]/'r3b1_effect_isolation'
loader=importlib.machinery.SourceFileLoader('r3b1_unit',str(PATH))
spec=importlib.util.spec_from_loader(loader.name,loader)
mod=importlib.util.module_from_spec(spec)
loader.exec_module(mod)

class R3B1IsolationTest(unittest.TestCase):
    @staticmethod
    def row(match,role,seat,effect=0,vp=10,output=0,win=0.5):
        return dict(matchup=match,role=role,seat=str(seat),sample='0',win_share=str(win),
            final_vp=str(vp),strike_vp='4',plant_vp='2',target_purchases='1',
            target_cultivation_resolutions='1',target_battle_resolutions='0',
            target_other_resolutions='0',output_immediate_vp=str(output),
            output_die_raise_pips=str(effect),output_drawn_dice='0',
            output_drawn_pips='0',output_resolutions='1')
    def reference(self):
        return [self.row('targeted_vs_unrestricted','targeted',0),
            self.row('targeted_vs_unrestricted','unrestricted',1),
            self.row('targeted_vs_baseline','targeted',0),
            self.row('targeted_vs_baseline','baseline',1),
            self.row('unrestricted_vs_baseline','unrestricted',0),
            self.row('unrestricted_vs_baseline','baseline',1)]
    def variant(self, ref,kind):
        out=[dict(row) for row in ref]
        for row in out:
            if row['role']=='targeted':
                if kind=='vp20':row['output_immediate_vp']='20';row['final_vp']='30'
                if kind=='extreme':row['output_die_raise_pips']='14'
        return out
    def test_controls_with_target_seat_only(self):
        base=self.reference()
        result=mod.calibrate(base,{k:self.variant(base,k) for k in ('disabled','extreme','vp20')})
        self.assertEqual(result['vp20']['targeted_matchups']['targeted_vs_unrestricted']['intervention']['output_immediate_vp_total'],20)
        self.assertIn('PASS',result['disabled']['untreated_opponent_control'])
    def test_rejects_leakage_into_untreated_matchup(self):
        base=self.reference();alter=self.variant(base,'vp20')
        alter[-1]['final_vp']='22'
        with self.assertRaisesRegex(RuntimeError,'leaked'):
            mod.calibrate(base,{'vp20':alter})
    def test_rejects_fake_positive_control(self):
        base=self.reference();alter=self.variant(base,'vp20')
        alter[0]['output_immediate_vp']='19'
        with self.assertRaisesRegex(RuntimeError,'exactly 20'):
            mod.calibrate(base,{'vp20':alter})
    def test_rejects_disabled_effect_with_output(self):
        base=self.reference();alter=self.variant(base,'disabled')
        alter[0]['output_die_raise_pips']='1'
        with self.assertRaisesRegex(RuntimeError,'disabled effect'):
            mod.calibrate(base,{'disabled':alter})

if __name__=='__main__': unittest.main()
