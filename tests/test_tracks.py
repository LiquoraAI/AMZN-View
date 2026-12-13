import sys, unittest
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]/'service.usview'))
from tracks import audio, subtitle

class Tracks(unittest.TestCase):
    def test_audio(self):
        en=dict(language='eng',isoriginal=True)
        zh=dict(language='chi',name='Mandarin')
        options=[en,dict(language='zh',name='Cantonese'),dict(language='zh',name='Audio Description')]
        self.assertEqual(audio(options),en)
        self.assertEqual(audio(options+[zh]),zh)

    def test_subtitles(self):
        cc=dict(language='eng',name='English [CC]')
        options=[dict(language='zh-Hant'),dict(language='zh-CN',isforced=True),dict(language='en'),cc]
        self.assertIsNone(subtitle(options,'zh'))
        self.assertEqual(subtitle(options,'en'),cc)
        zh=dict(language='zho',name='Chinese (Hans)')
        self.assertEqual(subtitle(options+[zh],'zh'),zh)
