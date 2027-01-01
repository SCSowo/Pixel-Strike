from pathlib import Path
import os,json
from math import sin,cos
from PIL import Image,ImageColor,ImageDraw
# Run with Python 3 and Pillow. Keep generated previews outside the source tree.
out = Path(__file__).resolve().parent
if out.parts[-3:] == ('tests', 'preview', 'locker'):
 out = out.parents[2] / 'build' / 'StrikeCats'
out.mkdir(parents=True, exist_ok=True)
os.chdir(out)
def make(t):
 # 0-5 gear, 6-9 team, a-g hair, h-l complexion, m-p eyes, q-t trim
 P=dict(zip('0123456789abcdefghijklmnopqrst',('#'+x for x in (
 ('201b32 32283f 48364e 67465e 977185 d6b6bd b33b66 eb648e ff9bbf ffd3d7 c88698 df9da9 efb0b9 f9c2c6 ffd2d1 ffdfd9 fff1e9 e98283 f5af98 ffd2b6 ffe4cd fff0df 704254 a4422b f99432 ffe473 fff9e6 ffd16d ef6841 99374b' if t else
 '111931 202d49 344469 506890 849fbd bacee2 356bae 62ace6 9cddff d1f4ff 506197 748cc3 97b7e5 bbd7fa d9eafd eff8ff ffffff eb919e f6b59f ffd9c3 ffead5 fff4e3 222047 2e53a0 229edf 6ff9ff ffffff 62f1ee 2789ae 345481').split()))))
 P.update(dict(zip('ijkluvwxyz',('#'+c for c in 'fedfe4 ffecee fffaf7 fffaf7 ffffff f8fcfe ecf3fb d3deef 929fbe 525978'.split()))))
 im=Image.new('RGBA',(64,64))
 mesh=[]
 svg=['<svg xmlns="http://www.w3.org/2000/svg" width="64" height="64" viewBox="0 0 64 64" shape-rendering="crispEdges">']
 def box(name,uv,pos,size,base,coat):
  w,h,d=size
  for layer,faces in enumerate((base,coat)):
   u,v=uv[layer]
   pad=(.5 if name=='head' else .25)*layer
   svg.append(f'<g id="{name}_{layer}">')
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
      svg.append(f'<rect x="{x}" y="{y}" width="1" height="1" fill="{P[k]}"/>')
      def pt(a,b):
       A,B=2*(i+a)/W-1,2*(j+b)/H-1
       vec=[(-1,B,A),(A,B,1),(1,B,-A),(-A,B,-1),(A,-1,B),(A,1,-B)][face]
       return [round(t+(l/2+pad)*s,4) for t,l,s in zip(pos,size,vec)]
      mesh.append([layer,face,P[k],[pt(0,0),pt(1,0),pt(1,1),pt(0,1)],name])
   svg.append('</g>')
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
 box('head',[(0,0),(32,0)],(0,-12,0),(8,8,8),
 [side,face,rev(side),'bccdddcb cddeeedc deffgfed eddefedd cdcddcdc bcbcdccb abcbacbb aababbab','ccddcdcc cdeedddc deeffeed efggfefe deefedef cddeedee edcdedcd fedddedf','aabbbbaa abccccba abccdcba abbccbba abciicba bciijiib cijjjjic cjkkkkjc'],
 [headset,bangs,rev(headset),'........ .d....d. .c.dd.c. ..d..e.. .c..dc.c .b..cb.b .a..b.a. ..a..a..',ear,None])
 # Sailor collar and pleated hem / cropped sports jersey and shorts.
 edge='8 8 9 w v w v w x 2 3 2'
 body='89ijji98 89jkkj98 789kk987 w789987w vw7887wv uvw77wvu vuvvvvuv wvvuuvvw wvvuvvvw 12222221 23322332 32422423'
 trim='98....89 .98..89. ..9889.. ...66... v.8778.v vw7..7wv vw7..7wv .wv..vw. v......v ...99... ........ .3....3.'
 back='78ijji87 78899887 78888887 78888887 78888887 78888887 67888876 wvvvvvvw wvvuvvvw 12222221 23322332 32422423'
 badge='.899998. .u....u. ..u..u.. ...66... ..6..6.. .6u66u6. .6u66u6. ..6..6.. ........ ........ ........ .3....3.'
 if t:
  edge='8 7 8 8 7 8 8 w i j 1 2'
  body='87ijji78 897kk798 98877889 89988998 88999988 88999888 78988987 wvvuvvvw ijjjjjji jkkkkkkj 11222211 23322332'
  trim='..6..6.. ...66... 9......9 9....uu9 v....uuv v......v 9......9 uv....vu ........ ........ ...rr... .8....8.'
  back='87ijji78 89766798 98888889 89988998 88999988 88999888 78988987 wvvuvvvw ijjjjjji jkkkkkkj 11222211 23322332'
  badge='........ ....r... ...6.... .676676. .uuuuuu. .utuutu. .676676. ........ ........ ........ ........ .8....8.'
 box('body',[(16,16),(16,32)],(0,-2,0),(8,12,4),
     [edge,body,edge,back,'8','2'],[None,trim,None,badge,None,None])
 for left in (0,1):
  def flip(a):return rev(a) if left else a
  arm='ijj jkk wvv vuu wvv 899 ijj jkk kkk kkk kkk kkj'
  outer='ijji jkkj wvvw vuuv wvvw 8998 ijji jkkj kkkk kkkk kkkk jkkj'
  cuff='. . 9 v . 8 . . . . . .'.split()
  fold='... ... vvu v.. w.. 89v ... ... ... ... ... ...'.split()
  if t:
   arm='889 899 889 uuv 899 ijj jkk kkk kkk kkk kkk kkj'
   outer='7887 8998 7887 vuuv 8998 ijji jkkj kkkk kkkk kkkk kkkk jkkj'
   cuff='8 9 8 u 8 . . . . . . .'.split()
   fold='899 9.9 8.9 uuv 899 ... ... ... ... ... ... ...'.split()
  if left:
   cuff[9:11]=fold[9:11]=['v','8'] if t else ['8','v']
  box('arm'+str(left),[(32,48),(48,48)] if left else [(40,16),(40,32)],(5.5 if left else -5.5,-2,0),(3,12,4),
   [outer,flip(arm),outer,arm,'8' if t else 'j','j'],[cuff,flip(' '.join(fold)),cuff,fold,None,None])
  leg='2342 2332 1221 ijji jkkj kkkk kkkk 8998 vuuv uvvu 8998 wvvw'
  hem='3.4. 2.3. 7887 .... .... .... .... .... .... v..v 8998 wvvw'
  if t:
   leg='2332 2322 1121 ijji jkkj kkkk kkkk kkkk kkkk 8998 vuuv 2332'
   hem='8... 8... 7... .... .... .... .... .... .... 8998 .88. 1221'
  inner='2 2 1 i j k k k k 8 v 2' if t else '2 2 1 i j k k 9 v v 8 w'
  box('leg'+str(left),[(16,48),(0,48)] if left else [(0,16),(0,32)],(2 if left else -2,10,0),(4,12,4),
   [inner if left else leg,flip(leg),leg if left else inner,leg if left else rev(leg),'2','2' if t else 'x'],
   [None if left else hem,flip(hem),hem if left else None,hem if left else rev(hem),None,None])
 name=('T' if t else 'CT')+'_Slim'
 im.save(name+'.png')
 Path(name+'.svg').write_text('\n'.join(svg+['</svg>']))
 return mesh
variants=[make(False),make(True)]
def render(v,a,pose=False):
 scale=38
 img=Image.new('RGBA',(960,1440))
 dr=ImageDraw.Draw(img)
 polys=[]
 for layer,face,k,points,part in variants[v]:
  f=(-1,1)[v]
  yaw=a
  roll=pitch=0
  ox=oy=0
  if pose:
   if part=='head':
    yaw=a*.5
    oy=-8
    roll=.055*f
   if part.startswith(('arm','leg')):
    sign=1 if part.endswith('1') else -1
    arm=part.startswith('arm')
    ox=sign*(5.5 if arm else 2)
    oy=-7 if arm else 4
    roll=-sign*(.145 if arm else (.105 if v else .018))
    pitch=(.32 if f==sign else -.18) if arm else ((-.14 if f==sign else .14) if v else 0)
  tilt=.075 if pose else .12
  poly=[];depth=0
  for x,y,z in points:
   y-=oy;x-=ox
   y,z=y*cos(pitch)-z*sin(pitch),z*cos(pitch)+y*sin(pitch)
   x,y=x*cos(roll)-y*sin(roll)+ox,y*cos(roll)+x*sin(roll)+oy
   X=x*cos(yaw)-z*sin(yaw)
   Z=x*sin(yaw)+z*cos(yaw)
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
preview=Image.new('RGBA',(1280,560),'#24283d')
small=Image.new('RGBA',(180,116),'#24283d')
for v,name in enumerate(['ct','t']):
 f=2*v-1
 pic=fit(render(v,f*.48,True),438+2*v,654)
 pic.save('locker_'+name+'.png')
 small.alpha_composite(pic.resize((78,116),Image.Resampling.NEAREST),(102*v,0))
 for j,img in enumerate([pic,render(v,3.14+f*.46)]):
  preview.alpha_composite(fit(img,320,548),(640*v+320*j,6))
preview.convert('RGB').save('preview.png')
small.save('small.png')
page="""<!doctype html><html lang="zh"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Pixel Strike · Alex</title>
<style>body{margin:0;text-align:center;background:#252b42;color:white;font:15px system-ui}canvas{height:72vh;max-width:100%;object-fit:contain;touch-action:none;cursor:grab}button{font:inherit;background:#404966;color:white;border:none;border-radius:12px;padding:9px 15px;margin:4px;cursor:pointer}button:hover{background:#52648a}small{color:#bbc6e5}</style>
<h2>Pixel Strike　<small>Alex / Slim</small></h2><canvas width="900" height="1200"></canvas><div><button onclick="a=0;draw()">正面</button><button onclick="a=Math.PI;draw()">背面</button><button onclick="v=1-v;draw()">CT / T</button><button onclick="outer=!outer;draw()">开关外层</button></div><p>左右拖动旋转</p>
<script>
const meshes=MESH,cv=document.querySelector('canvas'),ctx=cv.getContext('2d')
let a=-.45,v=0,outer=true
function draw(){
 const s=Math.sin(a),c=Math.cos(a),t=.08,all=[]
 ctx.clearRect(0,0,900,1200)
 for(const [layer,f,k,pts,part] of meshes[v]){
 if((layer&&!outer)||(!(layer&&part=='head')&&[-s,c,s,-c,t,-1][f]<.00001))continue
 let depth=0
 const poly=pts.map(([x,y,z])=>{let Z=x*s+z*c;depth+=Z-y*t;return [450+33*(x*c-z*s),600+33*(y+t*Z)]})
 const color=k.slice(1).match(/../g).map(x=>Math.round(parseInt(x,16)*[.88,1,.91,.96,1,.8][f]))
 all.push([depth,poly,'rgb('+color.join(',')+')'])
 }
 for(const [,poly,color] of all.sort((a,b)=>a[0]-b[0])){
 ctx.fillStyle=ctx.strokeStyle=color;ctx.beginPath();for(let q of poly)ctx.lineTo(...q);ctx.closePath();ctx.fill();ctx.stroke()
 }}
let x=0
cv.onpointerdown=e=>{cv.setPointerCapture(e.pointerId);x=e.clientX}
cv.onpointermove=e=>{if(cv.hasPointerCapture(e.pointerId)){a-=(e.clientX-x)*.014;x=e.clientX;draw()}}
draw()</script></html>"""
open('viewer.html','w',encoding='utf8').write(page.replace('MESH',json.dumps(variants)))
