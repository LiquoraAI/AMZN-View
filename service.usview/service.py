import sqlite3, hashlib, bookmarks, re
from ending import Ending
from seeking import SeekControl
import xbmcgui
import xbmc, os, json, secrets, threading, time, urllib.parse as url
from http.server import HTTPServer,BaseHTTPRequestHandler
from audio import select_audio
from tracks import subtitle
BASE='plugin://plugin.video.amazon-test/'
key=open(os.path.join(os.path.dirname(__file__),'key')).read().strip()
def rpc(method,**params):
    obj=json.loads(xbmc.executeJSONRPC(json.dumps(dict(jsonrpc='2.0',id=1,method=method,params=params))))
    if 'error' in obj: raise ValueError(obj['error']['code'])
    return obj['result']
def choose(lang):
    sub=rpc('Player.GetProperties',playerid=1,properties=['subtitles'])['subtitles']
    if lang=='off': sel='off'
    else:
        track=subtitle(sub,lang) or subtitle(sub,'en')
        if not track and not sub:return False
        sel=track['index'] if track else 'off'
    rpc('Player.SetSubtitle',playerid=1,subtitle=sel,enable=sel!='off')
    return True
import xbmcvfs, shutil
seek=SeekControl()
def mapping(enable):
    global seek
    seek=SeekControl()
    xbmcgui.Window(10000).clearProperty('AMZNSeek')
    target=xbmcvfs.translatePath('special://profile/keymaps/usview_cc.xml')
    if enable:shutil.copyfile(os.path.join(os.path.dirname(__file__),'keys.xml'),target)
    elif os.path.exists(target):os.remove(target)
    else:return
    xbmc.executebuiltin('Action(ReloadKeymaps)')
mapping(False)
pending=0
lang='zh'
active=False
player=xbmc.Player()
curtain=None
until=0
def hide():
    global curtain
    if curtain:
        curtain.close()
        curtain=None

def prepare():
    global curtain,until
    hide()
    window=xbmcgui.WindowDialog()
    image=os.path.join(os.path.dirname(__file__),'navy.png')
    window.addControl(xbmcgui.ControlImage(0,0,1280,720,image))
    window.addControl(xbmcgui.ControlLabel(0,282,1280,80,'AMZN View','font45','FF52C7FF',alignment=6))
    window.addControl(xbmcgui.ControlLabel(0,378,1280,54,'Preparing video...','font16','FFFFFFFF',alignment=6))
    until=time.monotonic()+50
    curtain=window
    window.show()

# Keep only plugin catalogue references, never signed media or license URLs.
store=xbmcvfs.translatePath('special://profile/addon_data/service.usview/')
os.makedirs(store,exist_ok=True)
db=sqlite3.connect(os.path.join(store,'catalog.db'))
db.execute('CREATE TABLE IF NOT EXISTS catalog (id TEXT PRIMARY KEY, path TEXT, folder INTEGER, stamp INTEGER)')
db.execute('CREATE TABLE IF NOT EXISTS handoff (slot INTEGER PRIMARY KEY, item TEXT, state TEXT, stamp INTEGER)')
bookmarks.setup(db)
bookmarks.legacy(db,xbmcvfs.translatePath('special://profile/addon_data/plugin.video.amazon-test/videoCache.db'))
position=duration=last_write=0
target=None
dialog_handled=False
def remember(state):
    with db:
        db.execute('INSERT OR REPLACE INTO handoff VALUES(1,?,?,?)',(current,state,int(time.time())))
def lookup(k):
    row=db.execute('SELECT path,folder FROM catalog WHERE id=?',(k,)).fetchone()
    if not row or not row[0].startswith(BASE):raise ValueError('expired')
    return row
def save(path,folder):
    k=hashlib.sha256((key+path).encode()).hexdigest()[:32]
    db.execute('INSERT OR REPLACE INTO catalog VALUES(?,?,?,?)',(k,path,int(folder),int(time.time())))
    return k
current=''
next_title=''
ending=Ending()
result=''
def finish():
    global active,pending,current
    active=False
    pending=0
    hide()
    mapping(False)
    bookmarks.save(db,current,position,duration,result in ('next','ended') or ending.near)
    remember(result or ('ended' if ending.near else 'stopped'))
    current=''
    xbmc.executebuiltin('StartAndroidActivity(tv.local.usview)')

def poll():
    global pending,active,result,position,duration,last_write,target,dialog_handled
    now=time.monotonic()
    if pending and not active and target is not None and not dialog_handled and xbmc.getCondVisibility('Window.IsActive(contextmenu)'):
        # Only accept the resume entry if the focused option contains a timestamp.
        label=xbmc.getInfoLabel('System.CurrentControl')
        if re.search(r'\d+:\d\d:\d\d',label):
            dialog_handled=True
            if not target:rpc('Input.Down')
            rpc('Input.Select')
    if curtain and (now>until or
                    (player.isPlayingVideo() and xbmc.getCondVisibility('Window.IsActive(fullscreenvideo)')) or any(
        xbmc.getCondVisibility('Window.IsActive('+name+')') for name in
        ('yesnodialog','okdialog','selectdialog','virtualkeyboard','numericinput','contextmenu'))):
        hide()
    if pending and now>pending:
        pending=0
        if not active:
            result='failed'
            finish()
            return
    if not (pending or active):return
    if player.isPlayingVideo():
        if not active:
            active=True
            mapping(True)
        pos,total=player.getTime(),player.getTotalTime()
        if total>0 and pos>=0:
            if target is not None:
                if not player.isPlayingVideo() or not xbmc.getCondVisibility('Window.IsActive(fullscreenvideo)'):return
                if abs(pos-target)>3:
                    player.seekTime(min(target,max(0,total-2)))
                    target=None
                    return
                target=None
            position,duration=pos,total
            if now-last_write>=5 and position>=5:
                bookmarks.save(db,current,position,duration)
                last_write=now
        seek.poll(xbmcgui.Window(10000),player,now)
        if pending and select_audio() and choose(lang):
            pending=0
        was_near=ending.near
        action=ending.tick(player.getTime(),player.getTotalTime(),now,
                           xbmc.getCondVisibility('Player.Paused'),bool(next_title))
        if was_near!=ending.near:remember('near' if ending.near else 'playing')
        if action=='offer':
            if xbmcgui.Dialog().yesno('AMZN View  |  Up next',next_title,
                                     nolabel='Keep watching',yeslabel='Play next',autoclose=10000)==1:
                result='next'
                ending.stopping=True
                player.stop()
        elif action=='finish':
            result='ended'
            player.stop()
    elif active:
        finish()

def request(data):
    global pending,lang,current,next_title,ending,result,position,duration,last_write,target,dialog_handled
    op=data['op']
    if op=='recent':return dict(items=bookmarks.recent(db))
    if op=='siblings':return dict(items=bookmarks.siblings(db,data['id']))
    if op=='point':
        row=db.execute('SELECT pos FROM points WHERE id=?',(data['id'],)).fetchone()
        return dict(pos=row[0] if row else 0)
    if op=='outcome':
        row=db.execute('SELECT item,state,stamp FROM handoff WHERE slot=1').fetchone()
        if row and row[0]==data.get('id') and time.time()-row[2]<7200 and not active and not pending:
            return dict(state=row[1])
        return dict(state='')
    if op=='ping':return dict(ready=True)
    if op=='tracks':
        return rpc('Player.GetProperties',playerid=1,properties=['audiostreams','subtitles','currentaudiostream','currentsubtitle','subtitleenabled'])
    if op=='transition':
        return dict(mask=curtain is not None,fullscreen=bool(xbmc.getCondVisibility('Window.IsActive(fullscreenvideo)')),
                    video=player.isPlayingVideo(),seconds=int(player.getTime()) if player.isPlayingVideo() else 0)
    if op=='prepare' and not lookup(data['id'])[1]:
        prepare()
        return {}
    if op=='return':
        xbmc.executebuiltin('StartAndroidActivity(tv.local.usview)')
        return {}
    if op=='search': path=BASE+'?mode=Search&searchstring='+url.quote_plus(data['q'][:90])
    elif op=='home':path=BASE
    else:
        path,folder=lookup(data['id'])
        if op=='play' and not folder:
            if active or pending:raise ValueError('busy')
            current=data['id']
            position=duration=last_write=0
            target=max(0,int(data['start'])) if 'start' in data else None
            dialog_handled=False
            next_title=data.get('next','')[:140]
            ending=Ending()
            result=''
            remember('playing')
            lang=data['lang']
            pending=time.monotonic()+90
            rpc('Player.Open',item=dict(file=path))
            return {}
        if op!='list' or not folder:raise ValueError()
    files=rpc('Files.GetDirectory',directory=path,media='files',properties=['art','plot','duration','thumbnail'])['files']
    out=[]
    for it in files:
        p=it['file']
        if not p.startswith(BASE):continue
        mode=url.parse_qs(url.urlparse(p).query).get('mode',[''])[0]
        if mode not in ('getPage','PlayVideo'):continue
        folder=mode!='PlayVideo'
        k=save(p,folder)
        art=it.get('art',{})
        img=art.get('thumb') or art.get('poster') or it.get('thumbnail','') or art.get('fanart','')
        if img.startswith('image://'):img=url.unquote(img[8:].rstrip('/'))
        out.append(dict(id=k,title=it['label'],folder=folder,plot=it.get('plot',''),image=img,duration=it.get('duration',0)))
    bookmarks.index(db,out,data.get('id',''),data.get('series','')[:180],data.get('season','')[:100])
    db.execute('DELETE FROM catalog WHERE id NOT IN (SELECT id FROM points WHERE pos>=5) AND stamp < ?', (int(time.time())-30*86400,))
    db.commit()
    return dict(items=out)
class Handler(BaseHTTPRequestHandler):
    def log_message(self,*args):pass
    def do_POST(self):
        self.connection.settimeout(4)
        n=int(self.headers.get('Content-Length','0'))
        if n>4096 or not secrets.compare_digest(self.headers.get('X-USView',''),key):return self.send_error(403)
        try:obj=request(json.loads(self.rfile.read(n)))
        except Exception as e:
            xbmc.log('USView '+type(e).__name__,xbmc.LOGWARNING)
            obj={'error':'unavailable'}
        b=json.dumps(obj).encode()
        self.send_response(200)
        self.send_header('Content-Length',str(len(b)))
        self.end_headers()
        self.wfile.write(b)
mon=xbmc.Monitor()
class Server(HTTPServer):allow_reuse_address=True
with Server(('127.0.0.1',38476),Handler) as srv:
    srv.timeout=.4
    while not mon.waitForAbort(.025):
        srv.timeout=.1 if active else .4
        srv.handle_request()
        try:poll()
        except Exception as e:xbmc.log('USView poll '+type(e).__name__,xbmc.LOGWARNING)
