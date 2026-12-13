import xbmc, json, xbmcgui
def rpc(m,**args):
    return json.loads(xbmc.executeJSONRPC(json.dumps(dict(jsonrpc='2.0',id=1,method='Player.'+m,params=dict(playerid=1,**args))))).get('result',{})
p=rpc('GetProperties',properties=['subtitles','currentsubtitle','subtitleenabled'])
choices=[]
from tracks import subtitle
for code in ('en','zh'):
    track=subtitle(p.get('subtitles',[]),code)
    if track:choices.append((track['index'],track.get('name') or code))
if choices:
    choices.append(('off','Subtitles off'))
    current=p.get('currentsubtitle',{}).get('index') if p.get('subtitleenabled') else 'off'
    i=next((i for i,x in enumerate(choices) if x[0]==current),-1)
    idx,name=choices[(i+1)%len(choices)]
    rpc('SetSubtitle',subtitle=idx,enable=idx!='off')
    xbmcgui.Dialog().notification('AMZN View',name,time=1400,sound=False)
