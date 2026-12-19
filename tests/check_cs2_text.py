from pathlib import Path
import struct,io,re,sys
import json
if len(sys.argv)<2:
    raise SystemExit('Usage: python tests/check_cs2_text.py <path-to-game/csgo>')
base=Path(sys.argv[1])
f=io.BytesIO((base/'pak01_dir.vpk').read_bytes())
f.seek(28)
def string():
 a=f.tell()
 while f.read(1) not in (b'\0',b''):pass
 return f.getbuffer()[a:f.tell()-1].tobytes().decode()
while ext:=string():
 while path:=string():
  while name:=string():
   _,pre,idx,off,size,_=struct.unpack('<IHHIIH',f.read(18))
   head=f.read(pre)
   if ext=='txt' and name in ('csgo_schinese','csgo_english'):
    print(path,name,size)
    with (base/f'pak01_{idx:03}.vpk').open('rb') as v:
     v.seek(off)
     raw=head+v.read(size)
    data=raw.decode('utf-16' if raw.startswith(b'\xff\xfe') else 'utf-8-sig')

    source=dict(re.findall(r'^\s*"([^"]+)"\s*"([^"]*)"',data,re.M))
    code='zh_cn' if name=='csgo_schinese' else 'en_us'
    keys=json.loads(Path('tests/cs2-text-keys.json').read_text(encoding='utf8'))
    messages=json.loads(Path(f'src/main/resources/assets/pixelstrike/lang/{code}.json').read_text(encoding='utf8'))
    checked=set()
    for k,key in keys.items():
        label=k if k.startswith('item.') else 'pixelstrike.'+k
        value=source[key]
        if value.startswith('{funfact-d1, plural,'):
            value=value.split(' one{',1)[1].split('} other{',1)[0] if label.endswith('_one') else value.split(' other{',1)[1][:-2]
        value=value.replace('{g:player_name:oc:funfact-player-playerslot}','%s').replace('{d:funfact-d1}','%s')
        assert messages[label]==value.replace('%s1','%s').replace('{d:CT_alive}','%s').replace('{d:CT_total}','%s'),label
        checked.add(label)
    for x,y,key in [('have','have_detail','SFUI_Notice_Have_Bomb'),('planted','seconds','Cstrike_TitlesTXT_Bomb_Planted')]:
        x,y='pixelstrike.ui.'+x,'pixelstrike.ui.'+y
        assert messages[x]+r'\n'+messages[y]==source[key].replace('%s1','%s')
        checked.update([x,y])
    assert all(k in checked for k in messages if k.startswith(('pixelstrike.ui.','pixelstrike.tab.')))
    print(code,len(checked),'strings verified')
