import sys, unittest
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]/'service.usview'))
from ending import Ending

class EndingTests(unittest.TestCase):
    def test_single_offer(self):
        e=Ending()
        self.assertIsNone(e.tick(800,1000,1,False,True))
        self.assertEqual(e.tick(920,1000,2,False,True),'offer')
        self.assertIsNone(e.tick(930,1000,12,False,True))
        e.tick(300,1000,14,False,True)
        self.assertFalse(e.near)

    def test_pause_and_stall(self):
        e=Ending()
        self.assertIsNone(e.tick(996,1000,0,False,False))
        self.assertIsNone(e.tick(996,1000,60,True,False))
        self.assertIsNone(e.tick(996,1000,61,False,False))
        self.assertEqual(e.tick(996,1000,87,False,False),'finish')

    def test_last_episode(self):
        e=Ending()
        self.assertIsNone(e.tick(940,1000,0,False,False))
        self.assertEqual(e.tick(999.5,1000,60,False,False),'finish')
        self.assertIsNone(e.tick(999.5,1000,61,False,False))
