import json, xbmc
def rpc(m,**args):
    return json.loads(xbmc.executeJSONRPC(json.dumps(dict(jsonrpc='2.0',id=1,method='Player.'+m,params=dict(playerid=1,**args))))).get('result',{})
from tracks import audio
def select_audio():
    p=rpc('GetProperties',properties=['audiostreams','currentaudiostream'])
    tracks=p.get('audiostreams',[])
    if not tracks:return False
    best=audio(tracks)
    if best and p.get('currentaudiostream',{}).get('index')!=best['index']:
        return rpc('SetAudioStream',stream=best['index'])=='OK'
    return True
