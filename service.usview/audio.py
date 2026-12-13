import json, xbmc
def rpc(m,**args):
    return json.loads(xbmc.executeJSONRPC(json.dumps(dict(jsonrpc='2.0',id=1,method='Player.'+m,params=dict(playerid=1,**args))))).get('result',{})
def english():
    p=rpc('GetProperties',properties=['audiostreams','currentaudiostream'])
    tracks=p.get('audiostreams',[])
    if not tracks:return False
    normal=[s for s in tracks if s.get('language','').lower().startswith('en') and not s.get('isimpaired') and not s.get('isvisuallyimpaired') and not any(v in s.get('name','').lower() for v in ['descrip','narrat','commentary','[ad]','(ad)','dialogue boost','dialog boost'])]
    if normal:
        best=max(normal,key=lambda s:(s.get('isoriginal',False),s.get('channels',0),s.get('bitrate',0)))
        if p.get('currentaudiostream',{}).get('index')!=best['index']:
            rpc('SetAudioStream',stream=best['index'])
    return True
