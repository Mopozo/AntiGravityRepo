"""Skygens voxel ice island (1 unit = 1 block, integer-aligned). Run via blender_local."""
import bpy, math, random, sys
from mathutils import Vector
random.seed(11)
R = 24.5

# ---------------- scene reset / collections ----------------
for o in list(bpy.data.objects): bpy.data.objects.remove(o, do_unlink=True)
for c in list(bpy.data.collections): bpy.data.collections.remove(c)
sc = bpy.context.scene
COL = {}
for n in ["01_Island_Base", "02_Central_Ravine", "03_Ice_Castle", "04_Ice_Trees_And_Props"]:
    c = bpy.data.collections.new(n); sc.collection.children.link(c); COL[n] = c

# ---------------- materials ----------------
def mat(name, color, rough=0.4, trans=0.0, emit=0.0, sss=0.0, ior=1.31):
    m = bpy.data.materials.new(name); m.use_nodes = True
    b = m.node_tree.nodes["Principled BSDF"]
    def s(k, v):
        if k in b.inputs: b.inputs[k].default_value = v
    s("Base Color", color); s("Roughness", rough); s("IOR", ior); s("Transmission Weight", trans)
    if sss:
        s("Subsurface Weight", sss); s("Subsurface Radius", (0.5, 0.7, 1.0)); s("Subsurface Scale", 0.1)
    if emit:
        s("Emission Color", color); s("Emission Strength", emit)
    m.diffuse_color = color
    if trans: m.surface_render_method = 'DITHERED'
    return m
M = {
 "snow": mat("Snow", (0.95, 0.97, 1, 1), 0.9, sss=0.15),
 "packed": mat("PackedIce", (0.55, 0.72, 0.95, 1), 0.25),
 "blue": mat("BlueIce", (0.3, 0.5, 0.9, 1), 0.15),
 "dcyan": mat("DarkCyan", (0.05, 0.35, 0.45, 1), 0.2),
 "navy": mat("Navy", (0.03, 0.08, 0.3, 1), 0.2),
 "black": mat("NearBlack", (0.01, 0.015, 0.05, 1), 0.3),
 "g_light": mat("Glass_LightBlue", (0.42, 0.68, 1, 1), 0.1, 0.8),
 "g_cyan": mat("Glass_Cyan", (0.08, 0.6, 0.78, 1), 0.1, 0.8),
 "g_deep": mat("Glass_DeepBlue", (0.02, 0.08, 0.5, 1), 0.1, 0.8),
 "crack": mat("CrackedIce", (0.7, 0.88, 1, 1), 0.08, 0.85),
 "trunk": mat("Trunk_Gray", (0.22, 0.21, 0.24, 1), 0.9),
 "trunk2": mat("Trunk_Brown", (0.3, 0.2, 0.15, 1), 0.9),
 "stone": mat("DarkStone", (0.12, 0.12, 0.16, 1), 0.7),
 "lamp": mat("Lantern", (0.7, 1, 1, 1), 0.2, emit=12),
}
DIRS = [((1,0,0), ((1,0,0),(1,1,0),(1,1,1),(1,0,1))), ((-1,0,0), ((0,1,0),(0,0,0),(0,0,1),(0,1,1))),
        ((0,1,0), ((1,1,0),(0,1,0),(0,1,1),(1,1,1))), ((0,-1,0), ((0,0,0),(1,0,0),(1,0,1),(0,0,1))),
        ((0,0,1), ((0,0,1),(1,0,1),(1,1,1),(0,1,1))), ((0,0,-1), ((0,1,0),(1,1,0),(1,0,0),(0,0,0)))]

def build(colname, vox, prefix):
    """One mesh per material; hidden faces culled; vertices on integer grid."""
    by = {}
    for p, m in vox.items(): by.setdefault(m, []).append(p)
    for m, pts in by.items():
        vs, fs, idx = [], [], {}
        for (x, y, z) in pts:
            for d, quad in DIRS:
                if (x+d[0], y+d[1], z+d[2]) in vox: continue
                f = []
                for c in quad:
                    k = (x+c[0], y+c[1], z+c[2])
                    if k not in idx: idx[k] = len(vs); vs.append(k)
                    f.append(idx[k])
                fs.append(f)
        me = bpy.data.meshes.new(prefix+"_"+m); me.from_pydata(vs, [], fs); me.update()
        ob = bpy.data.objects.new(prefix+"_"+m, me); me.materials.append(M[m])
        COL[colname].objects.link(ob)
        for p in me.polygons: p.use_smooth = False
        if not m.startswith("g_") and m != "crack":
            b = ob.modifiers.new("Bevel", 'BEVEL'); b.width = 0.04; b.segments = 1; b.limit_method = 'ANGLE'

def box(d, x0, y0, z0, x1, y1, z1, m):
    for x in range(x0, x1+1):
        for y in range(y0, y1+1):
            for z in range(z0, z1+1): d[(x, y, z)] = m

# ================= 1. ISLAND BASE =================
peaks = [(0, 0, 50, 19), (-14, -8, 38, 14), (14, -9, 34, 13), (-6, 15, 30, 12)]
def edge_r(cx, cy):
    a = math.atan2(cy, cx)
    return R + 1.3*math.sin(3*a+1) + 1.0*math.sin(5*a+2) + random.uniform(-.35, .35)
depth = {}
for x in range(-28, 28):
    for y in range(-28, 28):
        cx, cy = x+.5, y+.5; r = math.hypot(cx, cy); er = edge_r(cx, cy)
        if r > er: continue
        d = 6.0
        for px, py, H, RR in peaks:
            dd = math.hypot(cx-px, cy-py)
            if dd < RR: d = max(d, H*(1-dd/RR)**1.1 + random.uniform(-1.0, 1.0))
        depth[(x, y)] = (int(d), er - r)

def mat_by_t(t):
    ch = random.choice
    if t < .20: return ch(["packed", "packed", "packed", "blue"])
    if t < .42: return ch(["packed", "blue", "blue", "blue"])
    if t < .62: return ch(["blue", "blue", "dcyan", "packed"])
    if t < .80: return ch(["dcyan", "dcyan", "navy", "blue"])
    if t < .93: return ch(["navy", "navy", "black", "dcyan"])
    return ch(["black", "black", "navy"])
solid = {}
for (x, y), (d, edist) in depth.items():
    for z in range(0, -d-1, -1):
        if z == 0: m = "snow"
        elif z >= -2 and edist < 4: m = "snow"
        else:
            t = min(1.0, 0.4*(-z/50.0) + 0.6*(-z/max(d, 1)))
            m = mat_by_t(t)
        solid[(x, y, z)] = m
for (x, y) in list(depth.keys()):          # overhanging snow lip
    for dx, dy in ((1,0),(-1,0),(0,1),(0,-1)):
        k = (x+dx, y+dy)
        if k not in depth and random.random() < .45 and (k[0], k[1], 0) not in solid:
            solid[(k[0], k[1], 0)] = "snow"; solid[(k[0], k[1], -1)] = "snow"

# ================= 2. CENTRAL RAVINE =================
WN = {x: random.uniform(-.4, .4) for x in range(-40, 40)}
def rav_c(y): return 1 + 3.5*math.sin(y/5.5) + 1.5*math.sin(y/2.3)
def rav_w(y): return max(0.0, 5.0*(1-(abs(y)/23.0)**3) + WN[y])
voids, rcols, cover = set(), {}, {}
for y in range(-24, 25):
    cx0, w = rav_c(y), rav_w(y)
    if w < 1.2: continue
    for x in range(-18, 19):
        dist = abs(x+.5-cx0)
        if dist >= w or (x, y) not in depth: continue
        rcols[(x, y)] = (dist, w)
        dcol = depth[(x, y)][0]
        for z in range(0, -18, -1):
            ww = w - ((-z)//4)*0.8                   # stepped walls
            if dist >= ww: break
            if z > -dcol+2 and (x, y, z) in solid:
                del solid[(x, y, z)]; voids.add((x, y, z))
# recolour chasm walls/floor by depth (dark towards the bottom)
for (x, y, z) in voids:
    for d, _ in DIRS:
        n = (x+d[0], y+d[1], z+d[2])
        if n in solid and n not in voids:
            t = min(1.0, -n[2]/18.0 + .05)
            solid[n] = ("packed" if random.random() < .5 else "blue") if n[2] >= 0 or t < .2 else \
                       random.choice(["blue", "dcyan"]) if t < .45 else \
                       random.choice(["dcyan", "navy"]) if t < .7 else random.choice(["navy", "black", "black"])
# ice banks along ravine on the top surface
for (x, y) in depth:
    if (x, y, 0) not in solid or (x, y) in rcols: continue
    w = rav_w(y)
    if w >= 1.2 and abs(x+.5-rav_c(y)) < w + 2.2:
        solid[(x, y, 0)] = "packed" if random.random() < .75 else "blue"
# cracked-ice cover with gaps/seams
holes = [(3, 4.5, 3.2), (-9, 3.0, 2.2), (12, 2.6, 2.0), (-16, 1.8, 1.4)]
for (x, y), (dist, w) in rcols.items():
    if any(((y-hy)/hr)**2 + ((x+.5-rav_c(hy))/(hr*.8))**2 < 1 for hy, hr, _ in holes): continue
    if (x*2 + y) % 7 == 0 and random.random() < .85: continue    # thin seams
    if random.random() < .42: continue                            # jagged gaps
    cover[(x, y, 0)] = random.choice(["crack", "crack", "g_light", "g_cyan"])
    if random.random() < .12: cover[(x, y, -1)] = random.choice(["crack", "g_light"])
    if random.random() < .08: cover[(x, y, 1)] = "crack"

build("01_Island_Base", solid, "Island")
# glass shell: 1-block stained-glass skin below z=-3
GM = {"snow": ["g_light"], "packed": ["g_light"], "blue": ["g_light", "g_cyan"], "dcyan": ["g_cyan"],
      "navy": ["g_deep"], "black": ["g_deep"]}
shell = {}
for (x, y, z), m in solid.items():
    if z > -3: continue
    for d in ((1,0,0),(-1,0,0),(0,1,0),(0,-1,0),(0,0,-1)):
        k = (x+d[0], y+d[1], z+d[2])
        if k not in solid and k not in voids and k not in shell:
            shell[k] = random.choice(GM[m])
build("01_Island_Base", shell, "GlassShell")
build("02_Central_Ravine", cover, "CrackedCover")

# ================= 3. ICE CASTLE =================
cas = {}
CX, CY, base = -10, 10, 4        # floor/terrace top at z=3, walls start at z=4
for x in range(CX-11, CX+12):
    for y in range(CY-11, CY+11):
        if (x, y, 0) not in solid: continue
        dd = math.hypot(x-CX, y-CY); j = random.uniform(-.4, .4)
        if dd < 8.8+j: cas[(x, y, 1)] = "snow"
        if dd < 7.6+j: cas[(x, y, 2)] = "snow"
        if dd < 6.6+j: cas[(x, y, 3)] = "snow"
for dx in range(-3, 4):                     # front stair run
    for y, top in ((CY-9, 1), (CY-8, 1), (CY-7, 2), (CY-6, 3)):
        for z in range(1, top+1): cas[(CX+dx, y, z)] = "snow"

def tower(cx, cy, hw, z0, h, hold=2, needle=4):
    top = z0+h
    box(cas, cx-hw, cy-hw, z0, cx+hw, cy+hw, top, "blue")
    for z in range(z0, top+1):
        for sx in (-hw, hw):
            for sy in (-hw, hw): cas[(cx+sx, cy+sy, z)] = "packed"
    for z in range(z0+3, top-1, 4):                 # recessed windows
        for (fx, fy, ix, iy) in ((0, -hw, 0, 1), (0, hw, 0, -1), (-hw, 0, 1, 0), (hw, 0, -1, 0)):
            if hw >= 2:
                for zz in (z, z+1):
                    cas.pop((cx+fx, cy+fy, zz), None); cas[(cx+fx+ix, cy+fy+iy, zz)] = "g_deep"
            else:
                cas[(cx+fx, cy+fy, z)] = "g_deep"; cas[(cx+fx, cy+fy, z+1)] = "g_deep"
    for x in range(cx-hw-1, cx+hw+2):               # snow trim overhang
        for y in range(cy-hw-1, cy+hw+2):
            if max(abs(x-cx), abs(y-cy)) == hw+1: cas[(x, y, top)] = "snow"
    z, w = top+1, hw+1
    while w > 0:
        for _ in range(hold):
            box(cas, cx-w, cy-w, z, cx+w, cy+w, z, "packed" if z % 2 else "blue"); z += 1
        w -= 1
    for _ in range(needle): cas[(cx, cy, z)] = "packed"; z += 1
    cas[(cx, cy, z)] = "g_cyan"

# keep body, roof slab, battlements
x0, x1, y0, y1 = CX-5, CX+5, CY-5, CY+3
for x in range(x0, x1+1):
    for y in range(y0, y1+1):
        edge = x in (x0, x1) or y in (y0, y1)
        for z in range(base, base+7):
            if edge: cas[(x, y, z)] = "blue"
        cas[(x, y, base+7)] = "packed"
        if edge and (x+y) % 2 == 0: cas[(x, y, base+8)] = "snow"
for z in range(base, base+7):
    for sx in (x0, x1):
        for sy in (y0, y1): cas[(sx, sy, z)] = "packed"
for dx in (-4, -3, 3, 4):                           # front windows
    for z in (base+2, base+3): cas[(CX+dx, y0, z)] = "g_deep"
for dy in (-2, 0):
    for sx in (x0, x1):
        for z in (base+2, base+3): cas[(sx, CY+dy, z)] = "g_deep"
for dx in (-1, 0, 1):                               # arched entrance + dark backing
    for z in range(base, base+3): cas.pop((CX+dx, y0, z), None); cas[(CX+dx, y0+1, z)] = "stone"
cas.pop((CX, y0, base+3), None); cas[(CX, y0+1, base+3)] = "stone"
for dx in (-2, 2):
    for z in range(base, base+4): cas[(CX+dx, y0, z)] = "snow"
for dx in (-1, 0, 1): cas[(CX+dx, y0, base+4 if dx == 0 else base+3)] = "snow"
cas[(CX, y0, base+5)] = "snow"
tower(CX, CY-1, 2, base+8, 10, hold=2, needle=7)      # central spire
tower(CX-5, CY-5, 1, base, 11, needle=4)               # flanking turrets
tower(CX+5, CY-5, 1, base, 9, needle=4)
tower(CX-5, CY+3, 1, base, 13, needle=4)
tower(CX+5, CY+3, 1, base, 10, needle=3)
build("03_Ice_Castle", cas, "Castle")

# ================= 4. TREES, SPIKES, GAZEBO, LAMPS, DETAILS =================
pr = {}
def spike(x, y, h, w, lean=(0, 0)):
    while any((x+dx, y+dy, 0) not in solid for dx in range(-w, w+1) for dy in range(-w, w+1)):
        x -= (x > CX) - (x < CX); y -= (y > CY) - (y < CY)
    for z in range(h):
        r = int(round(w*(1-z/h))); ox = int(lean[0]*z/h); oy = int(lean[1]*z/h)
        for dx in range(-r, r+1):
            for dy in range(-r, r+1):
                if abs(dx)+abs(dy) <= r:
                    pr[(x+dx+ox, y+dy+oy, 1+z)] = "g_cyan" if z % 6 == 3 else ("packed" if z > h*.85 else "blue")
    pr[(x+int(lean[0]), y+int(lean[1]), 1+h)] = "snow"
    print("spike", x, y, h)
for (sx, sy, h, w, ln) in [(-19, 8, 26, 3, (-1, 0)), (-17, 15, 31, 3, (0, 1)), (-8, 20, 21, 2, (0, 1)), (-3, 18, 17, 2, (1, 0))]:
    spike(sx, sy, h, w, ln)

def canopy(cx, cy, cz, r0):
    for L, rad in enumerate((r0-1, r0, r0-1, r0-3)):
        for dx in range(-int(rad)-1, int(rad)+2):
            for dy in range(-int(rad)-1, int(rad)+2):
                if dx*dx+dy*dy <= rad*rad+1 and random.random() < .88:
                    k = (cx+dx, cy+dy, cz+L)
                    if k in pr and pr[k].startswith("trunk"): continue
                    if L == 3: pr[k] = random.choice(["snow", "snow", "g_light"])
                    elif L == 2: pr[k] = random.choice(["g_light", "packed", "g_cyan"])
                    else: pr[k] = random.choice(["g_light", "g_cyan", "packed", "g_light", "g_deep"])
def tree(x0, y0, h, lean, branches, r0):
    x, y = x0, y0
    for z in range(1, h+1):
        if z % 3 == 0: x += lean[0]; y += lean[1]
        m = random.choice(["trunk", "trunk", "trunk2"]); pr[(x, y, z)] = m
        if z < 4:
            for d in ((1, 0), (0, 1), (1, 1)): pr[(x+d[0], y+d[1], z)] = m
    for d in ((-1, 0), (0, -1), (2, 1), (1, 2)):
        if random.random() < .8: pr[(x0+d[0], y0+d[1], 1)] = "trunk"
    canopy(x, y, h+1, r0)
    for (d, up) in branches:
        bx, by, bz = x, y, h-2
        for t in range(1, 6):
            bx += d[0]; by += d[1]
            if t % 2 == 0: bz += 1
            pr[(bx, by, bz)] = random.choice(["trunk", "trunk2"])
        canopy(bx, by, bz+1, r0-1 if up else r0-2)
tree(13, 12, 13, (1, 0), [((1, 0), 1), ((-1, 1), 0), ((0, -1), 1)], 5)
tree(15, -5, 11, (1, 0), [((1, 1), 1), ((0, -1), 0), ((-1, 0), 1)], 5)

GX, GY = -18, -6                                      # gazebo, front-left of castle
box(pr, GX-1, GY-1, 1, GX+5, GY+5, 1, "snow"); box(pr, GX, GY, 1, GX+4, GY+4, 2, "snow")
for dx, dy in ((0, 0), (4, 0), (0, 4), (4, 4)):
    for z in range(3, 7): pr[(GX+dx, GY+dy, z)] = "packed"
box(pr, GX-1, GY-1, 7, GX+5, GY+5, 7, "blue"); box(pr, GX, GY, 8, GX+4, GY+4, 8, "packed")
box(pr, GX+1, GY+1, 9, GX+3, GY+3, 9, "blue"); pr[(GX+2, GY+2, 10)] = "snow"
pr[(GX+2, GY+2, 11)] = "packed"; pr[(GX+2, GY+2, 12)] = "g_cyan"

def free(x, y):
    return ((x, y, 0) in solid and (x, y) not in rcols and math.hypot(x-CX, y-CY) > 11
            and not (GX-3 <= x <= GX+7 and GY-3 <= y <= GY+7) and math.hypot(x, y) < 21.5
            and not any(abs(x-px) < 7 and abs(y-py) < 7 for px, py in ((13, 12), (15, -5))))
lamps = []
for y, side in ((-13, -1), (4, 1), (14, 1)):         # lamp posts along ravine edge
    x = int(math.floor(rav_c(y) + side*(rav_w(y)+2.5)))
    while (x, y, 0) not in solid: x -= side
    lamps.append((x, y))
    for z in range(1, 7): pr[(x, y, z)] = "stone"
    pr[(x, y, 7)] = "lamp"; pr[(x, y, 8)] = "stone"
for _ in range(16):                                   # ice crystal clusters
    x, y = random.randint(-20, 20), random.randint(-20, 20)
    if free(x, y) and (x, y, 1) not in pr and all((x, y) != l for l in lamps):
        pr[(x, y, 1)] = "packed"; pr[(x, y, 2)] = random.choice(["g_light", "g_cyan"]); pr[(x, y, 3)] = "g_light"
        for dx, dy in ((1, 0), (0, 1), (-1, 0), (0, -1)):
            if random.random() < .6 and free(x+dx, y+dy): pr[(x+dx, y+dy, 1)] = random.choice(["packed", "g_cyan"])
            if random.random() < .35 and free(x+dx, y+dy): pr[(x+dx, y+dy, 2)] = "g_light"
for _ in range(45):                                   # stepped snow mounds
    x, y = random.randint(-22, 22), random.randint(-22, 22)
    if free(x, y):
        for dx in (-1, 0, 1):
            for dy in (-1, 0, 1):
                if free(x+dx, y+dy) and (x+dx, y+dy, 1) not in pr and random.random() < .8: pr[(x+dx, y+dy, 1)] = "snow"
        if (x, y, 1) in pr and pr[(x, y, 1)] == "snow": pr[(x, y, 2)] = "snow"
for (x, y) in depth:                                  # snow ridges flanking the ice banks
    if free(x, y) and (x, y, 1) not in pr:
        w = rav_w(y)
        if w >= 1.2 and w+2.2 <= abs(x+.5-rav_c(y)) < w+3.3 and random.random() < .7: pr[(x, y, 1)] = "snow"
build("04_Ice_Trees_And_Props", pr, "Props")

# ================= 5. ENVIRONMENT & CAMERA =================
w = bpy.data.worlds.new("Sky"); sc.world = w; w.use_nodes = True
nt = w.node_tree; nt.nodes.clear()
tc = nt.nodes.new('ShaderNodeTexCoord'); mp = nt.nodes.new('ShaderNodeMapping'); gr = nt.nodes.new('ShaderNodeTexGradient')
cr = nt.nodes.new('ShaderNodeValToRGB'); bg = nt.nodes.new('ShaderNodeBackground'); out = nt.nodes.new('ShaderNodeOutputWorld')
mp.inputs['Rotation'].default_value = (0, math.radians(-90), 0)
cr.color_ramp.elements[0].color = (0.40, 0.62, 1, 1); cr.color_ramp.elements[1].color = (0.82, 0.92, 1, 1)
nt.links.new(tc.outputs['Generated'], mp.inputs[0]); nt.links.new(mp.outputs[0], gr.inputs[0])
nt.links.new(gr.outputs[0], cr.inputs[0]); nt.links.new(cr.outputs[0], bg.inputs[0]); nt.links.new(bg.outputs[0], out.inputs[0])
bg.inputs['Strength'].default_value = 0.9
sun = bpy.data.lights.new("Sun", 'SUN'); sun.energy = 2.2; sun.angle = math.radians(2)
so = bpy.data.objects.new("Sun", sun); so.rotation_euler = (math.radians(55), 0, math.radians(40)); sc.collection.objects.link(so)
cam = bpy.data.cameras.new("Cam"); cam.lens = 50; cam.clip_end = 1000
co = bpy.data.objects.new("MainCamera", cam); sc.collection.objects.link(co)
A = [float(a) for a in sys.argv[1:]]
EL, AZ, DIST, TZ = (A + [30, -22, 155, -8][len(A):])[:4]
tgt = Vector((0, 0, TZ)); el = math.radians(EL); az = math.radians(AZ)
dist = DIST
co.location = tgt + Vector((math.sin(-az)*math.cos(el), -math.cos(az)*math.cos(el), math.sin(el)))*dist
co.rotation_euler = (tgt - co.location).to_track_quat('-Z', 'Y').to_euler()
sc.camera = co
sc.render.resolution_x = 1080; sc.render.resolution_y = 1350
sc.view_settings.view_transform = 'Standard'
print("done", {k: len(c.objects) for k, c in COL.items()}, "lamps", lamps)
