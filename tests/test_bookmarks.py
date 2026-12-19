import sqlite3,sys,unittest,tempfile
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]/'service.usview'))
import bookmarks as b

class Resume(unittest.TestCase):
    def setUp(self):
        self.db=sqlite3.connect(':memory:')
        self.db.execute('CREATE TABLE catalog(id TEXT PRIMARY KEY,path TEXT,folder INTEGER,stamp INTEGER)')
        self.db.executemany('INSERT INTO catalog VALUES(?,?,0,1)',[(str(i),'plugin://test/?asin='+str(i)+'&name=example') for i in (1,2)])
        b.setup(self.db)
        b.index(self.db,[dict(id=str(i),title=str(i)+'. Example',folder=False) for i in (1,2)],'season','Series','Season 3')

    def tearDown(self):
        self.db.close()

    def test_short_session_and_end(self):
        b.save(self.db,'2',31,1000)
        self.assertEqual(b.recent(self.db)[0]['resume'],31)
        self.assertEqual(b.recent(self.db)[0]['title'],'Series · S3 · 2. Example')
        self.assertEqual([i['id'] for i in b.siblings(self.db,'2')],['1','2'])
        b.save(self.db,'2',999,1000,True)
        self.assertEqual(b.recent(self.db),[])

    def test_import_preserves_local_progress(self):
        with tempfile.TemporaryDirectory() as tmp:
            path=str(Path(tmp)/'video.db')
            db=sqlite3.connect(path)
            db.execute('CREATE TABLE resume_points(asin TEXT,resume REAL,updated_at INTEGER)')
            db.execute("INSERT INTO resume_points VALUES('1',677.8,10)")
            db.commit()
            db.close()
            b.legacy(self.db,path)
            self.assertEqual(b.recent(self.db)[0]['resume'],677)
            b.save(self.db,'1',701,2000)
            b.legacy(self.db,path)
            self.assertEqual(b.recent(self.db)[0]['resume'],701)
