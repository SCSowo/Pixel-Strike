from pathlib import Path
import os,json,zipfile
from math import sin,cos
from PIL import Image,ImageColor,ImageDraw,ImageFont
out=Path(__file__).resolve().parent
if out.parts[-3:]==('tests','preview','squad'):
 out=out.parents[2]/'build'/'StrikeSquad'
out.mkdir(exist_ok=True,parents=True)
os.chdir(out)
names=['sailor','braids','phones','ribbon','hood']
def make(t,style,classic):
 # 0-5 gear, 6-9 team, a-g hair, h-l complexion, m-p eyes, q-t trim
 P=dict(zip('0123456789abcdefghijklmnopqrst',('#'+x for x in (
 ('201b32 32283f 48364e 67465e 977185 d6b6bd b33b66 eb648e ff9bbf ffd3d7 c88698 df9da9 efb0b9 f9c2c6 ffd2d1 ffdfd9 fff1e9 e98283 f5af98 ffd2b6 ffe4cd fff0df 704254 a4422b f99432 ffe473 fff9e6 ffd16d ef6841 99374b' if t else
 '111931 202d49 344469 506890 849fbd bacee2 356bae 62ace6 9cddff d1f4ff 506197 748cc3 97b7e5 bbd7fa d9eafd eff8ff ffffff eb919e f6b59f ffd9c3 ffead5 fff4e3 222047 2e53a0 229edf 6ff9ff ffffff 62f1ee 2789ae 345481').split()))))
 P.update(dict(zip('ijkluvwxyz',('#'+c for c in 'fedfe4 ffecee fffaf7 fffaf7 ffffff f8fcfe ecf3fb d3deef 929fbe 525978'.split()))))
 if style:
  # Hair and iris ramps are independent of the two team accent palettes.
  hair=[
   ['406798 5c8eb9 74add3 90cbe8 b0e1f6 d1f3ff e9fcff','465683 656fa6 858ac2 a6a9db c3c8ed e2e4fc f4f6ff','7b879f 98a9bf b6c8dd d7e6f0 eaf4fa f4fbff ffffff','305e8e 447bad 639bce 81b9e8 a4cffa c8e2ff e8f7ff'],
   ['99556f b66b85 d48398 e89aaa ffb5ba ffcdcc ffe2d6','89506f a56a90 c384a6 de9bbe f5b7cf ffd5db ffece3','ae7269 c38c80 dea89a f4c8b1 ffdfc8 fff0dc fff9e9','a5536c c86b7e e78795 f8a3a5 ffbcb7 ffd2c7 fff1db']]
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

 # Raised outer fur frames recessed inner ears on the base layer.
 P.update(A='#fff9f5',B='#ffede9' if t else '#eef6ff',
          C='#e78997' if t else '#ee92a4')
 side='cdddcdcb deeeedcc efggfedd ddfefddc cddedccb bcddcbba bbcccbba aabbcbba'
 face='AAcddcAA BCAeeACB BCccccCB ciiiiiic bmmijmmb cqniinqc cqokkoqc cjkkkkjc'
 bangs='.A....A. A.AeeA.A B.cedc.B .edfede. dc.ed.cd c......b b......c .b....c.'
 if t:
  face='AAbccbAA BCAddACB BCdccdCB ciicciic bmmijmmb cqniinqc cqokkoqc cjkkkkjc'
  bangs='.A....A. A.AddA.A B.dffd.B .deffed. cb.8d.bc b......d a......c .b....b.'
  side='bccdcdcb cddedddc deefeedc cddeedcb bccddcba abcddcba abcccbab aabbcbba'
 ear='........ ........ ........ ........ ........ ........ .A....A. .A....A.'
 headset='........ ......eA ......dB .....7.. .c..r8.b .b...6.b ..bc...a ...a..b.'
 if t: headset='........ ......eA ......dB .....8.. .dc..q.. .cb..r.b .ba....a ..a...b.'
 rear='........ .d....d. .c.dd.c. ..d..e.. .c..dc.c .b..cb.b .a..b.a. ..a..a..'
 if style==1:
  bangs='.A....A. A.AefA.A B.dffd.B .eddec9. dc.d.78d b......c c......b .a....a.'
  headset='........ ......eA ......dB .88...9. 8998..7. .67..d.b .bd..c.a .ca...b.'
  rear='........ .d....d. .c.dd.c. .cebdec. .bdccdb. 98....89 76....67 .b....b.'
 elif style==2:
  bangs='.A....A. A.AdcA.A B.efde.B .gfe8cd. cd.7..bc 1......1 2......2 .a....a.'
  ear='........ ........ ........ 12222221 34444443 ........ .A....A. .A....A.'
  headset='...13... ...14..A ...13..B ..2112.. .218812. .219812. ..1771.. ...00...'
  rear='........ .e....e. .d.ff.d. ..eddc.. 1..cc..1 2ab..ba2 .dc..cd. ..b..b..'
 elif style==3:
  bangs='.A....A. A.AeeA.A B.efde.B .98fedc. 7r8..edc b......d a......c .b....b.'
  headset='........ ......eA .....98B ....9897 ....7r7. ...d.78c ..ca..7b .a....b.'
  rear='........ .d....d. .ecddce. .98..89. .897798. ..8778.. .d78a7d. ..7ed7..'
 elif style==4:
  bangs='.A....A. A.AedA.A B.dfee.B .ec98de. c7.8d.cd b......c a......b .b....a.'
  headset='........ ......eA ......dB ...u..8. ..uqu.7c ...u..ca .b..d..b .a..c...'
  rear='........ .d....d. .ef..fe. ..cddc.. .dc..cd. ..b..b.. .a....a. ........'
 if t and style:
  bangs=rev(bangs)
  face=rev(face)
 box('head',[(0,0),(32,0)],(0,-12,0),(8,8,8),
 [side,face,rev(side),'bccdddcb cddeeedc deffgfed eddefedd cdcddcdc bcbcdccb abcbacbb aababbab','ccddcdcc cdeedddc deeffeed efggfefe deefedef cddeedee edcdedcd fedddedf','aabbbbaa abccccba abccdcba abbccbba abciicba bciijiib cijjjjic cjkkkkjc'],
 [headset,bangs,rev(headset),rear,ear,None])
 # Sailor collar and pleated hem for both teams.
 edge='8 8 9 w v w v w x 2 3 2'
 body='89ijji98 89jkkj98 789kk987 w789987w vw7887wv uvw77wvu vuvvvvuv wvvuuvvw wvvuvvvw 12222221 23322332 32422423'
 trim='98....89 .98..89. ..9889.. ...66... v.8778.v vw7..7wv vw7..7wv .wv..vw. v......v ...99... ........ .3....3.'
 back='78ijji87 78899887 78888887 w788887w vw7777wv uvwxxwvu vuvvvvuv wvvuuvvw wvvuvvvw 12222221 23322332 32422423'
 collar='899..998 98899889 89.88.98 .89..98. ..8998.. ...88... ........ ........ ........ ........ ........ .3....3.'
 if style==1:
  trim='bc....cb cd9..9dc dc9889cd cb8778bc bc7rr7cb 78....87 ab....ba a......a .w....w. 88.99.88 .3....3. .2....2.'
  collar='8cd..dc8 .dc88cd. b.9999.b a.8..8.a ..8998.. ...88... ........ ........ ........ ........ ........ .3....3.'
 elif style==2:
  # Short varsity jacket, pale raglan sleeves and a white undershirt.
  edge='8 7 3 2 2 2 2 1 8 w 2 3'
  body='87ijji78 387kk783 238ww832 232uu232 322uv223 232vv232 222uv222 121vv121 788ww887 wvvuvvvw 23322332 32422423'
  back='78ijji87 38877883 23888832 32333323 23322332 23333332 23233232 12222221 78899887 wvvuvvvw 23322332 32422423'
  collar='89....98 .89..98. ..8998.. ...77... ........ ........ ........ .2....2. .88..88. ........ ........ ........'
  trim='89....98 .89..98. ..7..7.. ..3..39. ..3..3.. ..2..2.. .4....4. 4......4 88....88 ........ ........ ........'
 elif style==3:
  trim='..9..9.. ..8..8.. .89..98. .987789. ..8778.. ..8..8.. .v....v. .w....w. ........ .78rr87. ........ .3....3.'
  collar='.c7ed7c. .d8fe8d. .c9ed9c. .cdfedb. .bdeedc. .cdeecb. .bcdcba. .acdb.a. ..bc..b. ..a..... ........ .3....3.'
 elif style==4:
  edge='8 8 7 8 9 8 8 7 8 7 2 2'
  body='78ijji87 889kk988 78999887 898vv898 898vv898 888vv888 788vv887 78988987 88999988 67888876 23322332 32422423'
  trim='89....98 .998899. .v7887v. .v....v. .v....v. .7....7. ........ ..9..9.. .9....9. .8....8. ........ ........'
  back='78999987 89999998 89988998 78999987 78899887 77888877 87777778 89888898 88999988 67888876 23322332 32422423'
  collar='89....98 9..77..9 9.8..8.9 8.9..9.8 .8.99.8. ..8888.. ...77... ........ ........ .8....8. ........ ........'
 box('body',[(16,16),(16,32)],(0,-2,0),(8,12,4),
     [edge,body,edge,back,'8','2'],[None,trim,None,collar,None,None])
 for left in (0,1):
  def flip(a):return rev(a) if left else a
  arm='ijj jkk wvv vuu wvv 899 ijj jkk kkk kkk kkk kkj'
  outer='ijji jkkj wvvw vuuv wvvw 8998 ijji jkkj kkkk kkkk kkkk jkkj'
  cuff='. . 9 v . 8 . . . . . .'.split()
  fold='... ... vvu v.. w.. 89v ... ... ... ... ... ...'.split()
  if left:
   cuff[9:11]=fold[9:11]=['v','8'] if t else ['8','v']
  shoulder='j'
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
   arm='ijj jkk vuv 989 vuv wvv vuu uvv vuv wvv 899 jkk'
   outer='ijji jkkj vuuv 9889 vuuv wvvw vuuv vuuv vuuv wvvw 8998 jkkj'
   fold='... ... .vu 989 ... .uv w.. ... .vu w.. 899 ...'.split()
  if classic:
   arm=' '.join(s+s[-1] for s in arm.split())
   fold=[s+s[-1] if len(s)>1 else s for s in fold]
  width=4 if classic else 3
  box('arm'+str(left),[(32,48),(48,48)] if left else [(40,16),(40,32)],((4+width/2)*(1 if left else -1),-2,0),(width,12,4),
   [outer,flip(arm),outer,arm,shoulder,'j'],[cuff,flip(' '.join(fold)),cuff,fold,None,None])
  leg='2342 2332 1221 ijji jkkj kkkk kkkk 8998 vuuv uvvu 8998 wvvw'
  hem='3.4. 2.3. 7887 .... .... .... .... .... .... v..v 8998 wvvw'
  inner='2 2 1 i j k k 9 v v 8 w'
  if style==1:
   leg='2342 2332 1221 ijji jkkj 8998 vuuv wvvw vuuv wvvw 7887 1221'
   hem='3.4. 2.3. 7887 .... .... 8998 .... .... .... .... 8998 2332'
   inner='2 2 1 i j 8 v w v w 7 1'
  elif style==2:
   leg='2232 2322 1121 ijji jkkj 7887 2332 1221 2332 1221 7887 1111'
   hem='82.. 7... 2.3. .... .... 8998 .... .... .... .88. 2332 0110'
   inner='2 2 1 i j 8 2 1 2 1 7 1'
  elif style==3:
   leg='8998 7887 6776 ijji jkkj kkkk kkkk kkkk 8998 vuuv 7887 2332'
   hem='8.9. 7.8. 9889 .... .... .... .... .... 8998 .... 7887 2332'
   inner='8 7 6 i j k k k 8 v 7 2'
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
   img=fit(render(10+team*5+i,angle*(1 if team else -1)),216,378)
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
let a=.32,v=0,outer=true,classic=true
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
 for f in ['viewer.html','squad.py','front.png','back.png',*Path('classic').glob('*.png'),*Path('slim').glob('*.png')]:z.write(f)
with zipfile.ZipFile('StrikeSquad.zip') as z:assert z.testzip()==None
