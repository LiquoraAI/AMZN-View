import xbmc, json, xbmcgui
def rpc(m,**args):
    return json.loads(xbmc.executeJSONRPC(json.dumps(dict(jsonrpc='2.0',id=1,method='Player.'+m,params=dict(playerid=1,**args))))).get('result',{})
p=rpc('GetProperties',properties=['subtitles','currentsubtitle','subtitleenabled'])
choices=[]
for code,marker,label in [('en','cc','English CC'),('zh','hans','Chinese (Simplified)')]:
    tracks=[s for s in p.get('subtitles',[]) if s.get('language','').lower().startswith(('zh','chi','cmn') if code=='zh' else ('en',)) and not s.get('isforced') and 'forced' not in s['name'].lower()]
    if tracks:choices.append((max(tracks,key=lambda s:marker in s['name'].lower())['index'],label))
if choices:
    choices.append(('off','Subtitles off'))
    current=p.get('currentsubtitle',{}).get('index') if p.get('subtitleenabled') else 'off'
    i=next((i for i,x in enumerate(choices) if x[0]==current),-1)
    idx,name=choices[(i+1)%len(choices)]
    rpc('SetSubtitle',subtitle=idx,enable=idx!='off')
    xbmcgui.Dialog().notification('US View',name,time=1400,sound=False)
