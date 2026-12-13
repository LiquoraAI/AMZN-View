import xbmcgui
import xbmc, os, json, secrets, threading, time, urllib.parse as url
from http.server import HTTPServer,BaseHTTPRequestHandler
from audio import english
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
        candidates=[s for s in sub if s.get('language','').lower().startswith(('zh','chi','cmn') if lang=='zh' else ('en',)) and not s.get('isforced') and 'forced' not in s['name'].lower()]
        if not candidates:return False
        sel=max(candidates,key=lambda s:('cc' if lang=='en' else 'hans') in s['name'].lower())['index']
    rpc('Player.SetSubtitle',playerid=1,subtitle=sel,enable=lang!='off')
    return True
import xbmcvfs, shutil
def mapping(enable):
    target=xbmcvfs.translatePath('special://profile/keymaps/usview_cc.xml')
    if enable:shutil.copyfile(os.path.join(os.path.dirname(__file__),'keys.xml'),target)
    elif os.path.exists(target):os.remove(target)
    else:return
    xbmc.executebuiltin('Action(ReloadKeymaps)')
mapping(False)
pending=0
lang='en'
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
    window.addControl(xbmcgui.ControlLabel(0,282,1280,80,'US  view','font45','FF52C7FF',alignment=6))
    window.addControl(xbmcgui.ControlLabel(0,378,1280,54,'Preparing video...','font16','FFFFFFFF',alignment=6))
    until=time.monotonic()+50
    curtain=window
    window.show()

def poll():
    global pending,active
    if curtain and (time.monotonic()>until or
                    (player.isPlayingVideo() and xbmc.getCondVisibility('Window.IsActive(fullscreenvideo)')) or any(
        xbmc.getCondVisibility('Window.IsActive('+name+')') for name in
        ('yesnodialog','okdialog','selectdialog','virtualkeyboard','numericinput','contextmenu'))):
        hide()
    if pending and time.monotonic()>pending:pending=0
    if not (pending or active):return
    if player.isPlayingVideo():
        if pending:
            if not active:
                active=True
                mapping(True)
            if english() and choose(lang):
                pending=0
                xbmc.log('USView subtitle '+lang,xbmc.LOGINFO)
    elif active:
        pending=0
        active=False
        mapping(False)
        xbmc.executebuiltin('StartAndroidActivity(tv.local.usview)')
items={}
def request(data):
    global pending,lang
    op=data['op']
    if op=='ping':return dict(ready=True)
    if op=='transition':
        return dict(mask=curtain is not None,fullscreen=bool(xbmc.getCondVisibility('Window.IsActive(fullscreenvideo)')),
                    video=player.isPlayingVideo(),seconds=int(player.getTime()) if player.isPlayingVideo() else 0)
    if op=='prepare' and data.get('id') in items and not items[data['id']][1]:
        prepare()
        return {}
    if op=='return':
        xbmc.executebuiltin('StartAndroidActivity(tv.local.usview)')
        return {}
    if op=='search': path=BASE+'?mode=Search&searchstring='+url.quote_plus(data['q'][:90])
    elif op=='home':path=BASE
    else:
        path,folder=items[data['id']]
        if op=='play' and not folder:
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
        k=secrets.token_hex(12)
        folder=mode!='PlayVideo'
        items[k]=(p,folder)
        art=it.get('art',{})
        img=art.get('thumb') or art.get('poster') or it.get('thumbnail','') or art.get('fanart','')
        if img.startswith('image://'):img=url.unquote(img[8:].rstrip('/'))
        out.append(dict(id=k,title=it['label'],folder=folder,plot=it.get('plot',''),image=img,duration=it.get('duration',0)))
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
        srv.handle_request()
        try:poll()
        except Exception as e:xbmc.log('USView poll '+type(e).__name__,xbmc.LOGWARNING)
