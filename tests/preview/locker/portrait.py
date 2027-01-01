"""Articulated inventory portraits. Coordinates are in skin pixels, Y down."""
from math import sin, cos, hypot
from PIL import Image, ImageDraw, ImageColor


def add(a, b):
    return tuple(x+y for x,y in zip(a,b))


def mul(a, k):
    return tuple(x*k for x in a)


def sub(a, b):
    return add(a, mul(b,-1))


def cross(a,b):
    x,y,z = a
    u,v,w = b
    return y*w-z*v, z*u-x*w, x*v-y*u


def unit(a):
    return mul(a, 1/hypot(*a))


def rotate(p, yaw=0, roll=0, pitch=0):
    x,y,z = p
    y,z = y*cos(pitch)-z*sin(pitch), y*sin(pitch)+z*cos(pitch)
    x,z = x*cos(yaw)-z*sin(yaw), x*sin(yaw)+z*cos(yaw)
    return x*cos(roll)-y*sin(roll), x*sin(roll)+y*cos(roll), z


def segment(start, end, center, length, yaw):
    down = unit(sub(end,start))
    front = unit(cross(rotate((1,0,0),yaw),down))
    right = cross(down,front)
    def transform(p):
        x,y,z = sub(p,center)
        return add(add(start,mul(sub(end,start),y/length)),
                   add(mul(right,x),mul(front,z)))
    return transform


def portrait(mesh, t):
    canvas = Image.new('RGBA',(1800,2100))
    draw = ImageDraw.Draw(canvas)
    faces = []
    tilt = .105

    grip = False

    def quad(points, color, two_sided=False):
        a,b,c,d = points
        n = unit(cross(sub(b,a),sub(d,a)))
        if n[2]-tilt*n[1] < 0:
            if not two_sided:
                return
            n = mul(n,-1)
        light = min(1.04,.79+.21*n[2]-.2*n[1]-.045*n[0])
        rgb = tuple(min(255,round(light*k)) for k in ImageColor.getrgb(color))
        poly = [(round(900+54*x),round(1050+54*(y+tilt*z))) for x,y,z in points]
        faces.append((sum(z-tilt*y for x,y,z in points),poly,rgb,grip))

    yaw = .35 if t else -.39
    def torso(p):
        return rotate(p,yaw)
    def head(p):
        pivot = (0,-8,0)
        return add(pivot,rotate(sub(p,pivot),.29 if t else -.32,
                                -.115 if t else .085,.055 if t else -.035))

    # Shoulder, elbow, hand. Separate forearms keep the cuffs in the pose.
    elbows = [(-6.5,-1.5,1.6),(5,-2.3,3.5)] if t else [(-6.9,-1.8,2.8),(6.4,-2.1,.3)]
    hands = [(-6.7,1.6,8.95),(2.25,1.3,8.7)] if t else [(-3.9,1.8,4.1),(7.65,-4.8,5.25)]
    arms = {}
    for i,sign in enumerate((-1,1)):
        x = sign*5.5
        start = torso((x,-7,0))
        joint = elbows[i]
        arms[i] = (segment(start,joint,(x,-7,0),5,yaw),
                   segment(joint,hands[i],(x,-2,0),5,0))
        # Bridge the outer corner of each bent elbow.
        corners = [(-1.5,-2),(-1.5,2),(1.5,2),(1.5,-2)]
        for j,(u,w) in enumerate(corners):
            v,h = corners[(j+1)%4]
            pts = [fn((x+dx,-2,dz)) for fn,dx,dz in
                   [(arms[i][0],u,w),(arms[i][0],v,h),
                    (arms[i][1],v,h),(arms[i][1],u,w)]]
            quad(pts,"#ffedef",True)
        for fn in arms[i]:
            y = -2
            for z in range(-2,2):
                for u in range(3):
                    pts = [fn((x-1.5+u+du,y,z+dz)) for du,dz in
                           [(0,0),(1,0),(1,1),(0,1)]]
                    quad(pts,'#ffecee',True)

    def leg(p,i):
        sign = 2*i-1
        hip = (2*sign,6.9,0)
        knee = (2*sign,10,0)
        kick = t and i==1
        if kick and p[1]>10:
            p = add(knee,rotate(sub(p,knee),0,-.32,-.78))
        if p[1]>6.9:
            p = add(hip,rotate(sub(p,hip),0,(-.16 if kick else -.07*sign),
                               -.18 if kick else (.2 if i==t else -.16)))
        return torso(p)

    for layer,face,color,points,part in mesh:
        if part=='head':
            fn = head
        elif part.startswith('arm'):
            fn = arms[int(part[-1])][int(sum(p[1] for p in points)>-8)]
        elif part.startswith('leg'):
            fn = lambda p: leg(p,int(part[-1]))
        else:
            fn = torso
        grip = (part=='arm1' or (t and part=='arm0')) and min(p[1] for p in points)>= (2 if t else 3)
        quad([fn(p) for p in points],color,layer and part=='head')

    # Keep only the visible hand pixels above the live Minecraft item.
    hands = Image.new('RGBA',canvas.size)
    mask = ImageDraw.Draw(hands)
    for _,poly,rgb,grip in sorted(faces):
        draw.polygon(poly,rgb)
        mask.polygon(poly,rgb if grip else (0,0,0,0))
    x,y,r,b = canvas.getbbox()
    if not t:
        r = max(r, 1580)  # clearance for the shears
    bounds = (x,y,r,b)
    return canvas.crop(bounds),hands.crop(bounds)
