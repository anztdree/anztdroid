#!/usr/bin/env python3
"""Generate a low-poly animated office glb (person + desk + monitor + room).

Output: app/src/main/assets/office/office_person.glb
Animations: index 0 = "typing" (working), index 1 = "idle" (senggang).
Material names are preserved so the app can recolor at runtime:
skin_mat, hair_mat, shirt_mat, pants_mat, room_mat, window_mat, desk_mat,
metal_mat, screen_mat, kb_mat, mug_mat, chair_mat, ink_mat.

Validated: strict json, buffer size arithmetic, accessor bounds.
"""
import json
import math
import os
import struct

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "app", "src", "main", "assets", "office", "office_person.glb")


# ---------------------------------------------------------------- geometry
def box_geometry(size, center):
    """Axis-aligned box -> (positions[24][3], normals[24][3], indices[36])."""
    hx, hy, hz = size[0] / 2.0, size[1] / 2.0, size[2] / 2.0
    cx, cy, cz = center
    faces = [
        # (normal, corner order forming CCW quad seen from outside)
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
        indices.extend([base, base + 1, base + 2, base, base + 2, base + 3])
    return positions, normals, indices


class MeshBuilder:
    """Collects boxes grouped per material."""

    def __init__(self):
        self.groups = {}  # material name -> (positions, normals, indices)

    def add(self, material, size, center):
        pos, nor, idx = box_geometry(size, center)
        positions, normals, indices = self.groups.setdefault(material, ([], [], []))
        base = len(positions)
        positions.extend(pos)
        normals.extend(nor)
        indices.extend(i + base for i in idx)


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
        }
        if emissive:
            m["emissiveFactor"] = list(emissive)
            m["pbrMetallicRoughness"]["baseColorFactor"] = [0.05, 0.07, 0.10, 1.0]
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
        """groups: {material_name: (positions, normals, indices)} -> mesh, one primitive per material."""
        primitives = []
        for mat_name, (positions, normals, indices) in groups.items():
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
        """channels: list of (target_name, path, [values-per-key]); rotation=[x,y,z,w], scale=[x,y,z]."""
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
    """Quaternion for a rotation about the X axis by a radians."""
    return [math.sin(a / 2.0), 0.0, 0.0, math.cos(a / 2.0)]


def main():
    g = Gltf()

    # ---- materials (defaults match the previous OfficeStyle palette)
    g.material("wall_mat", (0.070, 0.105, 0.290), roughness=0.95)      # wall dark blue #0B1B3F
    g.material("floor_mat", (0.071, 0.153, 0.290), roughness=0.95)     # floor #12274A
    g.material("window_mat", (0.55, 0.78, 0.90), roughness=0.2, emissive=(0.55, 0.78, 0.90))
    g.material("desk_mat", (0.478, 0.294, 0.165), roughness=0.7)       # #7A4B2A
    g.material("metal_mat", (0.235, 0.275, 0.337), roughness=0.35, metallic=0.6)
    g.material("screen_mat", (0.05, 0.07, 0.10), roughness=0.4, emissive=(0.25, 0.78, 0.91))
    g.material("kb_mat", (0.106, 0.137, 0.220), roughness=0.6)
    g.material("mug_mat", (0.839, 0.353, 0.290), roughness=0.5)        # #D65A4A
    g.material("chair_mat", (0.165, 0.196, 0.282), roughness=0.8)
    g.material("skin_mat", (0.878, 0.663, 0.490), roughness=0.75)      # #E0A97D
    g.material("hair_mat", (0.118, 0.106, 0.094), roughness=0.55)      # #1E1B18
    g.material("shirt_mat", (0.247, 0.796, 0.502), roughness=0.85)     # #3FCB80
    g.material("pants_mat", (0.122, 0.165, 0.267), roughness=0.85)     # #1F2A44
    g.material("ink_mat", (0.063, 0.078, 0.122), roughness=0.9)        # #10141F

    def add_static_group(name, groups):
        mesh = g.mesh_from_groups(groups)
        g.node(name, mesh=mesh)

    # ---- static room: floor + wall (two materials so each can be recolored)
    room = MeshBuilder()
    room.add("floor_mat", (4.2, 0.06, 3.6), (0, -0.03, 0.1))           # floor
    room.add("wall_mat", (4.2, 2.6, 0.10), (0, 1.30, -1.60))           # wall behind desk
    add_static_group("room", {"floor_mat": room.groups["floor_mat"], "wall_mat": room.groups["wall_mat"]})

    window = MeshBuilder()
    window.add("window_mat", (0.9, 1.0, 0.04), (-1.20, 1.45, -1.53))
    add_static_group("window", {"window_mat": window.groups["window_mat"]})

    desk = MeshBuilder()
    desk.add("desk_mat", (1.60, 0.05, 0.85), (0, 0.72, -0.83))         # top
    desk.add("desk_mat", (0.05, 0.62, 0.80), (-0.75, 0.36, -0.83))     # left panel
    desk.add("desk_mat", (0.05, 0.62, 0.80), (0.75, 0.36, -0.83))      # right panel
    add_static_group("desk", {"desk_mat": desk.groups["desk_mat"]})

    monitor = MeshBuilder()
    monitor.add("metal_mat", (0.30, 0.02, 0.18), (0, 0.755, -1.05))    # stand base
    monitor.add("metal_mat", (0.03, 0.30, 0.03), (0, 0.90, -1.07))     # column
    monitor.add("metal_mat", (0.64, 0.40, 0.04), (0, 1.13, -1.06))     # frame
    add_static_group("monitor", {"metal_mat": monitor.groups["metal_mat"]})

    screen = MeshBuilder()
    screen.add("screen_mat", (0.58, 0.34, 0.012), (0, 1.13, -1.028))   # glowing pane faces person/camera
    add_static_group("screen", {"screen_mat": screen.groups["screen_mat"]})

    keyboard = MeshBuilder()
    keyboard.add("kb_mat", (0.44, 0.025, 0.16), (0, 0.765, -0.52))
    add_static_group("keyboard", {"kb_mat": keyboard.groups["kb_mat"]})

    mug = MeshBuilder()
    mug.add("mug_mat", (0.09, 0.11, 0.09), (-0.42, 0.81, -0.62))
    add_static_group("mug", {"mug_mat": mug.groups["mug_mat"]})

    chair = MeshBuilder()
    chair.add("chair_mat", (0.46, 0.06, 0.46), (0, 0.44, 0.30))        # seat
    chair.add("chair_mat", (0.44, 0.48, 0.05), (0, 0.74, 0.545))       # backrest
    chair.add("chair_mat", (0.05, 0.28, 0.05), (0, 0.25, 0.30))        # post
    chair.add("chair_mat", (0.32, 0.04, 0.32), (0, 0.06, 0.30))        # base
    add_static_group("chair", {"chair_mat": chair.groups["chair_mat"]})

    # ---- person (animated nodes)
    hips = MeshBuilder()
    hips.add("pants_mat", (0.34, 0.18, 0.24), (0, 0.01, 0))            # pelvis
    hips.add("pants_mat", (0.13, 0.13, 0.34), (-0.095, -0.03, 0.22))   # thigh L
    hips.add("pants_mat", (0.13, 0.13, 0.34), (0.095, -0.03, 0.22))    # thigh R
    hips.add("pants_mat", (0.11, 0.26, 0.11), (-0.095, -0.28, 0.18))   # shin L
    hips.add("pants_mat", (0.11, 0.26, 0.11), (0.095, -0.28, 0.18))    # shin R
    hips_mesh = g.mesh_from_groups({"pants_mat": hips.groups["pants_mat"]})

    torso = MeshBuilder()
    torso.add("shirt_mat", (0.34, 0.40, 0.22), (0, 0.24, 0))
    torso_mesh = g.mesh_from_groups({"shirt_mat": torso.groups["shirt_mat"]})

    head = MeshBuilder()
    head.add("skin_mat", (0.20, 0.22, 0.20), (0, 0.10, 0))
    head.add("hair_mat", (0.22, 0.09, 0.22), (0, 0.205, -0.005))       # top hair
    head.add("hair_mat", (0.21, 0.20, 0.05), (0, 0.11, 0.10))          # back hair
    head.add("ink_mat", (0.032, 0.045, 0.02), (-0.05, 0.115, -0.102))  # eye L
    head.add("ink_mat", (0.032, 0.045, 0.02), (0.05, 0.115, -0.102))   # eye R
    head_mesh = g.mesh_from_groups({"skin_mat": head.groups["skin_mat"],
                                    "hair_mat": head.groups["hair_mat"],
                                    "ink_mat": head.groups["ink_mat"]})

    def limb(material, size, center):
        b = MeshBuilder()
        b.add(material, size, center)
        return g.mesh_from_groups({material: b.groups[material]})

    arm_l1_mesh = limb("shirt_mat", (0.085, 0.28, 0.085), (0, -0.14, 0))
    arm_l2_mesh = limb("skin_mat", (0.07, 0.24, 0.07), (0, -0.12, 0))
    hand_l_mesh = limb("skin_mat", (0.075, 0.10, 0.085), (0, -0.05, 0))
    arm_r1_mesh = limb("shirt_mat", (0.085, 0.28, 0.085), (0, -0.14, 0))
    arm_r2_mesh = limb("skin_mat", (0.07, 0.24, 0.07), (0, -0.12, 0))
    hand_r_mesh = limb("skin_mat", (0.075, 0.10, 0.085), (0, -0.05, 0))

    idx_room = g.node_index["room"]; idx_window = g.node_index["window"]
    idx_desk = g.node_index["desk"]; idx_monitor = g.node_index["monitor"]
    idx_screen = g.node_index["screen"]; idx_keyboard = g.node_index["keyboard"]
    idx_mug = g.node_index["mug"]; idx_chair = g.node_index["chair"]

    # person chain (parents then children)
    idx_torso = g.node("torso", mesh=torso_mesh, translation=(0, 0.05, 0))
    idx_head = g.node("head", mesh=head_mesh, translation=(0, 0.46, 0))
    idx_arm_l1 = g.node("armL1", mesh=arm_l1_mesh, translation=(-0.205, 0.40, 0))
    idx_arm_l2 = g.node("armL2", mesh=arm_l2_mesh, translation=(0, -0.29, 0))
    idx_hand_l = g.node("handL", mesh=hand_l_mesh, translation=(0, -0.25, 0))
    idx_arm_r1 = g.node("armR1", mesh=arm_r1_mesh, translation=(0.205, 0.40, 0))
    idx_arm_r2 = g.node("armR2", mesh=arm_r2_mesh, translation=(0, -0.29, 0))
    idx_hand_r = g.node("handR", mesh=hand_r_mesh, translation=(0, -0.25, 0))
    idx_hips = g.node("hips", mesh=hips_mesh, translation=(0, 0.52, 0.14))

    g.nodes[idx_torso]["children"] = [idx_head, idx_arm_l1, idx_arm_r1]
    g.nodes[idx_arm_l1]["children"] = [idx_arm_l2]
    g.nodes[idx_arm_l2]["children"] = [idx_hand_l]
    g.nodes[idx_arm_r1]["children"] = [idx_arm_r2]
    g.nodes[idx_arm_r2]["children"] = [idx_hand_r]

    root = g.node("office", children=[idx_room, idx_window, idx_desk, idx_monitor, idx_screen,
                                      idx_keyboard, idx_mug, idx_chair, idx_hips])

    # ---- animations
    two_pi = 2.0 * math.pi

    def wave(freq, phase):
        def f(t):
            return math.sin(two_pi * freq * t + phase)
        return f

    # typing: 2.0 s loop, arms alternate on the keyboard
    typing_keys = [2.0 * i / 24 for i in range(24)] + [2.0]
    typing_channels = [
        ("armL1", "rotation", [quat_x(0.62 + 0.05 * wave(1.0, 0.0)(t)) for t in typing_keys]),
        ("armR1", "rotation", [quat_x(0.62 + 0.05 * wave(1.0, math.pi)(t)) for t in typing_keys]),
        ("armL2", "rotation", [quat_x(1.18 + 0.17 * wave(1.0, 0.9)(t)) for t in typing_keys]),
        ("armR2", "rotation", [quat_x(1.18 + 0.17 * wave(1.0, math.pi + 0.9)(t)) for t in typing_keys]),
        ("handL", "rotation", [quat_x(0.22 + 0.10 * wave(2.0, 1.4)(t)) for t in typing_keys]),
        ("handR", "rotation", [quat_x(0.22 + 0.10 * wave(2.0, math.pi + 1.4)(t)) for t in typing_keys]),
        ("head", "rotation", [quat_x(0.14 + 0.02 * wave(0.5, 0.0)(t)) for t in typing_keys]),
        ("torso", "scale", [[1 - 0.008 * s, 1 + 0.016 * s, 1 - 0.008 * s] for s in
                            [wave(0.5, 0.0)(t) for t in typing_keys]]),
    ]
    g.animation("typing", typing_keys, typing_channels)

    # idle: 4.0 s loop, relaxed breathing with a slow glance
    idle_keys = [4.0 * i / 32 for i in range(32)] + [4.0]
    idle_channels = [
        ("armL1", "rotation", [quat_x(0.16 + 0.03 * wave(0.25, 0.0)(t)) for t in idle_keys]),
        ("armR1", "rotation", [quat_x(0.16 + 0.03 * wave(0.25, math.pi)(t)) for t in idle_keys]),
        ("armL2", "rotation", [quat_x(0.30 + 0.04 * wave(0.25, 0.4)(t)) for t in idle_keys]),
        ("armR2", "rotation", [quat_x(0.30 + 0.04 * wave(0.25, math.pi + 0.4)(t)) for t in idle_keys]),
        ("handL", "rotation", [quat_x(0.06 + 0.03 * wave(0.25, 0.0)(t)) for t in idle_keys]),
        ("handR", "rotation", [quat_x(0.06 + 0.03 * wave(0.25, math.pi)(t)) for t in idle_keys]),
        ("head", "rotation", [quat_x(0.03 + 0.03 * wave(0.25, 0.0)(t)) for t in idle_keys]),
        ("torso", "scale", [[1 - 0.010 * s, 1 + 0.020 * s, 1 - 0.010 * s] for s in
                            [wave(0.25, 0.0)(t) for t in idle_keys]]),
    ]
    g.animation("idle", idle_keys, idle_channels)

    # ---- serialize
    gltf = {
        "asset": {"version": "2.0", "generator": "anztdroid-office-gen"},
        "scene": 0,
        "scenes": [{"nodes": [root]}],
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

    # ---- validate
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
    targets = [c["target"]["node"] for a in parsed["animations"] for c in a["channels"]]
    assert all(0 <= t < len(names) for t in targets), "animation target out of range"
    print("OK", len(blob), "bytes;", len(parsed["nodes"]), "nodes;", len(parsed["meshes"]), "meshes;",
          len(parsed["animations"]), "animations:", [a["name"] for a in parsed["animations"]])
    print("materials:", [m["name"] for m in parsed["materials"]])


if __name__ == "__main__":
    main()
