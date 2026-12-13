import re

def label(s):
    return (s.get('language','')+' '+s.get('name','')).lower().replace('_','-')

def chinese(s):
    return bool(re.search(r'\b(zh|zho|chi|cmn|chinese|mandarin)\b|中文|普通话|国语|國語',label(s)))

def english(s):
    return bool(re.search(r'\b(en|eng|english)\b',label(s)))

def subtitle(tracks,code):
    valid=[s for s in tracks if not s.get('isforced') and 'forced' not in label(s)]
    if code=='zh':
        return next((s for s in valid if chinese(s) and
                     re.search(r'hans|simplified|简体|簡體|\b(cn|sg|chs)\b',label(s))
                     and not re.search('hant|traditional|繁體|繁体',label(s))),None)
    return max((s for s in valid if english(s)),default=None,
               key=lambda s:bool(re.search(r'\b(cc|sdh)\b|closed caption',label(s))) or s.get('isimpaired',False))

def audio(tracks):
    def priority(s):
        if s.get('isimpaired') or s.get('isvisuallyimpaired') or any(v in label(s) for v in
                ('descrip','narrat','commentary','[ad]','(ad)','dialogue boost','dialog boost','口述','解说')):
            return 0
        if chinese(s) and not re.search('yue|cantonese|粤语|粵語|廣東話|广东话',label(s)):
            return 3 if re.search('mandarin|普通话|國語|国语|cmn|zh-cn',label(s)) else 2
        return int(english(s))
    return max((s for s in tracks if priority(s)),default=None,
               key=lambda s:(priority(s),s.get('isoriginal',False),s.get('channels',0),s.get('bitrate',0)))
