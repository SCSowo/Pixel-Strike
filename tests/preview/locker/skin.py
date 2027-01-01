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
 ('201b32 32283f 48364e 67465e 977185 d6b6bd b33b66 eb648e ff9bbf ffd3d7 392339 532e46 784057 994e64 c7637b f8879b ffb5b6 e98283 f5af98 ffd2b6 ffe4cd fff0df 381932 a4422b f99432 ffe473 fff9e6 ffd16d ef6841 99374b' if t else
 '111931 202d49 344469 506890 849fbd bacee2 356bae 62ace6 9cddff d1f4ff 506197 748cc3 97b7e5 bbd7fa d9eafd eff8ff ffffff eb919e f6b59f ffd9c3 ffead5 fff4e3 222047 2e53a0 229edf 6ff9ff ffffff 62f1ee 2789ae 345481').split()))))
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

 side='cdddcdcb deeeedcc efggfedd ddfefddc cddedccb bcddcbba bbcccbba aabbcbba'
 face='gfeedefg ghfeefhg ficddcif ciiiiiic bmmijmmb cqnkknqc cqokkoqc bijklkib'
 bangs='g......g gh..d.hg fh.fg.he ed..fe.d d..c.d.c c......b b......c .b....c.'
 if t:
  face='gfddddfg ghgddghg eicddcie ciicciic bmmijmmb cqnkknqc cqokkoqc bijjkkib'
  bangs='g......g gq..e.qg eh.fe.hf d.8geed. c.7d..ce b......d a......c .b....b.'
  side='bccdcdcb cddedddc deefeedc cddeedcb bccddcba abcddcba abcccbab aabbcbba'
 ear='gg....gg ge....eg fe....ef ed....de ed....de fe....ef ge....eg gg....gg'
 headset='gfeeeefg fe....ge .c....d. ..011..c .01871.b .01761.b ..101..a ...0..a.'
 if t: headset='gfeeeefg ge....gf .d....8. ..e..8c. .dc..q.. .cb..r.b .ba....a ..a...b.'
 box('head',[(0,0),(32,0)],(0,-12,0),(8,8,8),
 [side,face,rev(side),'bccdddcb cddeeedc deffgfed eddefedd cdcddcdc bcbcdccb abcbacbb aababbab','ccddcdcc cdeedddc deeffeed efggfefe deefedef cddeedee edcdedcd fedddedf','aabbbbaa abccccba abccdcba abbccbba abciicba bciijiib cijjjjic bijjkkib'],
 [headset,bangs,rev(headset),'g......g eg....ge .e....d. ..d..e.. .c..dc.c .b..cb.b .a..b.a. ..a..a..',ear,None])
 edge='7 8 7 6 1 2 1 2 0 1 6 7'
 body='78ijji87 971ii179 86100168 72122127 61233216 61222216 71111117 81222218 71111117 00144100 78122187 67100176'
 vest='..6..6.. .9.66.9. .4.rr.4. .1....1. ..5885.. ..2..2.. .32.23.. .21.12.. ........ 12.55.21 .9....9. .8....8.'
 back='78899887 97111179 86122168 62111126 62100126 12111121 12111121 12111121 11111111 00133100 78111187 67100176'
 emblem='.899998. .q....q. .9....9. ..9..9.. ...88... ..8..8.. .8.88.8. .8.88.8. ..8..8.. 21....12 .8....8. ........'
 if t:
  body='78ijji87 981ii189 89100198 78133187 87122178 98111189 88100188 78122187 67111176 00133100 86100168 76100167'
  vest='.678899. 78998776 678876.. ..76..2. ...6.2.. ....2... ...2.r.. ..2..... .2...77. 21.rr.12 9.....89 8......7'
  emblem='78999987 .788887. ..666r.. .....s.. .767767. .868868. .qqqqqq. .qtqqtq. .767767. 21....12 8......8 7......7'
 box('body',[(16,16),(16,32)],(0,-2,0),(8,12,4),[edge,body,edge,back,'7','1'],['7 6 . . . . . . . 2 8 7',vest,'7 6 . . . . . . . 2 8 7',emblem,None,None])
 for left in (0,1):
  def flip(a):return rev(a) if left else a
  arm='788 899 789 678 789 889 678 789 678 121 232 011'
  outer='7887 8998 7887 6776 8998 7887 6776 7898 6787 1221 2332 0110'
  patch='.99. 9..9 0110 18q1 1q81 0110 .7.. 8..8 6..7 0rr0 .22. ....'
  sleeve='89. 9.. 8.. 1.. 1.. 0.. .7. 8.. .67 12. .3. ...'
  if t:
   patch='.99. 9..9 8..8 .qq. q11q .11. 6..6 1211 2322 0rr0 .22. ....'
   sleeve='89. 9.. .8. q.. .q. ... 7.6 211 322 10. .2. ...'
  box('arm'+str(left),[(32,48),(48,48)] if left else [(40,16),(40,32)],(5.5 if left else -5.5,-2,0),(3,12,4),
   [outer,flip(arm),outer,arm,'8','0'],[patch if not left else None,flip(sleeve),patch if left else None,sleeve,None,None])
  leg='1221 2332 1221 1121 2232 1221 0110 1221 0110 1221 2332 0000'
  around='1221 2332 1221 0110 1221 2332 1221 0110 1221 1221 2332 0000'
  knee='7... 6... .... 00.. .33. 3443 2332 .11. 6776 .2.. 4..4 1111'
  if t:
   knee='88.. 76.. 6... 0rr0 .... .12. 1221 0110 7887 2..2 .55. 1111' if left else '88.. 76.. 6... 0110 1321 1221 0110 .... 7887 2..2 .55. 1111'
  pouch='.77. 2332 1881 1221 0110 .... .2.. .... 6776 .22. 44.. 1111'
  box('leg'+str(left),[(16,48),(0,48)] if left else [(0,16),(0,32)],(2 if left else -2,10,0),(4,12,4),
   [around,flip(leg),around,leg,'1','0'],[pouch if not left else None,flip(knee),pouch if left else None,'7... .... .... 0110 .... .... .... .... 6776 .... .44. 1111',None,None])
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
    yaw=a*.7
    oy=-8
    roll=.055*f
   if part.startswith(('arm','leg')):
    sign=1 if part.endswith('1') else -1
    arm=part.startswith('arm')
    ox=sign*(5.5 if arm else 2)
    oy=-7 if arm else 4
    roll=-sign*(.145 if arm else .105)
    pitch=(.32 if f==sign else -.18) if arm else (-.14 if f==sign else .14)
  poly=[];depth=0
  for x,y,z in points:
   y-=oy;x-=ox
   y,z=y*cos(pitch)-z*sin(pitch),z*cos(pitch)+y*sin(pitch)
   x,y=x*cos(roll)-y*sin(roll)+ox,y*cos(roll)+x*sin(roll)+oy
   X=x*cos(yaw)-z*sin(yaw)
   Z=x*sin(yaw)+z*cos(yaw)
   depth+=Z-.18*y
   poly.append((round(480+scale*X),round(720+scale*(y+.18*Z))))
  (x,y),(u,w),_,(r,b)=poly
  if ((u-x)*(b-y)-(w-y)*(r-x))*(1)<=0:continue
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
 const s=Math.sin(a),c=Math.cos(a),t=.18,all=[]
 ctx.clearRect(0,0,900,1200)
 for(const [layer,f,k,pts] of meshes[v]){
 if((layer&&!outer)||[-s,c,s,-c,t,-1][f]<.00001)continue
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
