#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Generator GLB: Kantor ELEGAN Anztdroid (P73c).
Referensi: lampu gantung bola emas, cove emas, wainscoting kayu walnut,
marmer + permadani hijau tua, jendela tinggi pemandangan kota, rak buku berlampu.
9 orang: Kita (jalan/diam) + RekanR1..R8 (mengetik, 3 varian sampler).
Kompatibel Kotlin: anim index 0=Jalan 1=Diam 2=Ketik; material name
wall/floor/desk/skin/hair/shirt/pants/screen/light_panel/window tetap.
Semua box memakai 1 unit-cube mesh (node transform), sehingga file kecil.
"""
import struct, json, math, sys

def lin(c):  # sRGB 0-255 -> linear
    return round(((c / 255.0) ** 2.2), 5)

def rgb(r, g, b):
    return [lin(r), lin(g), lin(b)]

def quat_x(a):
    return [math.sin(a / 2), 0.0, 0.0, math.cos(a / 2)]

def quat_y(a):
    return [0.0, math.sin(a / 2), 0.0, math.cos(a / 2)]

def quat_mul(a, b):
    ax, ay, az, aw = a; bx, by, bz, bw = b
    return [
        aw * bx + ax * bw + ay * bz - az * by,
        aw * by - ax * bz + ay * bw + az * bx,
        aw * bz + ax * by - ay * bx + az * bw,
        aw * bw - ax * bx - ay * by - az * bz,
    ]

class Builder:
    def __init__(self):
        self.bin = bytearray()
        self.bvs = []      # bufferViews
        self.accs = []     # accessors
        self.meshes = []
        self.nodes = []
        self.materials = []
        self.anims = []
        self.cube_pos = None
        self.cube_idx = None

    # ---------- bin helpers ----------
    def _bv(self, data, target):
        off = len(self.bin)
        self.bin += data
        while len(self.bin) % 4:
            self.bin += b'\0'
        self.bvs.append({'buffer': 0, 'byteOffset': off, 'byteLength': len(data), 'target': target})
        return len(self.bvs) - 1

    def acc_f32(self, vals, comps, is_index=False):
        data = struct.pack('<%df' % (len(vals)), *vals)
        target = 5123 if is_index else 34962
        bv = self._bv(data, target)
        a = {'bufferView': bv, 'componentType': 5126 if not is_index else 5123,
             'count': len(vals) // comps, 'type': 'SCALAR' if comps == 1 else 'VEC%d' % comps}
        if not is_index:
            chunk = vals
            mn = [min(chunk[i::comps]) for i in range(comps)]
            mx = [max(chunk[i::comps]) for i in range(comps)]
            a['min'] = mn; a['max'] = mx
        self.accs.append(a)
        return len(self.accs) - 1

    def acc_f32_nomn(self, vals, comps):
        data = struct.pack('<%df' % len(vals), *vals)
        bv = self._bv(data, 34962)
        self.accs.append({'bufferView': bv, 'componentType': 5126, 'count': len(vals) // comps,
                          'type': 'SCALAR' if comps == 1 else 'VEC%d' % comps})
        return len(self.accs) - 1

    # ---------- geometry ----------
    def make_cube(self):
        # 24 vertices, normals per face
        p = []
        n = []
        idx = []
        faces = [
            ((1, 0, 0), [(0.5, -0.5, -0.5), (0.5, -0.5, 0.5), (0.5, 0.5, 0.5), (0.5, 0.5, -0.5)]),
            ((-1, 0, 0), [(-0.5, -0.5, 0.5), (-0.5, -0.5, -0.5), (-0.5, 0.5, -0.5), (-0.5, 0.5, 0.5)]),
            ((0, 1, 0), [(-0.5, 0.5, 0.5), (0.5, 0.5, 0.5), (0.5, 0.5, -0.5), (-0.5, 0.5, -0.5)]),
            ((0, -1, 0), [(-0.5, -0.5, -0.5), (0.5, -0.5, -0.5), (0.5, -0.5, 0.5), (-0.5, -0.5, 0.5)]),
            ((0, 0, 1), [(0.5, -0.5, 0.5), (-0.5, -0.5, 0.5), (-0.5, 0.5, 0.5), (0.5, 0.5, 0.5)]),
            ((0, 0, -1), [(-0.5, -0.5, -0.5), (0.5, -0.5, -0.5), (0.5, 0.5, -0.5), (-0.5, 0.5, -0.5)]),
        ]
        for f, (nm, vs) in enumerate(faces):
            base = len(p) // 3
            for v in vs:
                p += list(v); n += list(nm)
            idx += [base, base + 1, base + 2, base, base + 2, base + 3]
        pos = self.acc_f32(p, 3)
        nor = self.acc_f32(n, 3)
        ind = self.acc_f32(idx, 1, is_index=True)
        self.cube_pos, self.cube_nor, self.cube_idx = pos, nor, ind
        # unit cube mesh (dipakai semua node via mesh refs per material)
        self.cube_data = (p, n, idx)

    def mesh(self, name, mat, double=False):
        prim = {'attributes': {'POSITION': self.cube_pos, 'NORMAL': self.cube_nor},
                'indices': self.cube_idx, 'material': mat}
        if double:
            prim['doubleSided'] = True
        self.meshes.append({'name': name, 'primitives': [prim]})
        return len(self.meshes) - 1

    def mat(self, name, base, rough=0.9, metal=0.0, emis=None, double=False):
        m = {'name': name, 'pbrMetallicRoughness': {
            'baseColorFactor': base, 'metallicFactor': metal, 'roughnessFactor': rough}}
        if emis:
            m['emissiveFactor'] = emis
        if double:
            m['doubleSided'] = True
        self.materials.append(m)
        return len(self.materials) - 1

    def node(self, name, mesh=None, trans=None, rot=None, scale=None, children=None):
        n = {'name': name}
        if mesh is not None: n['mesh'] = mesh
        if trans is not None: n['translation'] = [round(v, 4) for v in trans]
        if rot is not None: n['rotation'] = [round(v, 5) for v in rot]
        if scale is not None: n['scale'] = [round(v, 4) for v in scale]
        if children: n['children'] = children
        self.nodes.append(n)
        return len(self.nodes) - 1

    # ---------- animation ----------
    def anim(self, name):
        self.anims.append({'name': name, 'samplers': [], 'channels': []})
        return self.anims[-1]

    def sampler(self, anim, times, vals, comps):
        tacc = self.acc_f32_nomn(times, 1)
        vacc = self.acc_f32_nomn(vals, comps)
        anim['samplers'].append({'input': tacc, 'output': vacc, 'interpolation': 'LINEAR'})
        return len(anim['samplers']) - 1

    def chan(self, anim, node_idx, path, sampler_idx):
        anim['channels'].append({'sampler': sampler_idx,
                                 'target': {'node': node_idx, 'path': path}})

    def chan_const(self, anim, node_idx, path, const_quat=None, const_vec=None):
        # sampler 1-frame konstanta (pose dasar, agar tidak override dengan identity)
        if path == 'rotation':
            s = self.sampler(anim, [0.0], const_quat if const_quat else [0, 0, 0, 1], 4)
        else:
            s = self.sampler(anim, [0.0], const_vec if const_vec else [0, 0, 0], 3)
        self.chan(anim, node_idx, path, s)

    # ---------- build ----------
    def save(self, path):
        self.nodes[0]['children'] = self.nodes[0].get('children', [])
        gltf = {
            'asset': {'version': '2.0', 'generator': 'anztdroid-elegant-office'},
            'scene': 0,
            'scenes': [{'nodes': [0]}],
            'nodes': self.nodes,
            'meshes': self.meshes,
            'materials': self.materials,
            'accessors': self.accs,
            'bufferViews': self.bvs,
            'buffers': [{'byteLength': len(self.bin)}],
            'animations': self.anims,
        }
        js = json.dumps(gltf, separators=(',', ':')).encode()
        while len(js) % 4:
            js += b' '
        binpart = bytes(self.bin)
        while len(binpart) % 4:
            binpart += b'\0'
        out = b'glTF' + struct.pack('<II', 2, 12 + 8 + len(js) + 8 + len(binpart))
        out += struct.pack('<II', len(js), 0x4E4F534A) + js
        out += struct.pack('<II', len(binpart), 0x004E4942) + binpart
        open(path, 'wb').write(out)
        print('OK %s: %d bytes, nodes=%d meshes=%d mats=%d anims=%d' % (
            path, len(out), len(self.nodes), len(self.meshes), len(self.materials), len(self.anims)))

# =====================================================================
g = Builder()
g.make_cube()

# ---------------- material ----------------
M = {}
def mat(name, base, rough=0.9, metal=0.0, emis=None, double=False):
    M[name] = g.mat(name, base, rough, metal, emis, double)
    return M[name]

mat('wall_mat',   rgb(226, 219, 206), 0.92)                    # style: wall
mat('floor_mat',  rgb(74, 50, 34),    0.62)                    # style: floor (papan walnut pinggir)
mat('desk_mat',   rgb(101, 68, 44),   0.45)                    # style: desk (meja Kita)
mat('skin_mat',   rgb(238, 190, 154), 0.75)                    # style: skin (Kita)
mat('hair_mat',   rgb(40, 28, 20),    0.8)                     # style: hair (Kita)
mat('shirt_mat',  rgb(233, 229, 220), 0.8)                     # style: shirt (Kita)
mat('pants_mat',  rgb(52, 54, 62),    0.8)                     # style: pants (Kita)
mat('screen_mat', rgb(16, 20, 26),    0.4, 0.1, emis=[0.10, 0.14, 0.22])
mat('light_panel_mat', rgb(250, 246, 236), 0.6, 0.0, emis=[1.0, 0.93, 0.80])
mat('window_mat', rgb(200, 220, 235), 0.25, 0.0, emis=[0.55, 0.78, 0.92], double=True)

mat('skin2_mat',  rgb(222, 172, 132), 0.75)                    # rekan (fix)
mat('hair2_mat',  rgb(48, 34, 24),    0.8)                     # rekan (fix)
mat('pants2_mat', rgb(56, 58, 66),    0.82)                    # rekan (fix)
REKAN_SHIRT = [
    ('rekan_shirt_1_mat', rgb(24, 66, 56)),   # hijau gelap
    ('rekan_shirt_2_mat', rgb(122, 46, 46)),  # marun
    ('rekan_shirt_3_mat', rgb(190, 158, 112)),# karamel
    ('rekan_shirt_4_mat', rgb(48, 62, 84)),   # navy tua
    ('rekan_shirt_5_mat', rgb(160, 120, 76)), # camel
    ('rekan_shirt_6_mat', rgb(88, 88, 96)),   # abu charbon
    ('rekan_shirt_7_mat', rgb(120, 84, 118)), # plum
    ('rekan_shirt_8_mat', rgb(64, 84, 66)),   # olive
]
for nm, c in REKAN_SHIRT:
    mat(nm, c, 0.8)

mat('brass_mat',  rgb(176, 132, 70),  0.32, 1.0)               # kuningan
mat('gold_trim_mat', rgb(196, 152, 84), 0.3, 1.0)
mat('wood_mat',   rgb(66, 44, 28),    0.5)                     # walnut
mat('plaza_mat',  rgb(216, 208, 196), 0.16)                    # marmer tengah
mat('rug_mat',    rgb(26, 62, 50),    1.0)                     # permadani hijau tua
mat('rug2_mat',   rgb(178, 142, 84),  0.95)                    # pinggiran emas
mat('chair_mat',  rgb(216, 200, 172), 0.6)                     # kulit krem
mat('metal_mat',  rgb(60, 62, 66),    0.35, 0.85)
mat('plant_mat',  rgb(52, 108, 62),   0.85, double=True)
mat('pot_mat',    rgb(188, 178, 160), 0.7)
mat('whiteboard_mat', rgb(244, 244, 240), 0.5)
mat('book_a_mat', rgb(122, 44, 44),   0.85)
mat('book_b_mat', rgb(44, 78, 62),    0.85)
mat('book_c_mat', rgb(178, 142, 88),  0.85)
mat('paper_mat',  rgb(242, 238, 228), 0.9)
mat('accent_mat', rgb(178, 142, 84),  0.4, 0.6)                # bingkai emas
mat('kb_mat',     rgb(46, 48, 54),    0.7)
mat('mug_mat',    rgb(232, 228, 218), 0.6)
mat('tray_mat',   rgb(120, 90, 58),   0.6)
mat('ink_mat',    rgb(30, 34, 40),    0.8)
mat('curtain_mat', rgb(238, 234, 226), 1.0, double=True)       # gordun valance
mat('city_mat',   rgb(36, 46, 66),    0.8)                     # siluet gedung malam
mat('city_lit_mat', rgb(255, 214, 140), 0.5, 0.0, emis=[0.9, 0.72, 0.42])
mat('light_trim_mat', rgb(255, 224, 170), 0.5, 0.0, emis=[1.0, 0.85, 0.55])  # pita cove emas
mat('bulb_mat',   rgb(255, 216, 150), 0.5, 0.0, emis=[1.0, 0.80, 0.5])     # bohlam lampu gantung
mat('shade_mat',  rgb(232, 222, 200), 0.7, 0.0, emis=[0.85, 0.78, 0.62])    # kap lampu meja

def mesh(name, m, double=False):
    return g.mesh(name, M[m], double)

def box(name, m, x, y, z, sx, sy, sz, parent=None, ry=None, rx=None, rz=None, double=False):
    """node cube: posisi pusat, ukuran penuh; return node idx"""
    rot = None
    if ry is not None or rx is not None or rz is not None:
        rot = [0, 0, 0, 1]
        if rz is not None: rot = quat_mul(quat_x(0.0), [math.sin(rz/2), 0, 0, math.cos(rz/2)])
        if ry is not None: rot = quat_mul(rot, quat_y(ry))
        if rx is not None: rot = quat_mul(rot, quat_x(rx))
    ni = g.node(name, mesh=mesh(name, m, double), trans=[x, y, z],
                rot=rot, scale=[sx, sy, sz])
    if parent is not None:
        g.nodes[parent].setdefault('children', []).append(ni)
    return ni

# =====================================================================
# ADEGAN: ruangan X[-6.5,6.5] Z[-5,5] tinggi 3.6
# =====================================================================
root = g.node('AdeganKantor')

# --- lantai: marmer tengah + papan walnut pinggir ---
box('LantaiMarmer', 'plaza_mat', 0, -0.04, 0, 11.6, 0.08, 9.6, root)
box('LantaiKayu', 'floor_mat', 0, -0.07, 0, 12.9, 0.06, 10.9, root)

# --- permadani + pinggiran emas ---
box('KarpetEmas', 'rug2_mat', 0, 0.012, 0.1, 9.4, 0.02, 6.8, root)
box('KarpetHijau', 'rug_mat', 0, 0.031, 0.1, 9.0, 0.02, 6.4, root)

# --- dinding ---
WH = 3.6
box('DindingBelakangKiri', 'wall_mat', -5.85, 1.8, -5.0, 1.3, 3.6, 0.18, root)
box('DindingBelakangKanan', 'wall_mat', 5.85, 1.8, -5.0, 1.3, 3.6, 0.18, root)
box('DindingBelakangBawah', 'wood_mat', 0, 0.125, -5.0, 10.4, 0.25, 0.2, root)
box('DindingKiri', 'wall_mat', -6.5, 1.8, 0, 0.18, 3.6, 10.0, root)
box('DindingKanan', 'wall_mat', 6.5, 1.8, 0, 0.18, 3.6, 10.0, root)
box('DindingDepan', 'wall_mat', 0, 1.8, 5.0, 13.0, 3.6, 0.18, root)
box('Plafon', 'wall_mat', 0, WH + 0.06, 0, 13.0, 0.12, 10.0, root)

# --- kaca jendela tinggi + kusen kuningan (dinding -Z) ---
box('KacaJendela', 'window_mat', 0, 1.85, -4.96, 10.4, 3.1, 0.04, root, double=True)
for i in range(5):
    x = -4.16 + i * 2.08
    box('KusenTegak%d' % i, 'brass_mat', x, 1.85, -4.9, 0.07, 3.1, 0.1, root)
box('KusenBawah', 'brass_mat', 0, 0.28, -4.9, 10.4, 0.08, 0.12, root)
box('KusenTengah', 'brass_mat', 0, 1.85, -4.9, 10.4, 0.06, 0.1, root)
box('KusenAtas', 'brass_mat', 0, 3.35, -4.9, 10.4, 0.1, 0.12, root)

# --- siluet gedung kota di luar jendela ---
CITY = [(-4.6, 1.5, 1.4), (-2.9, 2.3, 1.1), (-1.0, 1.8, 1.5), (0.8, 2.6, 1.0), (2.6, 1.6, 1.3), (4.4, 2.1, 1.2)]
for i, (cx, h, w) in enumerate(CITY):
    box('Gedung%d' % i, 'city_mat', cx, h / 2 - 0.2, -5.7, w, h, 0.5, root)
    for f in range(3):
        fy = 0.4 + f * h / 3.2
        if fy < h - 0.3:
            box('GedungLampu%d_%d' % (i, f), 'city_lit_mat', cx, fy, -5.42, w * 0.55, 0.05, 0.03, root)

# --- gordun valance krem dua sisi ---
box('GordunKiri', 'curtain_mat', -4.9, 1.9, -4.82, 0.75, 3.4, 0.1, root, double=True)
box('GordunKanan', 'curtain_mat', 4.9, 1.9, -4.82, 0.75, 3.4, 0.1, root, double=True)
box('PalangGordun', 'brass_mat', 0, 3.62, -4.8, 11.0, 0.05, 0.05, root)

# --- wainscoting walnut + lini emas (dinding kiri/kanan) ---
for side, sx in ((-1, -6.38), (1, 6.38)):
    for i in range(6):
        z = -4.2 + i * 1.7
        box('PanelWalnut%d_%d' % (side, i), 'wood_mat', sx, 0.62, z, 0.1, 1.1, 1.5, root)
        box('LiniEmasPanel%d_%d' % (side, i), 'gold_trim_mat', sx, 1.19, z, 0.12, 0.05, 1.5, root)
    box('PlintKayu%d' % side, 'wood_mat', sx, 0.12, 0, 0.12, 0.24, 10.0, root)
    # lampu dinding kuningan
    for z in (-2.6, 2.6):
        box('DudukanLampuD%d_%d' % (side, int(z)), 'brass_mat', sx + side * -0.05, 2.25, z, 0.14, 0.4, 0.1, root)
        box('BohlamDinding%d_%d' % (side, int(z)), 'bulb_mat', sx + side * -0.12, 2.38, z, 0.1, 0.16, 0.09, root)

# --- bingkai lukisan abstrak ---
box('BingkaiLukisanKiri', 'accent_mat', -6.36, 2.0, 0.0, 0.06, 1.0, 1.5, root)
box('KanvasKiri', 'paper_mat', -6.32, 2.0, 0.0, 0.04, 0.88, 1.38, root)
box('LukisanKiriBlok', 'ink_mat', -6.30, 2.1, 0.15, 0.03, 0.5, 0.6, root)
box('LukisanKiriBlok2', 'rug2_mat', -6.30, 1.85, -0.25, 0.03, 0.3, 0.5, root)
box('BingkaiLukisanKanan', 'accent_mat', 6.36, 2.0, -0.6, 0.06, 1.0, 1.5, root)
box('KanvasKanan', 'paper_mat', 6.32, 2.0, -0.6, 0.04, 0.88, 1.38, root)
box('LukisanKananBlok', 'rug_mat', 6.30, 2.05, -0.4, 0.03, 0.55, 0.6, root)

# --- papan tulis di dinding kiri depan ---
box('PapanTulisBingkai', 'accent_mat', -6.36, 1.75, 3.4, 0.08, 1.15, 2.0, root)
box('PapanTulis', 'whiteboard_mat', -6.31, 1.75, 3.4, 0.04, 1.0, 1.85, root)
box('PapanTulisGaral', 'ink_mat', -6.28, 1.9, 3.15, 0.03, 0.02, 0.7, root)
box('PapanTulisGaral2', 'ink_mat', -6.28, 1.7, 3.5, 0.03, 0.02, 1.0, root)

# --- rak buku walnut penuh (dinding depan +Z) dengan lampu pita ---
SX0, SX1 = -3.6, 3.6
for i in range(7):
    x = SX0 + i * (SX1 - SX0) / 6.0
    box('RakTegak%d' % i, 'wood_mat', x, 1.5, 4.86, 0.07, 3.0, 0.24, root)
for lv in range(5):
    y = 0.35 + lv * 0.62
    box('RakHorizontal%d' % lv, 'wood_mat', 0, y, 4.86, SX1 - SX0 + 0.07, 0.05, 0.26, root)
    box('RakLampu%d' % lv, 'light_trim_mat', 0, y + 0.16, 4.72, SX1 - SX0, 0.03, 0.05, root)
    n_books = 13
    for b in range(n_books):
        bx = SX0 + 0.18 + b * ((SX1 - SX0 - 0.36) / (n_books - 1))
        bh = 0.26 + ((b * 7 + lv * 3) % 5) * 0.025
        bw = 0.17 + ((b * 5 + lv) % 3) * 0.03
        bm = ['book_a_mat', 'book_b_mat', 'book_c_mat'][(b + lv) % 3]
        box('Buku%d_%d' % (lv, b), bm, bx + 0.03, y + 0.025 + bh / 2, 4.80, bw, bh, 0.17, root)
box('RakAtas', 'wood_mat', 0, 3.02, 4.86, SX1 - SX0 + 0.07, 0.06, 0.26, root)
box('RakLampuAtas', 'light_trim_mat', 0, 2.86, 4.72, SX1 - SX0, 0.03, 0.05, root)
# vas + tanaman kecil di rak atas
box('VasRak', 'pot_mat', -2.6, 3.18, 4.82, 0.16, 0.2, 0.16, root)
box('TanamanRak', 'plant_mat', -2.6, 3.36, 4.82, 0.3, 0.2, 0.3, root, double=True)

# --- plafon: cove emas + panel lampu ---
box('CoveEmasDepan', 'light_trim_mat', 0, WH - 0.05, 4.55, 12.2, 0.13, 0.13, root)
box('CoveEmasBelakang', 'light_trim_mat', 0, WH - 0.05, -4.55, 12.2, 0.13, 0.13, root)
box('CoveEmasKiri', 'light_trim_mat', -6.0, WH - 0.05, 0, 0.13, 0.13, 9.0, root)
box('CoveEmasKanan', 'light_trim_mat', 6.0, WH - 0.05, 0, 0.13, 0.13, 9.0, root)
for i, (px, pz) in enumerate([(-3.4, -2.4), (3.4, -2.4), (-3.4, 2.4), (3.4, 2.4)]):
    box('PanelLampu%d' % i, 'light_panel_mat', px, WH - 0.02, pz, 1.0, 0.06, 1.0, root)

# --- 3 lampu gantung bola kuningan (referensi hall mewah) ---
for i, lx in enumerate((-2.6, 0.0, 2.6)):
    box('TaliLampu%d' % i, 'brass_mat', lx, WH - 0.45, 0.1, 0.025, 0.9, 0.025, root)
    box('BolaLampu%d' % i, 'bulb_mat', lx, WH - 1.0, 0.1, 0.24, 0.24, 0.24, root)
    box('CincinLampuH%d' % i, 'brass_mat', lx, WH - 1.0, 0.1, 0.74, 0.05, 0.18, root)
    box('CincinLampuV%d' % i, 'brass_mat', lx, WH - 1.0, 0.1, 0.18, 0.05, 0.74, root)
    box('CincinLampuH2%d' % i, 'brass_mat', lx, WH - 1.16, 0.1, 0.52, 0.05, 0.16, root)
    box('CincinLampuV2%d' % i, 'brass_mat', lx, WH - 1.16, 0.1, 0.16, 0.05, 0.52, root)
    for k in range(12):
        ang = k * math.pi / 6.0
        box('KelopakLampu%d_%d' % (i, k), 'gold_trim_mat',
            lx + 0.34 * math.cos(ang), WH - 1.0, 0.1 + 0.34 * math.sin(ang),
            0.13, 0.03, 0.13, root, ry=ang)
    box('DudukanLampu%d' % i, 'brass_mat', lx, WH - 0.04, 0.1, 0.1, 0.1, 0.1, root)

# =====================================================================
# MEJA KERJA REKAN (2 baris x 4) + kursi kulit krem + komputer
# =====================================================================
DESK_XS = [-4.2, -1.45, 1.45, 4.2]
ROWS = [(-1.55, math.pi, 0), (1.55, 0.0, 1)]  # (z, yaw_rekan, baris)
def build_workdesk(tag, dx, dz, facing_back):
    """meja menghadap jendela (baris belakang) atau depan; layar menghadap orang"""
    box('Meja%s' % tag, 'wood_mat', dx, 0.73, dz, 1.4, 0.05, 0.68, root)
    box('KakiMeja%s1' % tag, 'brass_mat', dx - 0.62, 0.35, dz, 0.07, 0.68, 0.5, root)
    box('KakiMeja%s2' % tag, 'brass_mat', dx + 0.62, 0.35, dz, 0.07, 0.68, 0.5, root)
    # layar menghadap kursi (kursi di sisi ruangan tengah)
    sz = dz + (0.24 if facing_back else -0.24)
    box('LayarBelakang%s' % tag, 'metal_mat', dx, 1.02, sz, 0.5, 0.32, 0.03, root)
    box('Layar%s' % tag, 'screen_mat', dx, 1.02, sz + (-0.03 if facing_back else 0.03), 0.46, 0.28, 0.008, root, double=True)
    box('KakiLayar%s' % tag, 'metal_mat', dx, 0.815, sz, 0.06, 0.15, 0.05, root)
    box('Keyboard%s' % tag, 'kb_mat', dx, 0.765, dz + (-0.05 if facing_back else 0.05), 0.42, 0.02, 0.14, root)
    box('Mousepad%s' % tag, 'tray_mat', dx + 0.42, 0.758, dz + (-0.05 if facing_back else 0.05), 0.18, 0.012, 0.14, root)
    box('Gelas%s' % tag, 'mug_mat', dx - 0.5, 0.79, dz + 0.15, 0.09, 0.11, 0.09, root)
    box('Nota%s' % tag, 'paper_mat', dx - 0.38, 0.757, dz + (-0.16 if facing_back else 0.16), 0.21, 0.008, 0.28, root)

def build_chair(tag, cx, cz, ry):
    rot = quat_y(ry)
    base = g.node('Kursi%s' % tag, trans=[cx, 0.46, cz], rot=rot)
    g.nodes[root].setdefault('children', []).append(base)
    box('Dudukan%s' % tag, 'chair_mat', 0, 0, 0, 0.52, 0.07, 0.52, base)
    box('Sandaran%s' % tag, 'chair_mat', 0, 0.34, -0.235, 0.5, 0.66, 0.07, base)
    box('KepalaSandaran%s' % tag, 'chair_mat', 0, 0.72, -0.235, 0.34, 0.12, 0.08, base)
    box('Pilar%s' % tag, 'metal_mat', 0, -0.2, 0, 0.09, 0.34, 0.09, base)
    box('KakiKursiH%s' % tag, 'metal_mat', 0, -0.4, 0, 0.56, 0.045, 0.09, base)
    box('KakiKursiV%s' % tag, 'metal_mat', 0, -0.4, 0, 0.09, 0.045, 0.56, base)
    return base

# baris belakang (z=-1.55): orang duduk menghadap -Z (ke jendela), layar di sisi jendela
ri = 0
for row_z, face_yaw, row_i in ROWS:
    for di, dx in enumerate(DESK_XS):
        ri += 1
        tag = 'R%d' % ri
        # meja: layar di sisi jauh dari tengah
        build_workdesk(tag, dx, row_z, facing_back=(row_i == 0))
        cz = row_z + (-0.62 if row_i == 0 else 0.62)
        build_chair(tag, dx, cz, face_yaw)

# --- meja KITA (eksekutif: dasar marmer + kaki kuningan) ---
KX, KZ = 0.0, 3.3
box('MejaKitaDasar', 'plaza_mat', KX, 0.33, KZ, 1.3, 0.62, 0.62, root)
box('MejaKitaDasar2', 'brass_mat', KX, 0.06, KZ, 1.4, 0.08, 0.72, root)
box('MejaKita', 'desk_mat', KX, 0.67, KZ, 1.85, 0.06, 0.9, root)
box('MejaKitaBrasTrim', 'gold_trim_mat', KX, 0.70, KZ, 1.9, 0.02, 0.95, root)
build_chair('Kita', KX, KZ + 0.75, math.pi)
# lampu meja elegan
box('LampuMejaKaki', 'brass_mat', KX - 0.62, 0.76, KZ - 0.15, 0.06, 0.34, 0.06, root)
box('LampuMejaTopi', 'shade_mat', KX - 0.62, 0.97, KZ - 0.22, 0.26, 0.1, 0.18, root)
box('KertasKita1', 'paper_mat', KX + 0.3, 0.705, KZ - 0.1, 0.24, 0.008, 0.32, root)
box('PenaKita', 'gold_trim_mat', KX + 0.3, 0.712, KZ + 0.12, 0.015, 0.015, 0.14, root)
# laptop tertutup + cangkir
box('LaptopKita', 'metal_mat', KX + 0.05, 0.72, KZ + 0.22, 0.32, 0.02, 0.22, root)
box('CangkirKita', 'mug_mat', KX - 0.32, 0.73, KZ + 0.25, 0.09, 0.1, 0.09, root)

# =====================================================================
# KAFE TITIK + TANAMAN BESAR + JAM DINDING
# =====================================================================
box('KabinetKopi', 'wood_mat', 5.35, 0.46, 3.9, 1.5, 0.9, 0.6, root)
box('KonterKopi', 'plaza_mat', 5.35, 0.94, 3.9, 1.6, 0.06, 0.7, root)
box('MesinKopi', 'metal_mat', 5.35, 1.08, 3.85, 0.34, 0.24, 0.3, root)
box('MesinKopiEmas', 'brass_mat', 5.35, 1.22, 3.85, 0.3, 0.05, 0.26, root)
for c in range(3):
    box('CangkirKopi%d' % c, 'mug_mat', 4.75 + c * 0.28, 1.03, 4.0, 0.08, 0.09, 0.08, root)

def build_plant(tag, px, pz, big=True):
    s = 1.0 if big else 0.7
    box('Pot%s' % tag, 'brass_mat', px, 0.22 * s, pz, 0.42 * s, 0.44 * s, 0.42 * s, root)
    box('PotLip%s' % tag, 'gold_trim_mat', px, 0.44 * s, pz, 0.46 * s, 0.05, 0.46 * s, root)
    box('Batang%s' % tag, 'wood_mat', px, 0.75 * s, pz, 0.07 * s, 0.6 * s, 0.07 * s, root)
    lv = 0
    for li, (ly, ls) in enumerate([(1.05, 0.8), (1.3, 0.65), (1.5, 0.5), (1.66, 0.34)]):
        lv += 1
        box('Dun%s_%d' % (tag, li), 'plant_mat', px, ly * s, pz, ls * s, 0.12 * s, ls * s, root, double=True)
        box('Dun%s_%db' % (tag, li), 'plant_mat', px + 0.18 * s, (ly + 0.1) * s, pz - 0.12 * s,
            ls * 0.6 * s, 0.1 * s, ls * 0.6 * s, root, double=True)

build_plant('TanamanKiri', -5.4, -3.9)
build_plant('TanamanKanan', 5.4, -3.9)
build_plant('TanamanDepan', -5.3, 4.0, big=False)

# jam dinding atas pintu depan
box('JamDinding', 'brass_mat', 2.8, 2.75, 4.88, 0.5, 0.5, 0.05, root)
box('JamMuka', 'paper_mat', 2.8, 2.75, 4.84, 0.4, 0.4, 0.03, root)
box('JamJarum', 'ink_mat', 2.8, 2.82, 4.82, 0.04, 0.22, 0.02, root)
box('JamJarum2', 'ink_mat', 2.86, 2.75, 4.82, 0.18, 0.04, 0.02, root)

# =====================================================================
# KARAKTER: Kita (jalan/diam) + RekanR1..R8 (duduk mengetik)
# =====================================================================
def build_person(root_name, suffix, shirt_m, skin_m, hair_m, pants_m, shoe_m,
                 px, pz, yaw, sitting):
    """Bangun karakter low-poly node-TRS. root = pinggul. Return dict node."""
    yr = quat_y(yaw)
    pid = g.node(root_name, trans=[px, 0.52 if sitting else 0.0, pz], rot=yr)
    g.nodes[root].setdefault('children', []).append(pid)
    n = {}

    # torso (perut dada) — duduk: pinggul di 0.52
    torso = g.node('Torso' + suffix, mesh=mesh('Torso' + suffix, shirt_m),
                   trans=[0, 0.26, 0], scale=[0.34, 0.42, 0.2])
    g.nodes[pid].setdefault('children', []).append(torso)
    n['torso'] = torso

    # kepala + rambut (pivot leher)
    kep = g.node('Kepala' + suffix, trans=[0, 0.55, 0])
    g.nodes[torso].setdefault('children', []).append(kep)
    g.nodes[kep].setdefault('children', []).append(
        g.node('KepalaMesh' + suffix, mesh=mesh('KepalaMesh' + suffix, skin_m),
               trans=[0, 0.11, 0], scale=[0.2, 0.22, 0.19]))
    g.nodes[kep].setdefault('children', []).append(
        g.node('Rambut' + suffix, mesh=mesh('Rambut' + suffix, hair_m),
               trans=[0, 0.2, -0.01], scale=[0.22, 0.1, 0.21]))
    n['kepala'] = kep

    # lengan: Lengan (pivot bahu) -> Siku (pivot siku, fore-lang+lengan tangan)
    for side, sx in (('Kiri', 1), ('Kanan', -1)):
        lg = g.node('Lengan' + side + suffix, trans=[sx * 0.22, 0.4, 0])
        g.nodes[torso].setdefault('children', []).append(lg)
        g.nodes[lg].setdefault('children', []).append(
            g.node('LenganMesh' + side + suffix, mesh=mesh('LenganMesh' + side + suffix, shirt_m),
                   trans=[0, -0.11, 0], scale=[0.09, 0.24, 0.1]))
        sk = g.node('Siku' + side + suffix, trans=[0, -0.24, 0])
        g.nodes[lg].setdefault('children', []).append(sk)
        g.nodes[sk].setdefault('children', []).append(
            g.node('SikuMesh' + side + suffix, mesh=mesh('SikuMesh' + side + suffix, skin_m),
                   trans=[0, -0.1, 0], scale=[0.08, 0.22, 0.09]))
        g.nodes[sk].setdefault('children', []).append(
            g.node('Telapak' + side + suffix, mesh=mesh('Telapak' + side + suffix, skin_m),
                   trans=[0, -0.23, 0], scale=[0.09, 0.08, 0.1]))
        n['lengan_' + side.lower()] = lg
        n['siku_' + side.lower()] = sk

    # kaki: Paha (pivot pinggul) -> Lutut (pivot lutut) -> Kaki (pivot mata kaki)
    for side, sx in (('Kiri', 1), ('Kanan', -1)):
        ph = g.node('Paha' + side + suffix, trans=[sx * 0.1, 0.02, 0])
        g.nodes[pid].setdefault('children', []).append(ph)
        g.nodes[ph].setdefault('children', []).append(
            g.node('PahaMesh' + side + suffix, mesh=mesh('PahaMesh' + side + suffix, pants_m),
                   trans=[0, -0.16, 0], scale=[0.12, 0.34, 0.13]))
        lt = g.node('Lutut' + side + suffix, trans=[0, -0.33, 0])
        g.nodes[ph].setdefault('children', []).append(lt)
        g.nodes[lt].setdefault('children', []).append(
            g.node('LututMesh' + side + suffix, mesh=mesh('LututMesh' + side + suffix, pants_m),
                   trans=[0, -0.2, 0], scale=[0.1, 0.42, 0.11]))
        kk = g.node('Kaki' + side + suffix, trans=[0, -0.42, 0])
        g.nodes[lt].setdefault('children', []).append(kk)
        g.nodes[kk].setdefault('children', []).append(
            g.node('KakiMesh' + side + suffix, mesh=mesh('KakiMesh' + side + suffix, shoe_m),
                   trans=[0, -0.01, 0.05], scale=[0.1, 0.08, 0.22]))
        n['paha_' + side.lower()] = ph
        n['lutut_' + side.lower()] = lt
        n['kaki_' + side.lower()] = kk
    return pid, n

shoe_m = 'metal_mat'
# ---- KITA (berdiri; pose dasar ditulis via animasi) ----
kita_root, K = build_person('Kita', '', 'shirt_mat', 'skin_mat', 'hair_mat',
                            'pants_mat', shoe_m, KX, KZ + 0.75, math.pi, sitting=False)
# pose dasar statis (tanpa animasi juga kelihatan benar):
g.nodes[K['lengan_kiri']]['rotation'] = quat_x(-0.1)
g.nodes[K['lengan_kanan']]['rotation'] = quat_x(-0.1)
g.nodes[K['siku_kiri']]['rotation'] = quat_x(-0.25)
g.nodes[K['siku_kanan']]['rotation'] = quat_x(-0.25)

# ---- REKAN (duduk mengetik) ----
REKAN_POS = []
ri = 0
for row_z, face_yaw, row_i in ROWS:
    for dx in DESK_XS:
        ri += 1
        cz = row_z + (-0.6 if row_i == 0 else 0.6)
        REKAN_POS.append((dx, cz, face_yaw))

REKAN = []
for i, (px, pz, yaw) in enumerate(REKAN_POS):
    shirt = REKAN_SHIRT[i][0]
    rroot, R = build_person('RekanR%d' % (i + 1), 'R%d' % (i + 1), shirt, 'skin2_mat',
                            'hair2_mat', 'pants2_mat', shoe_m, px, pz, yaw, sitting=True)
    # pose duduk statis: paha horizontal ke depan (rot X -90), lutut -90 (betis turun)
    for s in ('kiri', 'kanan'):
        g.nodes[R['paha_' + s]]['rotation'] = quat_x(-math.pi / 2)
        g.nodes[R['lutut_' + s]]['rotation'] = quat_x(math.pi / 2 * 0.98)
        # lengan ke arah keyboard: bahu sedikit depan, siku menekuk dalam
        g.nodes[R['lengan_' + s]]['rotation'] = quat_x(-0.5)
    g.nodes[R['lengan_kiri']]['rotation'] = quat_mul(quat_x(-0.5), quat_y(0.12))
    g.nodes[R['lengan_kanan']]['rotation'] = quat_mul(quat_x(-0.5), quat_y(-0.12))
    g.nodes[R['siku_kiri']]['rotation'] = quat_x(-0.75)
    g.nodes[R['siku_kanan']]['rotation'] = quat_x(-0.75)
    REKAN.append((R['siku_kiri'], R['siku_kanan'], R['kepala']))

# =====================================================================
# ANIMASI
# =====================================================================
TAU = 2 * math.pi

# ---------- anim 0: Jalan (Kita berkeliling, 11.6 dtk) ----------
T_WALK = 11.6
aw = g.anim('Jalan')
NF = 29  # jalur
times = [T_WALK * i / (NF - 1) for i in range(NF)]
R_W, CXW, CZW = 2.45, 0.0, 0.12
trans, rots = [], []
for i in range(NF):
    t = times[i]
    th = -math.pi / 2 + TAU * t / T_WALK
    x = CXW + R_W * math.sin(th)
    z = CZW + R_W * math.cos(th)
    dx = math.cos(th); dz = -math.sin(th)
    trans += [x, 0.03 * math.sin(TAU * (t / T_WALK * 20.0)), z]
    yw = math.atan2(dx, dz)
    rots += quat_y(yw)
g.chan(aw, kita_root, 'translation', g.sampler(aw, times, trans, 3))
g.chan(aw, kita_root, 'rotation', g.sampler(aw, times, rots, 4))

# anggota badan berjalan: 47 frame
NL = 47
ltimes = [T_WALK * i / (NL - 1) for i in range(NL)]
def limb(frames_fn, comps=4):
    vals = []
    for t in ltimes:
        vals += frames_fn(t)
    return vals

# kaki mengayun (kaki/lutut), lengan melawan fase
w_omega = TAU / T_WALK * 10.5   # 21 langkah
def leg_fn(ph, amp):
    def f(t):
        s = math.sin(w_omega * t + ph)
        return quat_x(amp * s)
    return f
def knee_fn(ph):
    def f(t):
        s = math.sin(w_omega * t + ph)
        return quat_x(0.38 * max(0.0, s))
    return f
def arm_fn(ph):
    def f(t):
        s = math.sin(w_omega * t + ph)
        return quat_x(-0.12 - 0.45 * s)
    return f
def elbow_fn(ph):
    def f(t):
        s = math.sin(w_omega * t + ph)
        return quat_x(-0.35 - 0.28 * max(0.0, s))
    return f
def head_fn(t):
    return quat_mul(quat_y(0.06 * math.sin(w_omega * t * 0.5)), quat_x(0.03 * math.sin(w_omega * t)))

g.chan(aw, K['kaki_kiri'], 'rotation', g.sampler(aw, ltimes, limb(leg_fn(0.0, 0.5)), 4))
g.chan(aw, K['kaki_kanan'], 'rotation', g.sampler(aw, ltimes, limb(leg_fn(math.pi, 0.5)), 4))
g.chan(aw, K['lutut_kiri'], 'rotation', g.sampler(aw, ltimes, limb(knee_fn(0.0)), 4))
g.chan(aw, K['lutut_kanan'], 'rotation', g.sampler(aw, ltimes, limb(knee_fn(math.pi)), 4))
g.chan(aw, K['lengan_kiri'], 'rotation', g.sampler(aw, ltimes, limb(arm_fn(math.pi)), 4))
g.chan(aw, K['lengan_kanan'], 'rotation', g.sampler(aw, ltimes, limb(arm_fn(0.0)), 4))
g.chan(aw, K['siku_kiri'], 'rotation', g.sampler(aw, ltimes, limb(elbow_fn(math.pi)), 4))
g.chan(aw, K['siku_kanan'], 'rotation', g.sampler(aw, ltimes, limb(elbow_fn(0.0)), 4))
g.chan(aw, K['kepala'], 'rotation', g.sampler(aw, ltimes, limb(head_fn), 4))

# ---------- anim 1: Diam (Kita berdiri santai di mejanya, 4.4 dtk) ----------
T_IDLE = 4.4
ai = g.anim('Diam')
NF2 = 23
t2 = [T_IDLE * i / (NF2 - 1) for i in range(NF2)]
kpos, krot = [], []
for t in t2:
    kpos += [KX, 0.012 * math.sin(TAU * t / 2.2), KZ + 0.75]
    krot += quat_y(math.pi)
g.chan(ai, kita_root, 'translation', g.sampler(ai, t2, kpos, 3))
g.chan(ai, kita_root, 'rotation', g.sampler(ai, t2, krot, 4))
arm_i_vals = []
for t in t2:
    arm_i_vals += quat_x(-0.1 + 0.03 * math.sin(TAU * t / 2.2))
g.chan(ai, K['lengan_kiri'], 'rotation', g.sampler(ai, t2, arm_i_vals, 4))
g.chan(ai, K['lengan_kanan'], 'rotation', g.sampler(ai, t2, arm_i_vals, 4))
head_i = []
for t in t2:
    head_i += quat_mul(quat_y(0.1 * math.sin(TAU * t / 4.4)), quat_x(0.05 * math.sin(TAU * t / 2.2)))
g.chan(ai, K['kepala'], 'rotation', g.sampler(ai, t2, head_i, 4))

# ---------- anim 2: Ketik (semua rekan, 2.4 dtk, 3 varian sampler) ----------
T_TYPE = 2.4
at = g.anim('Ketik')
NT = 25
tt = [T_TYPE * i / (NT - 1) for i in range(NT)]

def elbow_anim(base, amp, period, ph):
    vals = []
    for t in tt:
        vals += quat_x(base + amp * math.sin(TAU * t / period + ph))
    return vals

def head_anim(nod_amp, period, ph):
    vals = []
    for t in tt:
        vals += quat_mul(quat_y(0.08 * math.sin(TAU * t / (period * 2) + ph * 0.7)),
                         quat_x(nod_amp * math.sin(TAU * t / period + ph)))
    return vals

VARIANTS = []
for (eb, ea, ep, hp) in [(-0.75, 0.16, 0.6, 0.0), (-0.8, 0.12, 0.8, 1.1), (-0.7, 0.2, 0.7, 2.2)]:
    s_l = g.sampler(at, tt, elbow_anim(eb, ea, ep, 0.0), 4)
    s_r = g.sampler(at, tt, elbow_anim(eb, ea, ep, math.pi), 4)
    s_h = g.sampler(at, tt, head_anim(0.06, ep, hp), 4)
    VARIANTS.append((s_l, s_r, s_h))

for i, (sk, skr, kp) in enumerate(REKAN):
    sl, sr, sh = VARIANTS[i % 3]
    g.chan(at, sk, 'rotation', sl)
    g.chan(at, skr, 'rotation', sr)
    g.chan(at, kp, 'rotation', sh)

# =====================================================================
g.save('/home/z/my-project/app/src/main/assets/office/office_scene.glb')
