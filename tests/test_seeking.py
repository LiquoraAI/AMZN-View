import sys, unittest
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]/'service.usview'))
from seeking import SeekControl

class Seeking(unittest.TestCase):
    def test_repeat(self):
        c=SeekControl()
        self.assertEqual(c.target('right',1,30,100),40)
        self.assertIsNone(c.target('right',1.4,40,100))
        self.assertEqual(c.target('right',1.7,40,100),50)
        self.assertEqual(c.target('left',1.8,50,100),40)

    def test_limits(self):
        c=SeekControl()
        self.assertEqual(c.target('left',1,3,45),0)
        self.assertEqual(c.target('right',2,39,45),44)
        self.assertIsNone(c.target('left',3,0,0))
