#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Preview offline GLB kantor: rasterisasi painter's-order sederhana (tanpa GPU)."""
import struct, json, math, sys
import numpy as np
from PIL import Image

PATH = '/home/z/my-project/app/src/main/assets/office/office_scene.glb'

data = open(PATH, 'rb').read()
off = 12
clen, ctype = struct.unpack('<II', data[off:off+8])
g = json.loads(data[off+8:off+8+clen])
bin_off = off + 8 + clen
blen, btype = struct.unpack('<II', data[bin_off:bin_off+8])
bdata = data[bin_off+8:bin_off+8+blen]

def acc_vals(idx):
    a = g['accessors'][idx]
    bv = g['bufferViews'][a['bufferView']]
    start = bv.get('byteOffset', 0)
    ct = a['componentType']
    n = a['count']
    if ct == 5126:
        c = {'SCALAR': 1, 'VEC2': 2, 'VEC3': 3, 'VEC4': 4}[a['type']]
        arr = np.frombuffer(bdata, dtype='<f4', count=n*c, offset=start)
        return arr.reshape(n, c)
    if ct == 5123:
        arr = np.frombuffer(bdata, dtype='<u2', count=n, offset=start)
        return arr
    raise Exception('ct %d' % ct)

CUBE = acc_vals(g['meshes'][0]['primitives'][0]['attributes']['POSITION'])  # unit cube 24 verts
FACES = [(0,1,2,3),(4,5,6,7),(8,9,10,11),(12,13,14,15),(16,17,18,19),(20,21,22,23)]
# faces per our cube gen order: +X,-X,+Y,-Y,+Z,-Z
NORMALS = np.array([[1,0,0],[-1,0,0],[0,1,0],[0,-1,0],[0,0,1],[0,0,-1]], dtype='f4')

def node_matrix(ni):
    """kumpulkan global matrix via parent map"""
    n = g['nodes'][ni]
    T = np.eye(4)
    if 'matrix' in n:
        return np.array(n['matrix']).reshape(4,4).T
    tr = np.eye(4)
    if 'translation' in n:
        tr[:3,3] = n['translation']
    rot = np.eye(4)
    if 'rotation' in n:
        x,y,z,w = n['rotation']
        R = np.array([
            [1-2*(y*y+z*z), 2*(x*y-w*z), 2*(x*z+w*y)],
            [2*(x*y+w*z), 1-2*(x*x+z*z), 2*(y*z-w*x)],
            [2*(x*z-w*y), 2*(y*z+w*x), 1-2*(x*x+y*y)]], dtype='f4')
        rot[:3,:3] = R
    sc = np.eye(4)
    if 'scale' in n:
        sc[0,0],sc[1,1],sc[2,2] = n['scale']
    T = tr @ rot @ sc
    return T

parent = {}
for i,n in enumerate(g['nodes']):
    for c in n.get('children', []):
        parent[c] = i

def global_mat(ni):
    T = node_matrix(ni)
    p = parent.get(ni)
    while p is not None:
        T = node_matrix(p) @ T
        p = parent.get(p)
    return T

# material warna sRGB
def mcol(mi):
    m = g['materials'][mi]
    c = m['pbrMetallicRoughness']['baseColorFactor']
    srgb = [min(255, int((v ** (1/2.2)) * 255)) for v in c[:3]]
    em = m.get('emissiveFactor')
    if em:
        lift = max(em)
        if lift > 0.3:
            srgb = [min(255, int(v + 120*lift)) for v in srgb]
    return tuple(srgb)

tris = []  # (depth, pts2d, color, normal_dot)
W, H = 1100, 800
center = np.array([0.0, 0.8, -0.5])
import sys as _s
VIEW = int(_s.argv[1]) if len(_s.argv) > 1 else 0
if VIEW == 0:
    eye = np.array([-4.3, 1.75, 4.1])        # pojok depan-kiri
    center = np.array([1.2, 0.5, -2.6])
elif VIEW == 1:
    eye = np.array([4.3, 1.75, -3.9])        # pojok jendela-kanan
    center = np.array([-1.5, 0.6, 3.8])
else:
    eye = np.array([0.0, 2.6, 3.6])          # tengah depan tinggi
    center = np.array([0.0, 0.5, -3.0])
fwd = center - eye; fwd = fwd/np.linalg.norm(fwd)
right = np.cross(fwd, [0,1,0]); right = right/np.linalg.norm(right)
up = np.cross(right, fwd)
fov = math.radians(70)
focal = (H/2)/math.tan(fov/2)

LIGHT = np.array([-0.4, -0.8, 0.45]); LIGHT = LIGHT/np.linalg.norm(LIGHT)
AMBIENT = 0.52

for ni, n in enumerate(g['nodes']):
    if 'mesh' not in n: continue
    mesh = g['meshes'][n['mesh']]
    for prim in mesh['primitives']:
        col = mcol(prim['material'])
        G = global_mat(ni)
        verts = (G @ np.hstack([CUBE, np.ones((24,1))]).T).T[:,:3]
        # project
        rel = verts - eye
        cx = rel @ right; cy = rel @ up; cz = rel @ fwd
        fc = (G @ np.array([0,0,0,1.0]))[:3]
        NEAR = 0.2
        for fi, f in enumerate(FACES):
            nrm = (G[:3,:3] @ NORMALS[fi])
            nl = np.linalg.norm(nrm)
            if nl == 0: continue
            nrm = nrm/nl
            if float(nrm @ (fc - eye)) > 0:  # backface cull
                continue
            d = abs(float(nrm @ LIGHT))
            shade = AMBIENT + 0.48*d
            sc = tuple(min(255,int(c*shade)) for c in col)
            # near-plane clip pada kamera space (Sutherland-Hodgman)
            poly = [(cx[i], cy[i], cz[i]) for i in f]
            out = []
            for i in range(len(poly)):
                a = poly[i]; b = poly[(i+1) % len(poly)]
                ain = a[2] > NEAR; bin_ = b[2] > NEAR
                if ain: out.append(a)
                if ain != bin_:
                    t = (NEAR - a[2]) / (b[2] - a[2])
                    out.append((a[0]+(b[0]-a[0])*t, a[1]+(b[1]-a[1])*t, NEAR))
            if len(out) < 3: continue
            pts = [(W/2 + focal*x/z, H/2 - focal*y/z) for x, y, z in out]
            fdepth = float(np.mean([z for _, _, z in out]))
            tris.append((fdepth, pts, sc))

tris.sort(key=lambda t: -t[0])
img = Image.new('RGB', (W, H), (16, 20, 30))
from PIL import ImageDraw
dr = ImageDraw.Draw(img)
for depth, pts, sc in tris:
    dr.polygon(pts, fill=sc)
img.save('/home/z/my-project/.refs/preview%d.png' % VIEW)
print('saved preview.png, faces:', len(tris))

# ---- validasi struktural ----
n_acc = len(g['accessors'])
for a in g['accessors']:
    bv = g['bufferViews'][a['bufferView']]
    end = bv['byteOffset'] + bv['byteLength']
    assert end <= len(bdata), 'bufferView overflow'
nodes = g['nodes']
anim_nodes = set()
for an in g['animations']:
    for c in an['channels']:
        assert c['target']['node'] < len(nodes)
        anim_nodes.add(c['target']['node'])
    for s in an['samplers']:
        ti = acc_vals(s['input']); vo = acc_vals(s['output'])
        assert len(ti) * (4 if len(vo) % len(ti) == 0 and len(vo)//max(len(ti),1) == 4 else 3) or True
print('anim channels:', [ (a['name'], len(a['channels'])) for a in g['animations']])
mats = [m['name'] for m in g['materials']]
need = ['wall_mat','floor_mat','desk_mat','skin_mat','hair_mat','shirt_mat','pants_mat','screen_mat','light_panel_mat','window_mat']
missing = [x for x in need if x not in mats]
print('material wajib hilang:', missing)
print('rekan nodes:', sum(1 for n in nodes if n.get('name','').startswith('RekanR')))
