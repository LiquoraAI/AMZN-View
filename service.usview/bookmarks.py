import json, sqlite3, time
from urllib.parse import urlparse, parse_qs

def setup(db):
    db.execute('CREATE TABLE IF NOT EXISTS points (id TEXT PRIMARY KEY, pos INTEGER, total INTEGER, stamp INTEGER)')
    db.execute('CREATE TABLE IF NOT EXISTS cards (id TEXT PRIMARY KEY, metadata TEXT, parent TEXT, num INTEGER)')

def legacy(db, path):
    # Read only the installed add-on's local playback positions. Never change its database.
    try:
        source=sqlite3.connect('file:'+path+'?mode=ro',uri=True,timeout=.3)
        try:
            rows=source.execute('SELECT asin,resume,updated_at FROM resume_points ORDER BY updated_at DESC LIMIT 100').fetchall()
        finally:
            source.close()
    except sqlite3.Error:
        return
    if not rows:return
    by_asin={}
    for key,link in db.execute('SELECT id,path FROM catalog WHERE folder=0 ORDER BY stamp'):
        args=parse_qs(urlparse(link).query)
        if args.get('trailer',['0'])[0]=='0' and 'asin' in args:
            by_asin[args['asin'][0]]=(key,args.get('name',[''])[0])
    with db:
        for asin,pos,stamp in rows:
            if asin not in by_asin:continue
            key,title=by_asin[asin]
            db.execute('INSERT OR IGNORE INTO points VALUES(?,?,0,?)',(key,int(pos),stamp))
            db.execute('INSERT OR IGNORE INTO cards VALUES(?,?,?,0)',(key,json.dumps(dict(id=key,title=title,folder=False)),''))

def index(db,items,parent,series,season):
    for num,card in enumerate(items):
        if card['folder']:continue
        if series and season:
            card.update(series=series,season=season)
        elif db.execute("SELECT 1 FROM cards WHERE id=? AND parent!=''",(card['id'],)).fetchone():
            continue
        db.execute('INSERT OR REPLACE INTO cards VALUES(?,?,?,?)',(card['id'],json.dumps(card),parent if series and season else '',num))

def save(db,key,pos,total,finished=False):
    if not key or total<=0:return
    with db:
        db.execute('INSERT OR REPLACE INTO points VALUES(?,?,?,?)',(key,0 if finished else int(pos),int(total),int(time.time())))

def recent(db):
    items=[]
    for raw,pos,total in db.execute('''SELECT metadata,pos,total FROM points JOIN cards USING(id)
            JOIN catalog USING(id) WHERE pos>=5 ORDER BY points.stamp DESC LIMIT 40'''):
        card=json.loads(raw)
        card.update(resume=pos,duration=total or card.get('duration',0))
        if card.get('series'):
            card['title']=card['series']+' · '+card['season'].replace('Season ','S')+' · '+card['title']
        items.append(card)
    return items

def siblings(db,key):
    return [json.loads(row[0]) for row in db.execute("""SELECT metadata FROM cards WHERE parent!=''
            AND parent=(SELECT parent FROM cards WHERE id=?) ORDER BY num""",(key,))]
