from pathlib import Path
import os,json,zipfile
from math import sin,cos
from PIL import Image,ImageColor,ImageDraw,ImageFont
source=Path(__file__).resolve()
out=source.parent
if out.parts[-3:]==('tests','preview','squad'):
 out=out.parents[2]/'build'/'StrikeSquad'
out.mkdir(exist_ok=True,parents=True)
os.chdir(out)
names=['sailor','braids','phones','ribbon','hood']
def make(t,style,classic):
 # 0-5 gear, 6-9 team, a-g hair, h-l complexion, m-p eyes, q-t trim
 P=dict(zip('0123456789abcdefghijklmnopqrst',('#'+x for x in (
 ('201b32 32283f 48364e 704462 977185 d6b6bd bf365d f45481 ff90af ffd3d7 a96084 c47a91 eb9fae f9c2c6 ffd2d1 ffdfd9 fff1e9 e98283 f5af98 ffd2b6 ffe4cd fff0df 704254 a4422b f99432 ffe473 fff9e6 ffd16d ef6841 99374b' if t else
 '111931 202d49 344469 5475a1 849fbd bacee2 2858a5 509de2 8ed6ff d1f4ff 39467b 6679ae 93ade1 bbd7fa d9eafd eff8ff ffffff eb919e f6b59f ffd9c3 ffead5 fff4e3 222047 2e53a0 229edf 6ff9ff ffffff 62f1ee 2789ae 345481').split()))))
 P.update(dict(zip('ijkluvwxyz',('#'+c for c in 'f9cdd0 ffe2db fff0e6 fff4ed ffffff f8fcfe ecf3fb d3deef 929fbe 525978'.split()))))
 if style:
  # Hair and iris ramps are independent of the two team accent palettes.
  hair=[
   ['2c507d 477aab 61a6cc 90cbe8 b0e1f6 d1f3ff e9fcff','465683 656fa6 858ac2 a6a9db c3c8ed e2e4fc f4f6ff','6b799c 879cb8 adc1de d7e6f0 eaf4fa f4fbff ffffff','25417f 3967a4 598ccc 81b9e8 a4cffa c8e2ff e8f7ff'],
   ['99556f b66b85 d48398 e89aaa ffb5ba ffcdcc ffe2d6','89506f a56a90 c384a6 de9bbe f5b7cf ffd5db ffece3','935771 b47278 d3928a f4c2ab ffdfc8 fff0dc fff9e9','a5536c c86b7e e78795 f8a3a5 ffbcb7 ffd2c7 fff1db']]
  eyes=[['236276 37b5b1','795020 efb343','4649a6 9890eb','245194 5acce9'],
        ['74375d e8709b','504094 a98bea','387268 6cc4a3','a14540 ff975b']]
  P.update(zip('abcdefgno',['#'+c for c in (hair[t][style-1]+' '+eyes[t][style-1]).split()]))
 im=Image.new('RGBA',(64,64))
 mesh=[]
 def box(name,uv,pos,size,base,coat):
  w,h,d=size
  for layer,faces in enumerate((base,coat)):
   u,v=uv[layer]
   pad=(.5 if name=='head' else .25)*layer
   for face,(offset,row,W,H) in enumerate([(0,d,d,h),(d,d,w,h),(d+w,d,d,h),(2*d+w,d,w,h),(d,0,w,d),(d+w,0,w,d)]):
    data=faces[face] or '.'
    if isinstance(data,str):data=data.split()
    if len(data)==1:data=data*H
    assert len(data)==H,(name,face,data)
    for j,line in enumerate(data):
     if len(line)==1:line*=W
     assert len(line)==W,(name,face,line)
     for i,k in enumerate(line):
      if k=='.':
       assert layer
       continue
      x,y=u+offset+i,v+row+j
      assert not im.getpixel((x,y))[3]
      im.putpixel((x,y),ImageColor.getrgb(P[k])+(255,))
      def pt(a,b):
       A,B=2*(i+a)/W-1,2*(j+b)/H-1
       vec=[(-1,B,A),(A,B,1),(1,B,-A),(-A,B,-1),(A,-1,B),(A,1,-B)][face]
       return [round(t+(l/2+pad)*s,4) for t,l,s in zip(pos,size,vec)]
      mesh.append([layer,face,P[k],[pt(0,0),pt(1,0),pt(1,1),pt(0,1)],name])
 def rev(a):return [s[::-1] for s in a.split()]

 # Soft fringe on the hat layer, dark upper lashes and blush below the eyes.
 P.update(A='#fff9f5',B='#ffede9' if t else '#eef6ff',
          C='#f59aaa' if t else '#f4a5b3',D='#ffdf89',E='#e58b51',
          F='#492d4c' if t else '#272447',G='#ffb8ba')
 side='bcddecbb cdeeedcc efggfedd deefedec cddedcdc bcdccdbb bcbcccbc ababbcba'
 face='AAcddcAA BCAeeACB BCdccdCB ciiiiijc bFmjjmFb cqnjjnqc cqokkoqc cGjkkjGc'
 bangs='.A....A. A.AeeA.A B.efge.B .eefdef. dd.e..cd c......d b......c a......b'
 ear='........ ........ ........ ........ ........ ........ .A....A. .A....A.'
 headset='........ ......eA ...e..dB ..9.ed.. .8D8..cc ..7..d.b .bc..c.a .ba..b..'
 rear='........ .dc..cd. .e.ef.e. .dcedcd. ..bedcb. .78dc87. ..6DE6.. ..6cc6..'
 if style==1:
  bangs='.A....A. A.AefA.A B.dffd.B .edde9e. dd.d.87d c......c b......c a......b'
  headset='........ ......eA ....e.dB .89...c. 8997..cd .67..d.b .bd..c.a .ca..ba.'
  rear='........ .d....e. .c.de.d. .cebbec. dcb..bcd 97....79 8E....E8 bd....db'
 elif style==2:
  bangs='.A....A. A.AdcA.A B.effe.B .gfe7cd. cd.6..bc 1......1 2......2 a......b'
  ear='........ ........ ........ 12222221 34444443 ........ .A....A. .A....A.'
  headset='...13... ...14..A ...13..B ..2112.. .218812. .219q12. ..1771.. ...00...'
  rear='........ .e....e. .d.ff.d. ..eddc.. 1..cc..1 2ab..ba2 .dc..cd. ..b..b..'
 elif style==3:
  bangs='.A....A. A.AeeA.A B.efde.B .78fedc. 6D7..edc c......d a......c b......b'
  headset='........ ......eA .....98B ....9897 ....7D7. ...d.78c ..ca..7b .a..c.b.'
  rear='........ .d....d. .ecddce. .99..99. 98777789 76.DE.67 .677776. .6cddc6.'
 elif style==4:
  bangs='.A....A. A.AedA.A B.dfee.B .ec98de. c7.8d.cd b......c a......b b......a'
  headset='........ ......eA ..e...dB ...u..8. ..uDu.7c ...u..ca .b..d..b .a..c...'
  rear='........ .d....d. .ef..fe. ..cddc.. .dc..cd. .cbbcb.c .bc..cb. .ab..ba.'
 if t:
  bangs=rev(bangs)
 box('head',[(0,0),(32,0)],(0,-12,0),(8,8,8),
 [side,face,rev(side),'bccdddcb cddeeedc deffgfed eddefedd cdcddcdc bcbcdccb abcbacbb aababbab','ccddcdcc cdeedddc deeffeed efggfefe deefedef cddeedee edcdedcd fedddedf','aabbbbaa abccccba abccdcba abbccbba abciicba bciijiib cijjjjic cjkkkkjc'],
 [headset,bangs,rev(headset),rear,ear,None])
 # Sailor collar, pleats and a raised neck bow. Hair continues onto the jacket.
 edge='8 w x w v w v w x 1 3 2'
 body='89ijji98 789kk987 37899873 w278872w vw7667wv uvwvvwvu vuvwwvuv wvvuuvvw xwvuvvwx 12222221 23422342 32423423'
 trim='dc....89 ed7..89. dc76677. cb8DD88. bc6776.v a.7..7.w .76..67. ........ .v....v. ..6DE6.. .3....3. .3....3.'
 back='78ijji87 78899887 78888887 w788887w vw7777wv uvwxxwvu vuvvvvuv wvvuuvvw wxvuvvxw 12222221 23422342 32423423'
 collar='89cddc98 9bdeedb9 8bcddcb8 .8bccbc. .8acddc. ..abcdb. ...acbc. ....ab.. .....a.. ...77... .3....3. .3....3.'
 if style==1:
  # Alternating highlights describe two interleaved strands in each braid.
  trim='bc....cb cd8..8dc db.77.bd bc6DD6cb ca.66.ac bc7..7cb ca....ac 67....76 7D....D7 ab.99.ba .b....b. .2....2.'
  collar='cde..edc bcd88dcb ab.99.ba .a7..7a. ..7997.. ...66... ........ ........ ........ ...77... .3....3. .3....3.'
 elif style==2:
  edge='8 7 3 2 2 2 2 1 8 w 2 3'
  body='87ijji78 387kk783 238ww832 232uu232 322uv223 232vv232 222uv222 121vv121 788ww887 wvvuvvvw 23322332 32422423'
  back='78ijji87 38877883 23888832 32333323 23322332 23333332 23233232 12222221 78899887 wvvuvvvw 23322332 32422423'
  collar='.bcedcb. .cdefdc. ..cddc.. ..bcb... ...a.... ........ ........ .2....2. .88..88. ........ ........ ........'
  trim='cc....cb bd9..9dc ac.7..ba .b7D77c. ..3.7.9. ..2..2.. .4....4. 4......4 88....88 ........ .3....3. .3....3.'
 elif style==3:
  trim='bc....cb cd7..7dc dc6776cd cb7DE7bc ac6..6ca ab7..7ba .a....a. ........ ........ .78DD87. ........ .3....3.'
  collar='.78ed87. .6dfed6. .7eefe7. .6dedc6. .bcddcc. .cdfedb. .cdefdc. .bcdcdb. .abcdbc. ..bcacb. ..ab.a.. ...a....'
 elif style==4:
  edge='8 8 7 8 9 8 8 7 8 7 2 2'
  body='78ijji87 889kk988 78999887 898vv898 898vv898 888vv888 788vv887 78988987 88999988 67888876 23322332 32422423'
  trim='bd....db cd9889dc dc7887cd bv....vb av.88.va .vu99uv. .Du99uD. ..7..7.. .7....7. .8....8. ........ ........'
  back='78999987 89999998 89988998 78999987 78899887 77888877 87777778 89888898 88999988 67888876 23322332 32422423'
  collar='8cd..dc8 9bcddcb9 9.abbc.9 8.9.a9.8 .8.99.8. ..8888.. ...77... ........ ........ .8....8. ........ ........'
 if t:
  trim=rev(trim)
  collar=rev(collar)
 box('body',[(16,16),(16,32)],(0,-2,0),(8,12,4),
     [edge,body,edge,back,'8','2'],[None,trim,None,collar,None,None])
 for left in (0,1):
  def flip(a):return rev(a) if left else a
  arm='89w v89 uvv wvv 788 989 ijj jkk kkk kkk kkj jkk'
  outer='w89w 8998 vuuv wvvw 7887 8998 ijji jkkj kkkk kkkk kkkk jkkj'
  cuff='8 9 v . 7 9 . . . . . .'.split()
  fold='89. 9v. vvu v.. 778 99v ... ... ... ... ... ...'.split()
  if left:
   cuff[9:11]=fold[9:11]=['v','8'] if t else ['8','v']
  shoulder='8'
  if style==1:
   arm='789 899 vuv uvv vv9 789 899 wvv vuu vuv 788 jkk'
   outer='7887 8998 vuuv vuuv wvvw 7887 8998 wvvw vuuv wvvw 7887 jkkj'
   cuff='8 9 v . w 7 8 . . v 8 .'.split()
   fold='89. 9.. .uv ... w.. 788 99. ... ... v.. 899 ...'.split()
  if style in (2,4):
   shoulder='8'
   outer='7887 8998 7887 8998 7887 7887 8998 7887 7887 8998 vuuv jkkj'
   arm='789 899 788 899 788 789 899 788 789 899 vuu jkk'
   cuff='8 9 . v . . 8 . . 9 v .'.split()
   fold='89. 9.. ... vu. ... ... .89 8.. .8. 9.. uvv ...'.split()
   if style==2:
    arm='988 v98 uv9 vuv vuw uvw vwv uvw vuw wvx 788 jkk'
    outer='8998 9uu9 vuuv wuuw wvvw vuuv wvvw vuuv wvvw xwwx 7887 jkkj'
    cuff='8 9 . . . . . . . w 8 .'.split()
    fold='89. .89 ..8 ... u.. ... .w. u.. ... wv. 899 ...'.split()
  if style==3:
   cuff=' . . v 9 . v w . v w 9 .'.split()
   arm='789 899 vuv 989 vuv wvv vuu uvv vuv wvv 899 jkk'
   outer='7887 8998 vuuv 9889 vuuv wvvw vuuv vuuv vuuv wvvw 8998 jkkj'
   fold='... ... .vu 989 ... .uv w.. ... .vu w.. 899 ...'.split()
  if classic:
   arm=' '.join(s+s[-1] for s in arm.split())
   fold=[s+s[-1] if len(s)>1 else s for s in fold]
  width=4 if classic else 3
  center=((4+width/2)*(1 if left else -1),-2 if classic else -1.5,0)
  box('arm'+str(left),[(32,48),(48,48)] if left else [(40,16),(40,32)],center,(width,12,4),
   [outer,flip(arm),outer,arm,shoulder,'j'],[cuff,flip(' '.join(fold)),cuff,fold,None,None])
  # Match the pleats at the hips, then shade the stockings and separate soles.
  leg='2121 2131 2131 1121 ijji jkkj 7997 uuvu wvvw 8998 3242 1221'
  hem='3.2. 3.2. 3.2. 7887 .... .... 8998 .... .... 8uu8 38.2 1221'
  inner='2 2 2 1 i j 8 v v 8 2 1'
  if style==1:
   leg='2121 2131 2131 1121 ijji 8998 vuuv wvvw vuuv 7887 3453 1221'
   hem='3.2. 3.2. 3.2. 7887 .... 8998 .... .... .... 8998 2uu2 2332'
   inner='2 2 2 1 i 8 v w v 7 3 1'
  elif style==2:
   leg='2232 2322 1121 ijji jkkj 7887 2332 1221 2332 1221 7887 1111'
   hem='82.. 7... 2.3. .... .... 8998 .... .... .... .88. 2332 0110'
   inner='2 2 1 i j 8 2 1 2 1 7 1'
  elif style==3:
   leg='8787 8686 8686 7676 ijji jkkj 8998 vuuv uuvu 8998 7887 2332'
   hem='8.7. 8.7. 8.7. 9889 .... .... 8998 .... .... 8uu8 7997 2332'
   inner='8 7 7 6 i j 8 v v 8 7 2'
  elif style==4:
   leg='2342 2332 1221 ijji jkkj kkkk 7887 vuuv wvvw 8998 7887 2332'
   hem='3.4. 2.3. 7887 .... .... .... 8998 .... .... 8998 7887 2332'
   inner='2 2 1 i j k 7 v w 8 7 2'
  box('leg'+str(left),[(16,48),(0,48)] if left else [(0,16),(0,32)],(2 if left else -2,10,0),(4,12,4),
   [inner if left else leg,flip(leg),leg if left else inner,leg if left else rev(leg),'2','x'],
   [None if left else hem,flip(hem),hem if left else None,hem if left else rev(hem),None,None])
 name=('classic/' if classic else 'slim/')+('t' if t else 'ct')+'_'+names[style]
 im.save(name+'.png')

 return mesh
for d in ['classic','slim']:Path(d).mkdir(exist_ok=True)
variants=[make(t,i,c) for c in [False,True] for t in [0,1] for i in range(5)]

def render(v,a):
 scale=38
 img=Image.new('RGBA',(960,1440))
 dr=ImageDraw.Draw(img)
 polys=[]
 for layer,face,k,points,part in variants[v]:
  tilt=.12
  poly=[];depth=0
  for x,y,z in points:
   X=x*cos(a)-z*sin(a)
   Z=x*sin(a)+z*cos(a)
   depth+=Z-tilt*y
   poly.append((round(480+scale*X),round(720+scale*(y+tilt*Z))))
  (x,y),(u,w),_,(r,b)=poly
  if not (layer and part=='head') and ((u-x)*(b-y)-(w-y)*(r-x))*(1)<=0:continue
  color=tuple(round(a*[.82,1,.86,.97,1,.7][face]) for a in ImageColor.getrgb(k))
  polys.append((depth,poly,color))
 for _,poly,color in sorted(polys):dr.polygon(poly,color)
 return img.crop(img.getbbox())
def fit(img,w,h):
 out=Image.new('RGBA',(w,h))
 img.thumbnail((w-10,h-20),Image.Resampling.LANCZOS)
 out.alpha_composite(img,((w-img.width)//2,(h-img.height)//2))
 return out

for side,angle in [('front',.36),('back',2.85)]:
 sheet=Image.new('RGBA',(1120,840),'#24283d')
 draw=ImageDraw.Draw(sheet)
 for team in [0,1]:
  y=420*team
  draw.rectangle((0,y,1119,y+419),fill=['#202e46','#39293b'][team])
  for i in range(5):
   x=224*i
   img=fit(render(team*5+i,angle*(1 if team else -1)),216,378)
   sheet.alpha_composite(img,(x+4,y+4))
   draw.text((x+112,y+397),('T' if team else 'CT')+'  /  0'+str(i+1),fill=['#9cddff','#ff9bbf'][team],anchor='mm',font=ImageFont.load_default(size=16))
 sheet.convert('RGB').save(side+'.png')
page="""<!doctype html><html lang="zh-CN"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Pixel Strike · 人机试衣间</title>
<style>*{box-sizing:border-box}body{background:#131925;color:#ebf5ff;text-align:center;font:15px system-ui;margin:0}main{max-width:820px;margin:auto;padding:2vh 12px}header{font-weight:bold;letter-spacing:4px;color:#aab9d6;font-size:12px}canvas{width:100%;height:58vh;object-fit:contain;touch-action:none;cursor:grab}button,a{font:inherit;display:inline-block;background:#28344a;color:white;border:0;border-radius:8px;margin:3px;padding:8px 12px;text-decoration:none;cursor:pointer}button.on{background:#f2f4ff;color:#172037}a{color:#9cddff}a+a{color:#ff9bbf}small{display:block;color:#a1aec6;margin:9px}</style>
<main><header>PIXEL STRIKE　 /　 SQUAD</header><p id="choices"></p><canvas width="1200" height="1000"></canvas>
<div><button onclick="a=0;draw()">正面</button><button onclick="a=Math.PI;draw()">背面</button><button id="model" onclick="classic=!classic;draw()"></button><button onclick="outer=!outer;draw()">开关外层</button></div>
<small>左右拖动旋转 · 下方下载当前款式</small><a download>CT ↓</a><a download>T ↓</a></main>
<script>
const meshes=MESH, names=NAMES,cv=document.querySelector('canvas'),ctx=cv.getContext('2d')
let a=.32,v=0,outer=true,classic=false
const buttons=['水手服','双辫','耳机','长发缎带','连帽衫'].map((s,i)=>{let b=document.createElement('button');b.textContent='0'+(i+1)+'　'+s;b.onclick=()=>{v=i;draw()};document.querySelector('#choices').append(b);return b})
function draw(){
 buttons.forEach((b,i)=>b.classList.toggle('on',v===i))
 document.querySelector('#model').textContent=classic?'标准臂 · 4 px':'细臂 · 3 px'
 ctx.clearRect(0,0,1200,1000)
 for(let team of [0,1]){
 document.querySelectorAll('a')[team].href=(classic?'classic/':'slim/')+(team?'t_':'ct_')+names[v]+'.png'
 const s=Math.sin(a)*(team?1:-1),c=Math.cos(a),t=.10,all=[]
 for(const [layer,f,k,pts,part] of meshes[v+team*5+(classic?10:0)]){
 if((layer&&!outer)||(!(layer&&part=='head')&&[-s,c,s,-c,t,-1][f]<.00001))continue
 let depth=0
 const poly=pts.map(([x,y,z])=>{let Z=x*s+z*c;depth+=Z-y*t;return [300+600*team+28*(x*c-z*s),500+28*(y+t*Z)]})
 const color=k.slice(1).match(/../g).map(x=>Math.round(parseInt(x,16)*[.82,1,.86,.97,1,.7][f]))
 all.push([depth,poly,'rgb('+color.join(',')+')'])
 }
 for(const [,poly,color] of all.sort((a,b)=>a[0]-b[0])){
 ctx.fillStyle=ctx.strokeStyle=color;ctx.beginPath();for(let q of poly)ctx.lineTo(...q);ctx.closePath();ctx.fill();ctx.stroke()
 }}}
let x=0
cv.onpointerdown=e=>{cv.setPointerCapture(e.pointerId);x=e.clientX}
cv.onpointermove=e=>{if(cv.hasPointerCapture(e.pointerId)){a-=(e.clientX-x)*.014;x=e.clientX;draw()}}
draw()</script></html>"""
Path('viewer.html').write_text(page.replace('MESH',json.dumps(variants,separators=(',',':'))).replace('NAMES',json.dumps(names)),encoding='utf8')
for i,mesh in enumerate(variants):
 assert sum(l==0 for l,*_ in mesh)==(1632 if i>=10 else 1568)
for model in ['classic','slim']:
 files=sorted(Path(model).glob('*.png'))
 assert len(files)==len(set(f.read_bytes() for f in files))==10
 for f in files:
  im=Image.open(f)
  assert im.size==(64,64) and im.mode=='RGBA'
  assert set(im.getchannel('A').tobytes())=={0,255}
with zipfile.ZipFile('StrikeSquad.zip','w',8) as z:
 z.write(source,'squad.py')
 for f in ['viewer.html','front.png','back.png',*Path('classic').glob('*.png'),*Path('slim').glob('*.png')]:z.write(f)
with zipfile.ZipFile('StrikeSquad.zip') as z:assert z.testzip()==None
