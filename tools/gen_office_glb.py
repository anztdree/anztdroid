#!/usr/bin/env python3
"""Generate office_scene.glb — KANTOR 3D ELEGAN, SATU-SATUNYA KARYAWAN: "Kita".

Umpan Pak: 'DI BAGIAN CHAT AJA CUMA AGENT 1!! ANDA NGAPAIN MALAH BIKIN BANYAK
KARYAWAN!!' + 'DI SURUH FULL HD YG JELAS!! BUKAN MALAH 3D PIXEL!!'

Perubahan P76:
  - HANYA 1 karakter (Kita) — sesuai kenyataan: di chat hanya ada 1 agen.
    Delapan rekan karyawan + animasi Ketik DIHAPUS TOTAL.
  - Bukan lagi voxel kotak-kotak: geometri MULUS — silinder (kaki, batang,
    kabel, gelas) dan bola (kepala, rambut, mata, sendi, glob lampu, dedaunan)
    dengan normal halus, supaya siluet lembut dan cahaya berlaku elegan.
  - Interior tetap eksekutif mewah: lantai marmer + permadani hijau bersalu
    emas, jendela tinggi berkusen kuningan + siluet kota + tirai krem,
    wainscoting walnut + garis emas, 3 lampu gantung bola, cove emas plafon,
    rak buku walnut berisi buku + LED hangat, meja eksekutif berkaki kayu,
    kursi eksekutif kulit, 2 kursi tamu, tanaman besar berepot kuningan,
    sudut kopi, lukisan abstrak, papan tulis, jam dinding, pintu walnut.

Material dipertahankan namanya agar aplikasi bisa mewarnai runtime:
  wall_mat, floor_mat, desk_mat, skin_mat, hair_mat, shirt_mat, pants_mat,
  screen_mat, light_panel_mat, window_mat  (dikendalikan OfficeStyle)
  + material dekoratif statis (brass, wood, rug, plant, city, dst).

Animasi (indeks WAJIB sama dengan OfficeScene3D.kt):
  0 "Jalan" (11.6 s) — Kita berjalan mengelilingi kantor saat diberi tugas.
  1 "Diam"  (4.4 s)  — berdiri rileks di samping meja, bernapas, melirik.

Validasi: header GLB, chunk sizes, accessor min/max, target animasi, jumlah
vertex per primitive < 65536 (ushort index).
"""
import json
import math
import os
import struct

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "app", "src", "main", "assets", "office", "office_scene.glb")


# ---------------------------------------------------------------- geometry
def box_geometry(size, center):
    """Axis-aligned box -> (positions, normals, indices), normal per sisi (flat)."""
    hx, hy, hz = size[0] / 2.0, size[1] / 2.0, size[2] / 2.0
    cx, cy, cz = center
    faces = [
        ((1, 0, 0), [(hx, -hy, -hz), (hx, -hy, hz), (hx, hy, hz), (hx, hy, -hz)]),
        ((-1, 0, 0), [(-hx, -hy, hz), (-hx, -hy, -hz), (-hx, hy, -hz), (-hx, hy, hz)]),
        ((0, 1, 0), [(-hx, hy, -hz), (hx, hy, -hz), (hx, hy, hz), (-hx, hy, hz)]),
        ((0, -1, 0), [(-hx, -hy, hz), (hx, -hy, hz), (hx, -hy, -hz), (-hx, -hy, -hz)]),
        ((0, 0, 1), [(-hx, -hy, hz), (-hx, hy, hz), (hx, hy, hz), (hx, -hy, hz)]),
        ((0, 0, -1), [(hx, -hy, -hz), (hx, hy, -hz), (-hx, hy, -hz), (-hx, -hy, -hz)]),
    ]
    positions, normals, indices = [], [], []
    for normal, corners in faces:
        base = len(positions)
        for c in corners:
            positions.append([c[0] + cx, c[1] + cy, c[2] + cz])
            normals.append(list(normal))
        # CCW dilihat dari luar (normal wajah = normal dideklarasikan)
        indices.extend([base, base + 2, base + 1, base, base + 3, base + 2])
    return positions, normals, indices


def cylinder_geometry(radius, height, center, segments=24, axis="y", caps=True):
    """Silinder mulus: sisi dengan normal radial (smooth), tutup dengan normal flat."""
    cx, cy, cz = center
    hh = height / 2.0
    positions, normals, indices = [], [], []
    def ring_dir(a):
        if axis == "y":
            return (math.cos(a), 0.0, math.sin(a))
        if axis == "x":
            return (0.0, math.cos(a), math.sin(a))
        return (math.cos(a), math.sin(a), 0.0)

    def point(a, off):
        d = ring_dir(a)
        if axis == "y":
            return (cx + radius * d[0], cy + off, cz + radius * d[2])
        if axis == "x":
            return (cx + off, cy + radius * d[1], cz + radius * d[2])
        return (cx + radius * d[0], cy + radius * d[1], cz + off)

    def axis_center(off):
        if axis == "y":
            return (cx, cy + off, cz)
        if axis == "x":
            return (cx + off, cy, cz)
        return (cx, cy, cz + off)

    # sisi (smooth radial) — winding CCW dari luar (verifikasi manual cross product).
    # arah ring: sumbu y berputar x->z (searah -y), sumbu x/z berputar searah +axis.
    for i in range(segments):
        a0 = 2.0 * math.pi * i / segments
        a1 = 2.0 * math.pi * (i + 1) / segments
        base = len(positions)
        for ang, off in ((a0, -hh), (a1, -hh), (a1, hh), (a0, hh)):
            positions.append(list(point(ang, off)))
            normals.append(list(ring_dir(ang)))
        if axis == "y":
            indices.extend([base, base + 2, base + 1, base, base + 3, base + 2])
        else:
            indices.extend([base, base + 1, base + 2, base, base + 2, base + 3])

    # tutup
    if caps:
        cap_dirs = [(-1.0, -hh), (1.0, hh)]
        cap_axis = {"y": (0, 1, 0), "x": (0, 0, 1), "z": (0, 1, 0)}[axis]
        for sign, off in cap_dirs:
            n = [cap_axis[0] * sign, cap_axis[1] * sign, cap_axis[2] * sign]
            if axis == "y":
                n = [0.0, float(sign), 0.0]
            elif axis == "x":
                n = [float(sign), 0.0, 0.0]
            else:
                n = [0.0, 0.0, float(sign)]
            base = len(positions)
            positions.append(list(axis_center(off)))
            normals.append(n)
            for i in range(segments):
                a = 2.0 * math.pi * i / segments
                positions.append(list(point(a, off)))
                normals.append(n)
            # orientasi fan dideteksi empiris dari normal cap yang dideklarasikan
            def cross(o, a, b):
                return ((a[1]-o[1])*(b[2]-o[2]) - (a[2]-o[2])*(b[1]-o[1]),
                        (a[2]-o[2])*(b[0]-o[0]) - (a[0]-o[0])*(b[2]-o[2]),
                        (a[0]-o[0])*(b[1]-o[1]) - (a[1]-o[1])*(b[0]-o[0]))
            cvec = cross(axis_center(off), point(0.0, off), point(2*math.pi/segments, off))
            ccw = sum(a*b for a, b in zip(cvec, n)) >= 0
            for i in range(segments):
                i0 = base + 1 + i
                i1 = base + 1 + ((i + 1) % segments)
                if ccw:
                    indices.extend([base, i0, i1])
                else:
                    indices.extend([base, i1, i0])
    return positions, normals, indices


def sphere_geometry(radius, center, segments=20, rings=14, phi_max=math.pi, squash=1.0):
    """Bola mulus (bisa setengah bola utk rambut/glob lampu) — normal = arah radial."""
    cx, cy, cz = center
    positions, normals, indices = [], [], []
    for r in range(rings + 1):
        phi = phi_max * r / rings
        y = math.cos(phi) * radius * squash
        rr = math.sin(phi) * radius
        for s in range(segments + 1):
            th = 2.0 * math.pi * s / segments
            nx, ny, nz = math.sin(phi) * math.cos(th), math.cos(phi), math.sin(phi) * math.sin(th)
            positions.append([cx + rr * math.cos(th), cy + y, cz + rr * math.sin(th)])
            normals.append([nx, ny / max(squash, 1e-4), nz])
    for r in range(rings):
        for s in range(segments):
            i0 = r * (segments + 1) + s
            i1 = i0 + 1
            i2 = i0 + (segments + 1)
            i3 = i2 + 1
            indices.extend([i0, i1, i2, i1, i3, i2])
    return positions, normals, indices


class MeshBuilder:
    """Kumpulkan geometri per material (satu primitive glTF per material)."""

    def __init__(self):
        self.groups = {}  # material -> (positions, normals, indices)

    def _merge(self, mat, positions, normals, indices):
        pos, nor, idx = self.groups.setdefault(mat, ([], [], []))
        base = len(pos)
        pos.extend(positions)
        nor.extend(normals)
        idx.extend(i + base for i in indices)

    def add_box(self, mat, size, center):
        self._merge(mat, *box_geometry(size, center))

    def add_cyl(self, mat, radius, height, center, segments=24, axis="y", caps=True):
        self._merge(mat, *cylinder_geometry(radius, height, center, segments, axis, caps))

    def add_sph(self, mat, radius, center, segments=20, rings=14, phi_max=math.pi, squash=1.0):
        self._merge(mat, *sphere_geometry(radius, center, segments, rings, phi_max, squash))


# ---------------------------------------------------------------- glTF assembly
class Gltf:
    def __init__(self):
        self.buffers_bin = bytearray()
        self.buffer_views = []
        self.accessors = []
        self.materials = []
        self.meshes = []
        self.nodes = []
        self.animations = []
        self.mat_index = {}
        self.node_index = {}

    def material(self, name, color, roughness=0.8, metallic=0.0, emissive=None):
        if name in self.mat_index:
            return self.mat_index[name]
        m = {
            "name": name,
            "pbrMetallicRoughness": {
                "baseColorFactor": [color[0], color[1], color[2], 1.0],
                "roughnessFactor": roughness,
                "metallicFactor": metallic,
            },
            "doubleSided": True,
        }
        if emissive:
            m["emissiveFactor"] = list(emissive)
        self.materials.append(m)
        self.mat_index[name] = len(self.materials) - 1
        return self.mat_index[name]

    def _view(self, data, alignment=4):
        offset = (len(self.buffers_bin) + alignment - 1) // alignment * alignment
        self.buffers_bin.extend(b"\x00" * (offset - len(self.buffers_bin)))
        self.buffers_bin.extend(data)
        return offset, len(data)

    def _accessor(self, comp, count, typ, data, alignment=4):
        offset, length = self._view(bytes(data), alignment)
        self.buffer_views.append({"byteOffset": offset, "byteLength": length})
        self.accessors.append({"bufferView": len(self.buffer_views) - 1, "byteOffset": 0,
                               "componentType": comp, "count": count, "type": typ})
        return len(self.accessors) - 1

    def mesh_from_groups(self, groups):
        primitives = []
        for mat_name, (positions, normals, indices) in groups.items():
            assert len(positions) < 65536, f"primitive terlalu besar utk index ushort: {mat_name}"
            assert len(indices) % 3 == 0, f"index bukan kelipatan 3: {mat_name}"
            pos_flat = [v for p in positions for v in p]
            nor_flat = [v for p in normals for v in p]
            idx_data = struct.pack("<%dH" % len(indices), *indices)
            pos_data = struct.pack("<%df" % len(pos_flat), *pos_flat)
            nor_data = struct.pack("<%df" % len(nor_flat), *nor_flat)
            pos_acc = self._accessor(5126, len(positions), "VEC3", pos_data)
            xs = [p[0] for p in positions]; ys = [p[1] for p in positions]; zs = [p[2] for p in positions]
            self.accessors[pos_acc]["min"] = [min(xs), min(ys), min(zs)]
            self.accessors[pos_acc]["max"] = [max(xs), max(ys), max(zs)]
            nor_acc = self._accessor(5126, len(normals), "VEC3", nor_data)
            idx_acc = self._accessor(5123, len(indices), "SCALAR", idx_data, alignment=2)
            primitives.append({"attributes": {"POSITION": pos_acc, "NORMAL": nor_acc},
                               "indices": idx_acc, "material": self.mat_index[mat_name]})
        self.meshes.append({"primitives": primitives})
        return len(self.meshes) - 1

    def node(self, name, mesh=None, translation=None, children=None):
        n = {"name": name}
        if mesh is not None:
            n["mesh"] = mesh
        if translation is not None:
            n["translation"] = list(translation)
        if children:
            n["children"] = list(children)
        self.nodes.append(n)
        self.node_index[name] = len(self.nodes) - 1
        return len(self.nodes) - 1

    def animation(self, name, keys, channels):
        samplers, ch = [], []
        for target_name, path, values in channels:
            if path == "rotation":
                flat = [v for q in values for v in q]
                out_acc = self._accessor(5126, len(values), "VEC4", struct.pack("<%df" % len(flat), *flat))
            else:
                flat = [v for s in values for v in s]
                out_acc = self._accessor(5126, len(values), "VEC3", struct.pack("<%df" % len(flat), *flat))
            in_acc = self._accessor(5126, len(keys), "SCALAR", struct.pack("<%df" % len(keys), *keys))
            samplers.append({"input": in_acc, "output": out_acc, "interpolation": "LINEAR"})
            ch.append({"sampler": len(samplers) - 1,
                       "target": {"node": self.node_index[target_name], "path": path}})
        self.animations.append({"name": name, "samplers": samplers, "channels": ch})


def quat_x(a):
    """Kuaternion rotasi sumbu X sebesar a radian."""
    return [math.sin(a / 2.0), 0.0, 0.0, math.cos(a / 2.0)]


def quat_y(a):
    """Kuaternion rotasi sumbu Y sebesar a radian."""
    return [0.0, math.sin(a / 2.0), 0.0, math.cos(a / 2.0)]


def unwrap(angles):
    """Buat urutan sudut kontinu (tanpa lompatan ±pi) supaya interpolasi LINEAR aman."""
    out = []
    prev = None
    for a in angles:
        if prev is None:
            out.append(a)
        else:
            d = (a - prev + math.pi) % (2.0 * math.pi) - math.pi
            out.append(prev + d)
        prev = out[-1]
    return out


def main():
    g = Gltf()

    # ---- materials (wall/floor/desk/skin/hair/shirt/pants/screen/light_panel/window
    #      akan diganti warna runtime oleh OfficeStyle; sisanya dekorasi statis)
    g.material("wall_mat", (0.88, 0.85, 0.78), roughness=0.92)
    g.material("floor_mat", (0.62, 0.60, 0.56), roughness=0.32, metallic=0.05)   # marmer
    g.material("desk_mat", (0.32, 0.21, 0.12), roughness=0.42)
    g.material("wood_mat", (0.26, 0.165, 0.095), roughness=0.52)                 # walnut
    g.material("brass_mat", (0.72, 0.55, 0.25), roughness=0.30, metallic=0.85)
    g.material("gold_trim_mat", (0.85, 0.66, 0.32), roughness=0.24, metallic=0.90)
    g.material("rug_mat", (0.115, 0.235, 0.185), roughness=0.95)                 # hijau tua
    g.material("rug2_mat", (0.72, 0.58, 0.30), roughness=0.90)                   # salur emas
    g.material("window_mat", (0.60, 0.75, 0.90), roughness=0.10, metallic=0.2, emissive=(0.55, 0.75, 0.92))
    g.material("curtain_mat", (0.92, 0.87, 0.78), roughness=0.85)
    g.material("city_mat", (0.10, 0.13, 0.20), roughness=0.90)
    g.material("city_lit_mat", (0.30, 0.24, 0.16), roughness=0.9, emissive=(1.0, 0.72, 0.38))
    g.material("light_panel_mat", (0.9, 0.9, 0.9), roughness=0.5, emissive=(1.0, 0.93, 0.80))
    g.material("bulb_mat", (0.95, 0.85, 0.70), roughness=0.5, emissive=(1.0, 0.72, 0.38))
    g.material("shade_mat", (0.95, 0.93, 0.88), roughness=0.40)
    g.material("screen_mat", (0.05, 0.07, 0.10), roughness=0.35, emissive=(0.25, 0.78, 0.91))
    g.material("metal_mat", (0.35, 0.38, 0.42), roughness=0.35, metallic=0.70)
    g.material("kb_mat", (0.13, 0.15, 0.19), roughness=0.60)
    g.material("mug_mat", (0.78, 0.30, 0.24), roughness=0.50)
    g.material("tray_mat", (0.65, 0.50, 0.24), roughness=0.35, metallic=0.60)
    g.material("chair_mat", (0.16, 0.12, 0.09), roughness=0.62)                  # kulit
    g.material("skin_mat", (0.93, 0.72, 0.58), roughness=0.70)
    g.material("hair_mat", (0.13, 0.10, 0.08), roughness=0.55)
    g.material("shirt_mat", (0.28, 0.62, 0.42), roughness=0.82)
    g.material("pants_mat", (0.16, 0.19, 0.30), roughness=0.82)
    g.material("ink_mat", (0.06, 0.06, 0.07), roughness=0.70)
    g.material("plant_mat", (0.20, 0.45, 0.24), roughness=0.85)
    g.material("plant2_mat", (0.27, 0.53, 0.28), roughness=0.85)
    g.material("pot_mat", (0.65, 0.48, 0.22), roughness=0.40, metallic=0.60)
    g.material("soil_mat", (0.20, 0.14, 0.10), roughness=0.95)
    g.material("book_a_mat", (0.55, 0.24, 0.18), roughness=0.80)
    g.material("book_b_mat", (0.20, 0.36, 0.33), roughness=0.80)
    g.material("book_c_mat", (0.76, 0.60, 0.28), roughness=0.80)
    g.material("paper_mat", (0.93, 0.91, 0.86), roughness=0.90)
    g.material("whiteboard_mat", (0.95, 0.95, 0.93), roughness=0.40)
    g.material("accent_mat", (0.24, 0.60, 0.38), roughness=0.60)

    def add_static(name, groups):
        mesh = g.mesh_from_groups(groups)
        return g.node(name, mesh=mesh)

    # ============================== LANTAI + PERMADANI ==============================
    floor = MeshBuilder()
    floor.add_box("floor_mat", (8.4, 0.08, 7.2), (0, -0.04, 0))                  # marmer
    floor.add_box("gold_trim_mat", (3.95, 0.006, 0.05), (0, 0.004, -0.50))       # garis kuningan
    floor.add_box("gold_trim_mat", (3.95, 0.006, 0.05), (0, 0.004, -3.58))
    add_static("LantaiMarmer", floor.groups)

    rug = MeshBuilder()
    rug.add_box("rug_mat", (3.6, 0.02, 2.9), (0, 0.012, -2.05))
    rug.add_box("rug2_mat", (3.72, 0.022, 0.12), (0, 0.013, -0.56))              # tepi emas
    rug.add_box("rug2_mat", (3.72, 0.022, 0.12), (0, 0.013, -3.54))
    rug.add_box("rug2_mat", (0.12, 0.022, 2.86), (-1.80, 0.013, -2.05))
    rug.add_box("rug2_mat", (0.12, 0.022, 2.86), (1.80, 0.013, -2.05))
    rug.add_box("rug2_mat", (3.0, 0.02, 0.04), (0, 0.014, -1.05))                # salur dalam
    rug.add_box("rug2_mat", (3.0, 0.02, 0.04), (0, 0.014, -3.05))
    add_static("Karpet", rug.groups)

    # ============================== DINDING + JENDELA ==============================
    # Dinding belakang (z=-3.66) dengan 3 jendela tinggi (pusat x=-2.35, 0, 2.35)
    wallb = MeshBuilder()
    wallb.add_box("wall_mat", (8.4, 0.85, 0.12), (0, 0.425, -3.66))              # bawah jendela
    wallb.add_box("wall_mat", (8.4, 0.50, 0.12), (0, 2.95, -3.66))               # atas jendela
    wallb.add_box("wall_mat", (0.90, 1.95, 0.12), (-3.75, 1.725, -3.66))         # pilar kiri
    wallb.add_box("wall_mat", (0.45, 1.95, 0.12), (-1.175, 1.725, -3.66))        # pilar antar
    wallb.add_box("wall_mat", (0.45, 1.95, 0.12), (1.175, 1.725, -3.66))
    wallb.add_box("wall_mat", (0.90, 1.95, 0.12), (3.75, 1.725, -3.66))          # pilar kanan
    wallb.add_box("wood_mat", (8.4, 0.62, 0.04), (0, 0.31, -3.575))              # wainscot walnut
    wallb.add_box("gold_trim_mat", (8.4, 0.03, 0.05), (0, 0.635, -3.575))        # rel emas
    add_static("DindingBelakang", wallb.groups)

    win = MeshBuilder()
    for cx in (-2.35, 0.0, 2.35):
        win.add_box("window_mat", (1.80, 1.90, 0.04), (cx, 1.72, -3.63))         # kaca
        win.add_box("brass_mat", (0.06, 1.98, 0.07), (cx - 0.88, 1.72, -3.62))   # kusen tegak
        win.add_box("brass_mat", (0.06, 1.98, 0.07), (cx + 0.88, 1.72, -3.62))
        win.add_box("brass_mat", (1.84, 0.06, 0.07), (cx, 0.77, -3.62))          # kusen datar
        win.add_box("brass_mat", (1.84, 0.06, 0.07), (cx, 1.72, -3.62))
        win.add_box("brass_mat", (1.84, 0.06, 0.07), (cx, 2.67, -3.62))
        win.add_box("brass_mat", (0.04, 1.90, 0.05), (cx, 1.72, -3.62))          # palang tengah
    add_static("Jendela", win.groups)

    # siluet kota di balik kaca (di luar ruangan) + jendela gedung menyala
    city = MeshBuilder()
    skyline = [(-3.6, 2.2), (-2.7, 1.5), (-1.9, 2.6), (-1.0, 1.2), (-0.1, 2.1),
               (0.8, 1.5), (1.7, 2.5), (2.6, 1.3), (3.4, 2.3)]
    for bx, bh in skyline:
        city.add_box("city_mat", (0.62, bh, 0.30), (bx, bh / 2.0 - 0.25, -3.98))
    dot = 0
    for bx, bh in skyline:
        for row in range(int(bh / 0.35)):
            for col in range(3):
                if (dot + row * 3 + col) % 7 < 3:
                    city.add_box("city_lit_mat", (0.10, 0.06, 0.02),
                                 (bx - 0.18 + col * 0.18, -0.10 + row * 0.32, -3.81))
        dot += 1
    add_static("Kota", city.groups)

    cur = MeshBuilder()
    for px in (-3.62, -1.52, 1.52, 3.62):
        cur.add_box("curtain_mat", (0.52, 2.16, 0.08), (px, 1.79, -3.50))        # kain tirai
        for i in range(3):                                                       # lipatan kain
            cur.add_box("curtain_mat", (0.10, 2.16, 0.10), (px - 0.14 + i * 0.14, 1.79, -3.47))
    cur.add_cyl("brass_mat", 0.028, 8.30, (0, 2.90, -3.48), segments=16, axis="x")  # batang
    cur.add_sph("brass_mat", 0.05, (-4.16, 2.90, -3.48), segments=12, rings=8)       # ujung batang
    cur.add_sph("brass_mat", 0.05, (4.16, 2.90, -3.48), segments=12, rings=8)
    add_static("Tirai", cur.groups)

    # dinding kiri/kanan/depan + wainscot walnut + rel emas
    walll = MeshBuilder()
    walll.add_box("wall_mat", (0.12, 3.2, 7.2), (-4.26, 1.6, 0))
    walll.add_box("wood_mat", (0.04, 0.62, 7.2), (-4.18, 0.31, 0))
    walll.add_box("gold_trim_mat", (0.03, 0.03, 7.2), (-4.18, 0.635, 0))
    walll.add_box("gold_trim_mat", (0.03, 0.03, 7.2), (-4.18, 2.50, 0))
    add_static("DindingKiri", walll.groups)

    wallr = MeshBuilder()
    wallr.add_box("wall_mat", (0.12, 3.2, 7.2), (4.26, 1.6, 0))
    wallr.add_box("wood_mat", (0.04, 0.62, 7.2), (4.18, 0.31, 0))
    wallr.add_box("gold_trim_mat", (0.03, 0.03, 7.2), (4.18, 0.635, 0))
    wallr.add_box("gold_trim_mat", (0.03, 0.03, 7.2), (4.18, 2.50, 0))
    add_static("DindingKanan", wallr.groups)

    wallf = MeshBuilder()
    wallf.add_box("wall_mat", (8.4, 3.2, 0.12), (0, 1.6, 3.66))
    wallf.add_box("wood_mat", (8.4, 0.62, 0.04), (0, 0.31, 3.58))
    wallf.add_box("gold_trim_mat", (8.4, 0.03, 0.05), (0, 0.635, 3.58))
    wallf.add_box("gold_trim_mat", (8.4, 0.03, 0.05), (0, 2.50, 3.58))
    add_static("DindingDepan", wallf.groups)

    # ============================== PLAFON + COVE + LAMPU ==============================
    ceil = MeshBuilder()
    ceil.add_box("wall_mat", (8.4, 0.08, 7.2), (0, 3.24, 0))
    ceil.add_box("gold_trim_mat", (8.0, 0.05, 0.06), (0, 3.10, -3.40))           # cove emas
    ceil.add_box("gold_trim_mat", (8.0, 0.05, 0.06), (0, 3.10, 3.40))
    ceil.add_box("gold_trim_mat", (0.06, 0.05, 6.8), (-4.0, 3.10, 0))
    ceil.add_box("gold_trim_mat", (0.06, 0.05, 6.8), (4.0, 3.10, 0))
    ceil.add_box("bulb_mat", (8.1, 0.02, 0.10), (0, 3.14, -3.55))                # pita cove hangat
    ceil.add_box("bulb_mat", (8.1, 0.02, 0.10), (0, 3.14, 3.55))
    ceil.add_box("bulb_mat", (0.10, 0.02, 6.9), (-4.10, 3.14, 0))
    ceil.add_box("bulb_mat", (0.10, 0.02, 6.9), (4.10, 3.14, 0))
    ceil.add_box("light_panel_mat", (0.95, 0.025, 0.95), (-1.35, 3.19, -1.9))    # panel lampu
    ceil.add_box("light_panel_mat", (0.95, 0.025, 0.95), (1.35, 3.19, -1.9))
    add_static("Plafon", ceil.groups)

    lamp = MeshBuilder()
    for lx in (-1.6, 0.0, 1.6):
        lamp.add_cyl("metal_mat", 0.012, 0.82, (lx, 2.83, -0.4), segments=10)    # kabel
        lamp.add_sph("brass_mat", 0.05, (lx, 2.44, -0.4), segments=12, rings=8)  # tutup atas
        lamp.add_sph("shade_mat", 0.185, (lx, 2.30, -0.4), segments=24, rings=12, phi_max=0.75 * math.pi)
        lamp.add_sph("bulb_mat", 0.105, (lx, 2.29, -0.4), segments=16, rings=10, phi_max=0.62 * math.pi)
        lamp.add_box("gold_trim_mat", (0.16, 0.02, 0.16), (lx, 2.24, -0.4))      # alas bola
    add_static("LampuGantung", lamp.groups)

    # ============================== MEJA EKSEKUTIF + PERANGKAT ==============================
    desk = MeshBuilder()
    desk.add_box("desk_mat", (2.15, 0.06, 0.95), (0, 0.755, -2.30))              # bidang atas
    desk.add_box("gold_trim_mat", (2.15, 0.025, 0.04), (0, 0.742, -1.84))        # tepi kuningan
    desk.add_box("gold_trim_mat", (2.15, 0.025, 0.04), (0, 0.742, -2.76))
    desk.add_box("wood_mat", (0.52, 0.62, 0.82), (-0.78, 0.395, -2.33))          # kaki kiri
    desk.add_box("wood_mat", (0.52, 0.62, 0.82), (0.78, 0.395, -2.33))           # kaki kanan
    desk.add_box("desk_mat", (1.10, 0.50, 0.04), (0, 0.44, -2.70))               # panel penutup
    desk.add_box("brass_mat", (0.56, 0.04, 0.86), (-0.78, 0.06, -2.33))          # kaki kuningan
    desk.add_box("brass_mat", (0.56, 0.04, 0.86), (0.78, 0.06, -2.33))
    add_static("MejaEksekutif", desk.groups)

    mon = MeshBuilder()
    mon.add_cyl("metal_mat", 0.09, 0.025, (0, 0.795, -2.62), segments=20)
    mon.add_box("metal_mat", (0.05, 0.26, 0.05), (0, 0.92, -2.62))
    mon.add_box("metal_mat", (0.66, 0.40, 0.035), (0, 1.17, -2.60))
    add_static("Monitor", mon.groups)

    scr = MeshBuilder()
    scr.add_box("screen_mat", (0.60, 0.345, 0.012), (0, 1.17, -2.578))
    add_static("Layar", scr.groups)

    tool = MeshBuilder()
    tool.add_box("kb_mat", (0.46, 0.022, 0.15), (0, 0.795, -1.98))               # papan ketik
    tool.add_box("metal_mat", (0.07, 0.03, 0.11), (0.36, 0.797, -1.97))          # tetikus
    tool.add_cyl("mug_mat", 0.045, 0.10, (-0.42, 0.845, -2.12), segments=16)     # gelas kopi
    tool.add_cyl("ink_mat", 0.038, 0.012, (-0.42, 0.895, -2.12), segments=16)    # kopinya
    tool.add_box("paper_mat", (0.32, 0.018, 0.24), (0.62, 0.785, -2.45))         # kertas
    tool.add_box("paper_mat", (0.28, 0.018, 0.20), (0.62, 0.803, -2.45))
    tool.add_box("tray_mat", (0.30, 0.02, 0.20), (-0.80, 0.788, -2.50))          # nampan
    add_static("PeralatanMeja", tool.groups)

    # ---- kursi eksekutif (kulit) menghadap meja/jendela
    chair = MeshBuilder()
    chair.add_box("chair_mat", (0.52, 0.09, 0.52), (0, 0.52, -1.62))             # dudukan
    chair.add_box("chair_mat", (0.50, 0.58, 0.09), (0, 0.92, -1.38))             # sandaran
    chair.add_cyl("brass_mat", 0.045, 0.50, (0, 1.235, -1.38), segments=14, axis="x")  # rel atas
    chair.add_cyl("metal_mat", 0.032, 0.18, (0, 0.40, -1.62), segments=14)       # tiang
    chair.add_cyl("metal_mat", 0.30, 0.035, (0, 0.06, -1.62), segments=24)       # alas bundar
    for i in range(5):
        a = 2.0 * math.pi * i / 5.0
        chair.add_sph("ink_mat", 0.045, (0.26 * math.cos(a), 0.045, -1.62 + 0.26 * math.sin(a)),
                      segments=10, rings=8)
    add_static("KursiEksekutif", chair.groups)

    # ---- 2 kursi tamu walnut berlapis
    guests = MeshBuilder()
    for gx in (-0.72, 0.72):
        guests.add_box("wood_mat", (0.46, 0.06, 0.46), (gx, 0.44, -1.05))
        guests.add_box("chair_mat", (0.44, 0.045, 0.44), (gx, 0.49, -1.05))
        guests.add_box("wood_mat", (0.44, 0.52, 0.05), (gx, 0.75, -0.82))
        guests.add_cyl("brass_mat", 0.03, 0.44, (gx, 1.02, -0.82), segments=12, axis="x")
        for dx in (-0.19, 0.19):
            for dz in (-0.19, 0.19):
                guests.add_cyl("wood_mat", 0.024, 0.42, (gx + dx, 0.21, -1.05 + dz), segments=10)
    add_static("KursiTamu", guests.groups)

    # ============================== RAK BUKU WALNUT (dinding kiri) ==============================
    shelf = MeshBuilder()
    shelf.add_box("wood_mat", (0.06, 2.70, 3.00), (-4.15, 1.35, 0.20))           # punggung
    shelf.add_box("wood_mat", (0.34, 2.70, 0.06), (-4.03, 1.35, -1.30))          # sisi
    shelf.add_box("wood_mat", (0.34, 2.70, 0.06), (-4.03, 1.35, 1.70))
    shelf.add_box("wood_mat", (0.34, 0.06, 3.06), (-4.03, 2.72, 0.20))           # mahkota
    shelf.add_box("gold_trim_mat", (0.06, 0.03, 3.00), (-3.86, 2.75, 0.20))      # lis emas
    shelf_y = [0.10, 0.70, 1.30, 1.90]
    for sy in shelf_y:
        shelf.add_box("wood_mat", (0.34, 0.045, 3.00), (-4.03, sy, 0.20))        # papan
        shelf.add_box("gold_trim_mat", (0.05, 0.02, 2.96), (-3.87, sy - 0.032, 0.20))
        shelf.add_box("bulb_mat", (0.02, 0.015, 2.90), (-3.88, sy - 0.052, 0.20))  # LED hangat
    # deretan buku tiga warna + jeda kertas
    mats_cycle = ["book_a_mat", "book_b_mat", "book_c_mat"]
    bi = 0
    for si, sy in enumerate(shelf_y[:3]):
        z = -1.14
        while z < 1.58:
            w = 0.055 + 0.02 * ((bi * 37) % 3) / 2.0
            h = 0.30 + 0.06 * ((bi * 53) % 4) / 3.0
            lean = (bi % 11) == 0
            if lean:
                z += 0.10                                                        # jeda kecil
            else:
                m = mats_cycle[bi % 3] if bi % 9 != 4 else "paper_mat"
                shelf.add_box(m, (0.20, h, w), (-3.99, sy + 0.025 + h / 2.0, z + w / 2.0))
                z += w + 0.012
            bi += 1
    # kotak penyimpanan di papan terbawah
    shelf.add_box("wood_mat", (0.26, 0.24, 0.44), (-3.99, 0.245, -0.85))
    shelf.add_box("gold_trim_mat", (0.28, 0.05, 0.46), (-3.99, 0.385, -0.85))
    shelf.add_box("wood_mat", (0.26, 0.24, 0.44), (-3.99, 0.245, 0.45))
    add_static("RakBuku", shelf.groups)

    # ============================== TANAMAN BESAR + MEJA SAMPING ==============================
    plant = MeshBuilder()
    plant.add_cyl("pot_mat", 0.28, 0.44, (3.45, 0.22, -2.75), segments=24)
    plant.add_cyl("gold_trim_mat", 0.30, 0.05, (3.45, 0.445, -2.75), segments=24)   # bibir pot
    plant.add_cyl("soil_mat", 0.26, 0.03, (3.45, 0.46, -2.75), segments=24)
    plant.add_cyl("wood_mat", 0.035, 0.85, (3.45, 0.90, -2.75), segments=10)        # batang
    plant.add_sph("plant_mat", 0.30, (3.45, 1.52, -2.75), segments=18, rings=12)
    plant.add_sph("plant2_mat", 0.24, (3.18, 1.74, -2.86), segments=16, rings=10)
    plant.add_sph("plant2_mat", 0.24, (3.72, 1.68, -2.60), segments=16, rings=10)
    plant.add_sph("plant_mat", 0.20, (3.45, 1.94, -2.80), segments=16, rings=10)
    plant.add_sph("plant2_mat", 0.17, (3.28, 1.86, -2.52), segments=14, rings=9)
    add_static("TanamanBesar", plant.groups)

    side = MeshBuilder()
    side.add_cyl("wood_mat", 0.30, 0.03, (-3.50, 0.62, -2.90), segments=22)         # meja bundar
    side.add_cyl("brass_mat", 0.028, 0.58, (-3.50, 0.31, -2.90), segments=10)       # tiang
    side.add_cyl("brass_mat", 0.18, 0.025, (-3.50, 0.03, -2.90), segments=18)       # alas
    side.add_cyl("pot_mat", 0.09, 0.16, (-3.55, 0.715, -2.92), segments=14)         # tanaman kecil
    side.add_sph("plant_mat", 0.11, (-3.55, 0.86, -2.92), segments=12, rings=8)
    side.add_sph("plant2_mat", 0.08, (-3.44, 0.82, -2.84), segments=12, rings=8)
    side.add_cyl("mug_mat", 0.036, 0.065, (-3.38, 0.668, -2.80), segments=12)       # cangkir
    add_static("MejaSamping", side.groups)

    # ============================== SUDUT KOPI (dinding kanan-depan) ==============================
    coffee = MeshBuilder()
    coffee.add_box("wood_mat", (1.05, 0.74, 0.55), (3.45, 0.37, 2.55))              # lemari
    coffee.add_box("desk_mat", (1.15, 0.045, 0.62), (3.45, 0.762, 2.55))            # bidang atas
    coffee.add_box("gold_trim_mat", (1.17, 0.02, 0.03), (3.45, 0.745, 2.86))
    coffee.add_box("brass_mat", (0.90, 0.05, 0.02), (3.45, 0.10, 2.83))             # kaki
    coffee.add_box("gold_trim_mat", (0.02, 0.60, 0.02), (2.96, 0.40, 2.83))         # lis vertikal
    coffee.add_box("gold_trim_mat", (0.02, 0.60, 0.02), (3.94, 0.40, 2.83))
    coffee.add_box("metal_mat", (0.24, 0.32, 0.22), (3.30, 0.945, 2.62))            # mesin kopi
    coffee.add_box("ink_mat", (0.20, 0.03, 0.16), (3.30, 0.775, 2.62))              # celah cangkir
    coffee.add_cyl("metal_mat", 0.075, 0.16, (3.62, 0.845, 2.40), segments=14)      # teko
    coffee.add_cyl("mug_mat", 0.036, 0.065, (3.55, 0.818, 2.52), segments=12)       # cangkir 1
    coffee.add_cyl("mug_mat", 0.036, 0.065, (3.70, 0.818, 2.62), segments=12)       # cangkir 2
    coffee.add_box("tray_mat", (0.30, 0.015, 0.22), (3.62, 0.783, 2.50))
    add_static("SudutKopi", coffee.groups)

    # ============================== PAPAN TULIS + LUKISAN + JAM + PINTU ==============================
    board = MeshBuilder()
    board.add_box("whiteboard_mat", (0.035, 1.15, 1.75), (4.155, 1.80, -1.50))
    for yy in (1.235, 2.365):
        board.add_box("gold_trim_mat", (0.05, 0.06, 1.85), (4.155, yy, -1.50))      # bingkai
    for zz in (-2.46, -0.54):
        board.add_box("gold_trim_mat", (0.05, 1.25, 0.06), (4.155, 1.80, zz))
    board.add_box("metal_mat", (0.06, 0.03, 1.40), (4.13, 1.19, -1.50))             # talu spidol
    board.add_box("accent_mat", (0.02, 0.025, 0.14), (4.115, 1.212, -1.90))         # spidol hijau
    board.add_box("mug_mat", (0.02, 0.025, 0.14), (4.115, 1.212, -1.20))            # spidol merah
    board.add_box("accent_mat", (0.004, 0.30, 0.025), (4.135, 1.85, -1.90))         # coretan
    board.add_box("accent_mat", (0.004, 0.22, 0.025), (4.135, 1.90, -1.30))
    board.add_box("book_b_mat", (0.004, 0.26, 0.025), (4.135, 1.80, -1.60))
    add_static("PapanTulis", board.groups)

    art = MeshBuilder()
    art.add_box("paper_mat", (0.025, 1.05, 1.45), (4.165, 1.95, 1.30))              # kanvas
    art.add_box("accent_mat", (0.03, 0.42, 0.30), (4.155, 2.10, 1.05))              # blok hijau
    art.add_box("mug_mat", (0.03, 0.34, 0.26), (4.155, 1.80, 1.55))                 # blok merah bata
    art.add_box("book_c_mat", (0.03, 0.26, 0.40), (4.155, 1.95, 0.95))              # blok emas
    for yy in (1.40, 2.50):
        art.add_box("gold_trim_mat", (0.05, 0.05, 1.55), (4.165, yy, 1.30))
    for zz in (0.50, 2.10):
        art.add_box("gold_trim_mat", (0.05, 1.15, 0.05), (4.165, 1.95, zz))
    add_static("LukisanAbstrak", art.groups)

    clock = MeshBuilder()
    clock.add_cyl("gold_trim_mat", 0.28, 0.05, (-1.80, 2.55, 3.585), segments=28, axis="z")
    clock.add_cyl("paper_mat", 0.245, 0.056, (-1.80, 2.55, 3.585), segments=28, axis="z")
    clock.add_box("ink_mat", (0.022, 0.16, 0.012), (-1.80, 2.60, 3.552))            # jarum panjang
    clock.add_box("ink_mat", (0.026, 0.11, 0.012), (-1.77, 2.55, 3.552))            # jarum pendek
    clock.add_sph("brass_mat", 0.028, (-1.80, 2.55, 3.545), segments=10, rings=8)   # poros
    clock.add_sph("brass_mat", 0.05, (-1.80, 2.845, 3.585), segments=10, rings=8)   # bandul atas
    add_static("JamDinding", clock.groups)

    door = MeshBuilder()
    door.add_box("wood_mat", (1.00, 2.15, 0.06), (2.30, 1.075, 3.62))
    for xx in (1.76, 2.84):
        door.add_box("gold_trim_mat", (0.06, 2.25, 0.08), (xx, 1.125, 3.62))        # bingkai
    door.add_box("gold_trim_mat", (1.14, 0.06, 0.08), (2.30, 2.22, 3.62))
    door.add_box("wood_mat", (0.70, 0.55, 0.02), (2.30, 1.55, 3.585))               # panel atas
    door.add_box("wood_mat", (0.70, 0.85, 0.02), (2.30, 0.78, 3.585))               # panel bawah
    door.add_sph("brass_mat", 0.035, (1.93, 1.05, 3.565), segments=12, rings=9)     # pegangan
    add_static("Pintu", door.groups)

    # bingkai kecil di dinding kiri (antara rak dan sudut)
    art2 = MeshBuilder()
    for cz in (-2.55, 2.60):
        art2.add_box("paper_mat", (0.02, 0.62, 0.50), (-4.17, 1.95, cz))
        art2.add_box("accent_mat", (0.025, 0.30, 0.22), (-4.16, 2.02, cz + 0.03))
        art2.add_box("book_b_mat", (0.025, 0.20, 0.18), (-4.16, 1.85, cz - 0.05))
        for yy in (1.62, 2.28):
            art2.add_box("gold_trim_mat", (0.04, 0.04, 0.58), (-4.17, yy, cz))
        for zz in (-0.33, 0.33):
            art2.add_box("gold_trim_mat", (0.04, 0.72, 0.04), (-4.17, 1.95, cz + zz))
    add_static("BingkaiKecil", art2.groups)

    # ============================== KITA — SATU-SATUNYA KARYAWAN ==============================
    # Karakter badan utuh mulus: kepala bola, rambut tudung, sendi bola,
    # lengan+tungkai silinder. Tinggi total +-1.75 m.
    pelvis = MeshBuilder()
    pelvis.add_box("pants_mat", (0.30, 0.16, 0.20), (0, 0.02, 0))                   # panggul
    pelvis.add_box("gold_trim_mat", (0.31, 0.03, 0.21), (0, 0.105, 0))              # ikat pinggang
    pelvis.add_box("pants_mat", (0.145, 0.16, 0.19), (-0.105, -0.055, 0))           # paha celana
    pelvis.add_box("pants_mat", (0.145, 0.16, 0.19), (0.105, -0.055, 0))
    pelvis_mesh = g.mesh_from_groups(pelvis.groups)

    torso = MeshBuilder()
    torso.add_box("shirt_mat", (0.36, 0.36, 0.22), (0, 0.22, 0))                    # dada
    torso.add_box("shirt_mat", (0.30, 0.10, 0.20), (0, 0.44, 0))                    # bahu
    torso.add_sph("shirt_mat", 0.075, (-0.175, 0.42, 0), segments=14, rings=10)     # bahu L
    torso.add_sph("shirt_mat", 0.075, (0.175, 0.42, 0), segments=14, rings=10)      # bahu R
    torso.add_cyl("skin_mat", 0.05, 0.08, (0, 0.50, 0), segments=12)                # leher
    torso_mesh = g.mesh_from_groups(torso.groups)

    head = MeshBuilder()
    head.add_sph("skin_mat", 0.115, (0, 0.115, 0), segments=22, rings=16)           # kepala
    head.add_sph("skin_mat", 0.012, (0, 0.075, -0.113), segments=8, rings=6)        # hidung
    head.add_sph("hair_mat", 0.125, (0, 0.128, 0.008), segments=22, rings=14, phi_max=0.40 * math.pi)
    head.add_sph("hair_mat", 0.095, (0, 0.06, 0.075), segments=16, rings=10, phi_max=0.55 * math.pi)
    head.add_sph("ink_mat", 0.014, (-0.046, 0.125, -0.103), segments=8, rings=6)    # mata L
    head.add_sph("ink_mat", 0.014, (0.046, 0.125, -0.103), segments=8, rings=6)     # mata R
    head_mesh = g.mesh_from_groups(head.groups)

    def arm_meshes():
        up = MeshBuilder()
        up.add_sph("shirt_mat", 0.062, (0, 0.0, 0), segments=14, rings=10)          # bahu
        up.add_cyl("shirt_mat", 0.048, 0.26, (0, -0.15, 0), segments=14)            # lengan atas
        lo = MeshBuilder()
        lo.add_sph("skin_mat", 0.05, (0, 0.0, 0), segments=12, rings=9)             # siku
        lo.add_cyl("skin_mat", 0.042, 0.24, (0, -0.13, 0), segments=14)             # lengan bawah
        lo.add_sph("skin_mat", 0.055, (0, -0.28, 0), segments=12, rings=9)          # tangan
        return g.mesh_from_groups(up.groups), g.mesh_from_groups(lo.groups)

    def leg_meshes():
        up = MeshBuilder()
        up.add_cyl("pants_mat", 0.062, 0.40, (0, -0.20, 0), segments=14)            # paha
        lo = MeshBuilder()
        lo.add_sph("pants_mat", 0.062, (0, 0.0, 0), segments=12, rings=9)           # lutut
        lo.add_cyl("pants_mat", 0.050, 0.38, (0, -0.19, 0), segments=14)            # kering
        lo.add_box("ink_mat", (0.10, 0.07, 0.23), (0, -0.395, -0.045))              # sepatu
        return g.mesh_from_groups(up.groups), g.mesh_from_groups(lo.groups)

    up_l, lo_l = arm_meshes()
    up_r, lo_r = arm_meshes()
    leg_lu, leg_ll = leg_meshes()
    leg_ru, leg_rl = leg_meshes()

    idx_torso = g.node("Torso", mesh=torso_mesh, translation=(0, 0.10, 0))
    idx_head = g.node("Kepala", mesh=head_mesh, translation=(0, 0.56, 0))
    idx_arm_l1 = g.node("LenganKiri", mesh=up_l, translation=(-0.235, 0.42, 0))
    idx_arm_l2 = g.node("SikuKiri", mesh=lo_l, translation=(0, -0.30, 0))
    idx_arm_r1 = g.node("LenganKanan", mesh=up_r, translation=(0.235, 0.42, 0))
    idx_arm_r2 = g.node("SikuKanan", mesh=lo_r, translation=(0, -0.30, 0))
    g.nodes[idx_torso]["children"] = [idx_head, idx_arm_l1, idx_arm_r1]
    g.nodes[idx_arm_l1]["children"] = [idx_arm_l2]
    g.nodes[idx_arm_r1]["children"] = [idx_arm_r2]

    idx_leg_l1 = g.node("KakiKiri", mesh=leg_lu, translation=(-0.105, -0.06, 0))
    idx_leg_l2 = g.node("LututKiri", mesh=leg_ll, translation=(0, -0.40, 0))
    idx_leg_r1 = g.node("KakiKanan", mesh=leg_ru, translation=(0.105, -0.06, 0))
    idx_leg_r2 = g.node("LututKanan", mesh=leg_rl, translation=(0, -0.40, 0))
    g.nodes[idx_leg_l1]["children"] = [idx_leg_l2]
    g.nodes[idx_leg_r1]["children"] = [idx_leg_r2]

    idx_kita = g.node("Kita", mesh=pelvis_mesh, translation=(1.25, 0.90, -1.30),
                      children=[idx_torso, idx_leg_l1, idx_leg_r1])

    idx_root = g.node("AdeganKantor", children=[
        g.node_index["LantaiMarmer"], g.node_index["Karpet"], g.node_index["DindingBelakang"],
        g.node_index["Jendela"], g.node_index["Kota"], g.node_index["Tirai"],
        g.node_index["DindingKiri"], g.node_index["DindingKanan"], g.node_index["DindingDepan"],
        g.node_index["Plafon"], g.node_index["LampuGantung"], g.node_index["MejaEksekutif"],
        g.node_index["Monitor"], g.node_index["Layar"], g.node_index["PeralatanMeja"],
        g.node_index["KursiEksekutif"], g.node_index["KursiTamu"], g.node_index["RakBuku"],
        g.node_index["TanamanBesar"], g.node_index["MejaSamping"], g.node_index["SudutKopi"],
        g.node_index["PapanTulis"], g.node_index["LukisanAbstrak"], g.node_index["JamDinding"],
        g.node_index["Pintu"], g.node_index["BingkaiKecil"], idx_kita,
    ])

    # ============================== ANIMASI ==============================
    two_pi = 2.0 * math.pi

    def wave(freq, phase):
        def f(t):
            return math.sin(two_pi * freq * t + phase)
        return f

    # ---- Jalan (11.6 s): Kita mengelilingi kantor di lintasan elips halus.
    WALK_S = 11.6
    walk_keys = [WALK_S * i / 58 for i in range(58)] + [WALK_S]
    cx0, cz0, ax0, az0 = 0.40, 0.85, 2.30, 1.40          # pusat & radius elips
    om = two_pi / WALK_S
    stride_f = 1.9                                        # langkah per detik

    pos_vals, yaw_vals = [], []
    for t in walk_keys:
        px = cx0 + ax0 * math.cos(om * t + math.pi * 0.5)
        pz = cz0 + az0 * math.sin(om * t + math.pi * 0.5)
        dx = -ax0 * math.sin(om * t + math.pi * 0.5)
        dz = az0 * math.cos(om * t + math.pi * 0.5)
        yaw_vals.append(math.atan2(-dx, -dz))
        bob = 0.02 * abs(math.sin(two_pi * stride_f * t)) / 2.0
        pos_vals.append([px, 0.90 + bob, pz])
    yaw_vals = unwrap(yaw_vals)
    # pastikan putaran penuh loop mulus: yaw akhir = yaw awal +- 2pi
    yaw_total = yaw_vals[-1] - yaw_vals[0]
    yaw_shift = (two_pi if yaw_total >= 0 else -two_pi)
    yaw_vals[-1] = yaw_vals[0] + yaw_shift

    ph = lambda t: two_pi * stride_f * t
    walk_channels = [
        ("Kita", "translation", pos_vals),
        ("Kita", "rotation", [quat_y(y) for y in yaw_vals]),
        ("KakiKiri", "rotation", [quat_x(0.55 * math.sin(ph(t))) for t in walk_keys]),
        ("KakiKanan", "rotation", [quat_x(0.55 * math.sin(ph(t) + math.pi)) for t in walk_keys]),
        ("LututKiri", "rotation", [quat_x(0.30 + 0.38 * math.sin(ph(t) + 1.1)) for t in walk_keys]),
        ("LututKanan", "rotation", [quat_x(0.30 + 0.38 * math.sin(ph(t) + math.pi + 1.1)) for t in walk_keys]),
        ("LenganKiri", "rotation", [quat_x(0.12 - 0.42 * math.sin(ph(t))) for t in walk_keys]),
        ("LenganKanan", "rotation", [quat_x(0.12 - 0.42 * math.sin(ph(t) + math.pi)) for t in walk_keys]),
        ("SikuKiri", "rotation", [quat_x(0.28 + 0.22 * math.sin(ph(t) + 0.8)) for t in walk_keys]),
        ("SikuKanan", "rotation", [quat_x(0.28 + 0.22 * math.sin(ph(t) + math.pi + 0.8)) for t in walk_keys]),
        ("Kepala", "rotation", [quat_x(0.05 + 0.045 * math.sin(two_pi * stride_f * 2.0 * t)) for t in walk_keys]),
    ]
    g.animation("Jalan", walk_keys, walk_channels)

    # ---- Diam (4.4 s): berdiri rileks di samping meja, bernapas + melirik.
    IDLE_S = 4.4
    idle_keys = [IDLE_S * i / 22 for i in range(22)] + [IDLE_S]
    br = lambda t: math.sin(two_pi * 0.25 * t)
    idle_channels = [
        ("Kita", "translation", [[1.25, 0.90 + 0.006 * br(t), -1.30] for t in idle_keys]),
        ("Kita", "rotation", [quat_y(0.90 + 0.035 * br(t + 1.3)) for t in idle_keys]),
        ("LenganKiri", "rotation", [quat_x(0.12 + 0.035 * br(t)) for t in idle_keys]),
        ("LenganKanan", "rotation", [quat_x(0.12 + 0.035 * br(t + math.pi)) for t in idle_keys]),
        ("Kepala", "rotation", [quat_x(0.04 + 0.05 * br(t + 0.9)) for t in idle_keys]),
    ]
    g.animation("Diam", idle_keys, idle_channels)

    # ============================== SERIALISASI ==============================
    gltf = {
        "asset": {"version": "2.0", "generator": "anztdroid-office-gen-p76"},
        "scene": 0,
        "scenes": [{"nodes": [idx_root]}],
        "nodes": g.nodes,
        "meshes": g.meshes,
        "materials": g.materials,
        "animations": g.animations,
        "accessors": g.accessors,
        "bufferViews": g.buffer_views,
        "buffers": [{"byteLength": len(g.buffers_bin)}],
    }
    json_bytes = json.dumps(gltf, separators=(",", ":")).encode("utf-8")
    json_pad = (4 - len(json_bytes) % 4) % 4
    json_bytes += b" " * json_pad
    bin_pad = (4 - len(g.buffers_bin) % 4) % 4
    g.buffers_bin.extend(b"\x00" * bin_pad)
    total = 12 + 8 + len(json_bytes) + 8 + len(g.buffers_bin)

    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, "wb") as f:
        f.write(struct.pack("<III", 0x46546C67, 2, total))
        f.write(struct.pack("<II", len(json_bytes), 0x4E4F534A))
        f.write(json_bytes)
        f.write(struct.pack("<II", len(g.buffers_bin), 0x004E4942))
        f.write(bytes(g.buffers_bin))

    # ============================== VALIDASI ==============================
    with open(OUT, "rb") as f:
        blob = f.read()
    magic, version, length = struct.unpack("<III", blob[:12])
    assert (magic, version, length) == (0x46546C67, 2, len(blob)), "header/length mismatch"
    js_len, js_type = struct.unpack("<II", blob[12:20])
    assert js_type == 0x4E4F534A
    parsed = json.loads(blob[20:20 + js_len])
    bin_off = 20 + js_len
    b_len, b_type = struct.unpack("<II", blob[bin_off:bin_off + 8])
    assert b_type == 0x004E4942
    assert bin_off + 8 + b_len == len(blob), "bin chunk overflow"
    assert parsed["buffers"][0]["byteLength"] <= b_len, "buffer byteLength exceeds chunk"
    names = [n.get("name") for n in parsed["nodes"]]
    for a in parsed["animations"]:
        for c in a["channels"]:
            t = c["target"]["node"]
            assert 0 <= t < len(names), "animation target out of range"
            assert names[t] is not None, "target tanpa nama"
    # semua target animasi ada di node bernama
    for a in parsed["animations"]:
        tg = {names[c["target"]["node"]] for c in a["channels"]}
        assert all(nm in g.node_index for nm in tg)
    # jaminan single-employee: tidak ada node rekan
    joined = " ".join(nm or "" for nm in names)
    assert "Rekan" not in joined and "R1" not in joined, "masih ada rekan karyawan!"
    print("OK", len(blob), "bytes;", len(parsed["nodes"]), "nodes;", len(parsed["meshes"]),
          "meshes;", len(parsed["materials"]), "materials;", len(parsed["animations"]),
          "animations:", [a["name"] for a in parsed["animations"]])
    for a in parsed["animations"]:
        print("  ", a["name"], "->", len(a["channels"]), "channels")


if __name__ == "__main__":
    main()
