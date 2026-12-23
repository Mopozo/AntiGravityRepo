"""Pure-Python Minecraft NBT, Sponge Schematic v2 (.schem), and Litematica v6 (.litematic) I/O.

Supports MC 1.21+ / 26.3 (DataVersion 3955, upgraded seamlessly by DataFixerUpper).
- Sponge .schem v2: unsigned LEB128 VarInt BlockData + BOTH Offset and WEOffset centered on spawn.
- Litematica .litematic v6: LSB-first spanning 64-bit LongArray + BlockStatePalette (air at 0).
- Full round-trip reader, blockstate property validator, and verifier for both formats.
"""
from __future__ import annotations

import gzip
import math
import os
import re
import struct
import time
from typing import Any, Dict, List, Set, Tuple

# NBT tag type IDs
TAG_END = 0
TAG_BYTE = 1
TAG_SHORT = 2
TAG_INT = 3
TAG_LONG = 4
TAG_FLOAT = 5
TAG_DOUBLE = 6
TAG_BYTE_ARRAY = 7
TAG_STRING = 8
TAG_LIST = 9
TAG_COMPOUND = 10
TAG_INT_ARRAY = 11
TAG_LONG_ARRAY = 12


# ---------------------------------------------------------------------------
# Lightweight typed wrappers for NBT serialization
# ---------------------------------------------------------------------------

class TagByte(int):
    pass


class TagShort(int):
    pass


class TagInt(int):
    pass


class TagLong(int):
    pass


class TagFloat(float):
    pass


class TagDouble(float):
    pass


class TagByteArray(bytes):
    pass


class TagIntArray(list):
    pass


class TagLongArray(list):
    pass


class TagList(list):
    def __init__(self, elem_type: int, items: List[Any] | None = None):
        super().__init__(items or [])
        self.elem_type = elem_type


def _infer_tag(val: Any) -> int:
    if isinstance(val, TagByte):
        return TAG_BYTE
    if isinstance(val, TagShort):
        return TAG_SHORT
    if isinstance(val, TagLong):
        return TAG_LONG
    if isinstance(val, TagInt):
        return TAG_INT
    if isinstance(val, TagFloat):
        return TAG_FLOAT
    if isinstance(val, TagDouble):
        return TAG_DOUBLE
    if isinstance(val, TagByteArray):
        return TAG_BYTE_ARRAY
    if isinstance(val, TagIntArray):
        return TAG_INT_ARRAY
    if isinstance(val, TagLongArray):
        return TAG_LONG_ARRAY
    if isinstance(val, TagList):
        return TAG_LIST
    if isinstance(val, bool):
        return TAG_BYTE
    if isinstance(val, int):
        return TAG_INT
    if isinstance(val, float):
        return TAG_DOUBLE
    if isinstance(val, str):
        return TAG_STRING
    if isinstance(val, (bytes, bytearray)):
        return TAG_BYTE_ARRAY
    if isinstance(val, dict):
        return TAG_COMPOUND
    if isinstance(val, list):
        return TAG_LIST
    raise TypeError(f"Unsupported NBT value type: {type(val).__name__}")


def _write_string(buf: bytearray, s: str) -> None:
    enc = s.encode("utf-8")
    buf.extend(struct.pack(">H", len(enc)))
    buf.extend(enc)


def _write_payload(buf: bytearray, tag_type: int, val: Any) -> None:
    if tag_type == TAG_BYTE:
        buf.extend(struct.pack(">b", int(val)))
    elif tag_type == TAG_SHORT:
        buf.extend(struct.pack(">h", int(val)))
    elif tag_type == TAG_INT:
        buf.extend(struct.pack(">i", int(val)))
    elif tag_type == TAG_LONG:
        buf.extend(struct.pack(">q", int(val)))
    elif tag_type == TAG_FLOAT:
        buf.extend(struct.pack(">f", float(val)))
    elif tag_type == TAG_DOUBLE:
        buf.extend(struct.pack(">d", float(val)))
    elif tag_type == TAG_BYTE_ARRAY:
        b = bytes(val)
        buf.extend(struct.pack(">i", len(b)))
        buf.extend(b)
    elif tag_type == TAG_STRING:
        _write_string(buf, str(val))
    elif tag_type == TAG_LIST:
        if isinstance(val, TagList):
            elem_type = val.elem_type
            items = list(val)
        else:
            items = list(val)
            elem_type = _infer_tag(items[0]) if items else TAG_END
        buf.append(elem_type)
        buf.extend(struct.pack(">i", len(items)))
        for item in items:
            _write_payload(buf, elem_type, item)
    elif tag_type == TAG_COMPOUND:
        for k, v in val.items():
            vt = _infer_tag(v)
            buf.append(vt)
            _write_string(buf, k)
            _write_payload(buf, vt, v)
        buf.append(TAG_END)
    elif tag_type == TAG_INT_ARRAY:
        arr = [int(x) for x in val]
        buf.extend(struct.pack(">i", len(arr)))
        if arr:
            buf.extend(struct.pack(f">{len(arr)}i", *arr))
    elif tag_type == TAG_LONG_ARRAY:
        arr = [int(x) for x in val]
        buf.extend(struct.pack(">i", len(arr)))
        if arr:
            buf.extend(struct.pack(f">{len(arr)}q", *arr))
    else:
        raise ValueError(f"Unknown NBT tag type: {tag_type}")


def encode_nbt(root_name: str, root_compound: Dict[str, Any]) -> bytes:
    buf = bytearray()
    buf.append(TAG_COMPOUND)
    _write_string(buf, root_name)
    _write_payload(buf, TAG_COMPOUND, root_compound)
    return bytes(buf)


# ---------------------------------------------------------------------------
# NBT Reader
# ---------------------------------------------------------------------------

class _NBTReader:
    def __init__(self, data: bytes):
        self.data = data
        self.pos = 0

    def _read(self, n: int) -> bytes:
        end = self.pos + n
        if end > len(self.data):
            raise EOFError("Unexpected end of NBT stream")
        out = self.data[self.pos:end]
        self.pos = end
        return out

    def read_u8(self) -> int:
        return struct.unpack(">B", self._read(1))[0]

    def read_string(self) -> str:
        length = struct.unpack(">H", self._read(2))[0]
        return self._read(length).decode("utf-8")

    def read_payload(self, tag_type: int) -> Any:
        if tag_type == TAG_BYTE:
            return struct.unpack(">b", self._read(1))[0]
        if tag_type == TAG_SHORT:
            return struct.unpack(">h", self._read(2))[0]
        if tag_type == TAG_INT:
            return struct.unpack(">i", self._read(4))[0]
        if tag_type == TAG_LONG:
            return struct.unpack(">q", self._read(8))[0]
        if tag_type == TAG_FLOAT:
            return struct.unpack(">f", self._read(4))[0]
        if tag_type == TAG_DOUBLE:
            return struct.unpack(">d", self._read(8))[0]
        if tag_type == TAG_BYTE_ARRAY:
            n = struct.unpack(">i", self._read(4))[0]
            return self._read(n)
        if tag_type == TAG_STRING:
            return self.read_string()
        if tag_type == TAG_LIST:
            elem_type = self.read_u8()
            n = struct.unpack(">i", self._read(4))[0]
            return [self.read_payload(elem_type) for _ in range(n)]
        if tag_type == TAG_COMPOUND:
            out: Dict[str, Any] = {}
            while True:
                t = self.read_u8()
                if t == TAG_END:
                    break
                name = self.read_string()
                out[name] = self.read_payload(t)
            return out
        if tag_type == TAG_INT_ARRAY:
            n = struct.unpack(">i", self._read(4))[0]
            return list(struct.unpack(f">{n}i", self._read(n * 4))) if n else []
        if tag_type == TAG_LONG_ARRAY:
            n = struct.unpack(">i", self._read(4))[0]
            return list(struct.unpack(f">{n}q", self._read(n * 8))) if n else []
        raise ValueError(f"Unknown NBT tag type while reading: {tag_type}")


def decode_nbt(raw: bytes) -> Tuple[str, Dict[str, Any]]:
    r = _NBTReader(raw)
    t = r.read_u8()
    if t != TAG_COMPOUND:
        raise ValueError(f"Root NBT tag must be TAG_COMPOUND (10), got {t}")
    name = r.read_string()
    return name, r.read_payload(TAG_COMPOUND)


# ---------------------------------------------------------------------------
# Blockstate Parsing & Strict Validation
# ---------------------------------------------------------------------------

_VALID_ID_RE = re.compile(r"^minecraft:[a-z0-9_]+$")
_VALID_FACING_4 = {"north", "south", "east", "west"}
_VALID_FACING_6 = {"north", "south", "east", "west", "up", "down"}
_VALID_AXIS = {"x", "y", "z"}
_VALID_BOOL = {"true", "false"}
_VALID_HALF = {"top", "bottom"}
_VALID_STAIR_SHAPE = {"straight", "inner_left", "inner_right", "outer_left", "outer_right"}
_VALID_SLAB_TYPE = {"top", "bottom", "double"}
_VALID_DRIP_DIR = {"up", "down"}
_VALID_DRIP_THICK = {"tip_merge", "tip", "frustum", "middle", "base"}


def normalize_blockstate(block: str) -> str:
    b = block.strip()
    if not b:
        return "minecraft:air"
    if ":" not in b:
        b = "minecraft:" + b
    return b


def parse_blockstate(block: str) -> Tuple[str, Dict[str, str]]:
    b = normalize_blockstate(block)
    if "[" not in b:
        return b, {}
    name, rest = b.split("[", 1)
    if not rest.endswith("]"):
        raise ValueError(f"Malformed blockstate: {block!r}")
    props_str = rest[:-1].strip()
    props: Dict[str, str] = {}
    if props_str:
        for pair in props_str.split(","):
            if "=" not in pair:
                raise ValueError(f"Malformed property pair {pair!r} in {block!r}")
            k, v = pair.split("=", 1)
            props[k.strip()] = v.strip()
    return name.strip(), props


def format_blockstate(name: str, props: Dict[str, str]) -> str:
    n = normalize_blockstate(name)
    if not props:
        return n
    inner = ",".join(f"{k}={props[k]}" for k in sorted(props.keys()))
    return f"{n}[{inner}]"


def _validate_blockstate_syntax(block: str) -> None:
    name, props = parse_blockstate(block)
    if not _VALID_ID_RE.match(name):
        raise ValueError(f"Invalid block ID in palette: {block!r}")
    short = name[10:]
    for k, v in props.items():
        if not k or not v or " " in k or " " in v:
            raise ValueError(f"Invalid blockstate property {k}={v} in {block!r}")

    if short.endswith("_stairs"):
        allowed = {"facing", "half", "shape", "waterlogged"}
        for k, v in props.items():
            if k not in allowed:
                raise ValueError(f"Invalid stair property {k!r} in {block!r}")
            if k == "facing" and v not in _VALID_FACING_4:
                raise ValueError(f"Invalid stair facing {v!r} in {block!r}")
            if k == "half" and v not in _VALID_HALF:
                raise ValueError(f"Invalid stair half {v!r} in {block!r}")
            if k == "shape" and v not in _VALID_STAIR_SHAPE:
                raise ValueError(f"Invalid stair shape {v!r} in {block!r}")
            if k == "waterlogged" and v not in _VALID_BOOL:
                raise ValueError(f"Invalid waterlogged {v!r} in {block!r}")
    elif short.endswith("_slab"):
        for k, v in props.items():
            if k not in {"type", "waterlogged"}:
                raise ValueError(f"Invalid slab property {k!r} in {block!r}")
            if k == "type" and v not in _VALID_SLAB_TYPE:
                raise ValueError(f"Invalid slab type {v!r} in {block!r}")
            if k == "waterlogged" and v not in _VALID_BOOL:
                raise ValueError(f"Invalid waterlogged {v!r} in {block!r}")
    elif short.endswith("_log") or short.endswith("_wood") or short in {"chain", "basalt", "polished_basalt", "hay_block"}:
        for k, v in props.items():
            if k == "axis" and v not in _VALID_AXIS:
                raise ValueError(f"Invalid axis {v!r} in {block!r}")
            elif k == "waterlogged" and v not in _VALID_BOOL:
                raise ValueError(f"Invalid waterlogged {v!r} in {block!r}")
            elif k not in {"axis", "waterlogged"}:
                raise ValueError(f"Invalid property {k!r} in {block!r}")
    elif short in {"lantern", "soul_lantern"}:
        for k, v in props.items():
            if k not in {"hanging", "waterlogged"} or v not in _VALID_BOOL:
                raise ValueError(f"Invalid lantern property {k}={v} in {block!r}")
    elif short.endswith("_trapdoor"):
        for k, v in props.items():
            if k == "facing" and v not in _VALID_FACING_4:
                raise ValueError(f"Invalid trapdoor facing {v!r} in {block!r}")
            elif k == "half" and v not in _VALID_HALF:
                raise ValueError(f"Invalid trapdoor half {v!r} in {block!r}")
            elif k in {"open", "powered", "waterlogged"} and v not in _VALID_BOOL:
                raise ValueError(f"Invalid trapdoor bool {k}={v} in {block!r}")
            elif k not in {"facing", "half", "open", "powered", "waterlogged"}:
                raise ValueError(f"Invalid trapdoor property {k!r} in {block!r}")
    elif short.endswith("_fence_gate"):
        for k, v in props.items():
            if k == "facing" and v not in _VALID_FACING_4:
                raise ValueError(f"Invalid fence_gate facing {v!r} in {block!r}")
            elif k in {"open", "in_wall", "powered"} and v not in _VALID_BOOL:
                raise ValueError(f"Invalid fence_gate bool {k}={v} in {block!r}")
            elif k not in {"facing", "open", "in_wall", "powered"}:
                raise ValueError(f"Invalid fence_gate property {k!r} in {block!r}")
    elif short == "pointed_dripstone":
        for k, v in props.items():
            if k == "vertical_direction" and v not in _VALID_DRIP_DIR:
                raise ValueError(f"Invalid dripstone direction {v!r} in {block!r}")
            elif k == "thickness" and v not in _VALID_DRIP_THICK:
                raise ValueError(f"Invalid dripstone thickness {v!r} in {block!r}")
            elif k == "waterlogged" and v not in _VALID_BOOL:
                raise ValueError(f"Invalid waterlogged {v!r} in {block!r}")
            elif k not in {"vertical_direction", "thickness", "waterlogged"}:
                raise ValueError(f"Invalid dripstone property {k!r} in {block!r}")
    elif short in {"campfire", "soul_campfire"}:
        for k, v in props.items():
            if k == "facing" and v not in _VALID_FACING_4:
                raise ValueError(f"Invalid campfire facing {v!r} in {block!r}")
            elif k in {"lit", "signal_fire", "waterlogged"} and v not in _VALID_BOOL:
                raise ValueError(f"Invalid campfire bool {k}={v} in {block!r}")
            elif k not in {"facing", "lit", "signal_fire", "waterlogged"}:
                raise ValueError(f"Invalid campfire property {k!r} in {block!r}")
    elif short in {"chest", "ender_chest", "barrel", "furnace", "blast_furnace", "anvil", "lectern", "grindstone", "bell", "amethyst_cluster"}:
        valid_f = _VALID_FACING_6 if short in {"barrel", "amethyst_cluster"} else _VALID_FACING_4
        for k, v in props.items():
            if k == "facing" and v not in valid_f:
                raise ValueError(f"Invalid facing {v!r} in {block!r}")
            elif k == "waterlogged" and v not in _VALID_BOOL:
                raise ValueError(f"Invalid waterlogged {v!r} in {block!r}")
            elif k == "lit" and v not in _VALID_BOOL:
                raise ValueError(f"Invalid lit {v!r} in {block!r}")
            elif k == "face" and v not in {"floor", "wall", "ceiling"}:
                raise ValueError(f"Invalid face {v!r} in {block!r}")
            elif k == "attachment" and v not in {"floor", "ceiling", "single_wall", "double_wall"}:
                raise ValueError(f"Invalid bell attachment {v!r} in {block!r}")
            elif k == "type" and short == "chest" and v not in {"single", "left", "right"}:
                raise ValueError(f"Invalid chest type {v!r} in {block!r}")
            elif k == "open" and short == "barrel" and v not in _VALID_BOOL:
                raise ValueError(f"Invalid barrel open {v!r} in {block!r}")
            elif k == "has_book" and short == "lectern" and v not in _VALID_BOOL:
                raise ValueError(f"Invalid lectern has_book {v!r} in {block!r}")
            elif k not in {"facing", "waterlogged", "lit", "face", "attachment", "type", "open", "has_book"}:
                raise ValueError(f"Invalid property {k!r} in {block!r}")
    elif short in {"water", "lava"}:
        for k, v in props.items():
            if k != "level" or not v.isdigit() or not (0 <= int(v) <= 15):
                raise ValueError(f"Invalid fluid property {k}={v} in {block!r}")
    elif short == "water_cauldron":
        for k, v in props.items():
            if k != "level" or v not in {"1", "2", "3"}:
                raise ValueError(f"Invalid water_cauldron level {k}={v} in {block!r}")


def validate_all_blockstates(voxels: Dict[Tuple[int, int, int], str]) -> Set[str]:
    unique = set(normalize_blockstate(b) for b in voxels.values())
    for b in sorted(unique):
        _validate_blockstate_syntax(b)
    return unique


# ---------------------------------------------------------------------------
# Sponge Schematic v2 (.schem)
# ---------------------------------------------------------------------------

def _encode_varint_stream(values: List[int]) -> bytes:
    out = bytearray()
    for val in values:
        v = val
        while v >= 0x80:
            out.append((v & 0x7F) | 0x80)
            v >>= 7
        out.append(v & 0x7F)
    return bytes(out)


def _decode_varint_stream(data: bytes, expected_count: int) -> List[int]:
    out: List[int] = []
    i = 0
    n = len(data)
    while i < n:
        val = 0
        shift = 0
        while True:
            if i >= n:
                raise ValueError("Truncated VarInt in Sponge BlockData")
            b = data[i]
            i += 1
            val |= (b & 0x7F) << shift
            if (b & 0x80) == 0:
                break
            shift += 7
            if shift > 35:
                raise ValueError("VarInt overflow in Sponge BlockData")
        out.append(val)
    if len(out) != expected_count:
        raise ValueError(f"Expected {expected_count} VarInt entries, decoded {len(out)}")
    return out


def _compute_bounds(voxels: Dict[Tuple[int, int, int], str]):
    non_air = {}
    for pos, raw_b in voxels.items():
        nb = normalize_blockstate(raw_b)
        if nb == "minecraft:air" or nb.startswith("minecraft:air["):
            continue
        non_air[(int(pos[0]), int(pos[1]), int(pos[2]))] = nb
    if not non_air:
        raise ValueError("Cannot export empty voxel dictionary.")
    xs = [p[0] for p in non_air]
    ys = [p[1] for p in non_air]
    zs = [p[2] for p in non_air]
    min_x, max_x = min(xs), max(xs)
    min_y, max_y = min(ys), max(ys)
    min_z, max_z = min(zs), max(zs)
    width = max_x - min_x + 1
    height = max_y - min_y + 1
    length = max_z - min_z + 1
    return non_air, (min_x, min_y, min_z), (width, height, length)


def write_sponge_schem(
    voxels: Dict[Tuple[int, int, int], str],
    out_path: str,
    origin: Tuple[int, int, int] = (0, 0, 0),
    spawn_offset: Tuple[int, int, int] = (0, 0, 0),
    data_version: int = 3955,
) -> Dict[str, Any]:
    non_air, (min_x, min_y, min_z), (width, height, length) = _compute_bounds(voxels)
    unique_blocks = sorted(set(non_air.values()))
    for b in unique_blocks:
        _validate_blockstate_syntax(b)
    palette_list = ["minecraft:air"] + unique_blocks
    palette_map: Dict[str, int] = {b: idx for idx, b in enumerate(palette_list)}

    volume = width * height * length
    indices = [0] * volume
    wl = width * length
    for (x, y, z), b in non_air.items():
        lx = x - min_x
        ly = y - min_y
        lz = z - min_z
        indices[ly * wl + lz * width + lx] = palette_map[b]

    block_data = _encode_varint_stream(indices)

    ox, oy, oz = int(origin[0]), int(origin[1]), int(origin[2])
    sx, sy, sz = int(spawn_offset[0]), int(spawn_offset[1]), int(spawn_offset[2])
    rel_x = min_x - sx + ox
    rel_y = min_y - sy + oy
    rel_z = min_z - sz + oz

    palette_nbt = {b: TagInt(idx) for idx, b in enumerate(palette_list)}
    root = {
        "Version": TagInt(2),
        "DataVersion": TagInt(data_version),
        "Width": TagShort(width),
        "Height": TagShort(height),
        "Length": TagShort(length),
        # Match Offset and WEOffset so BOTH FAWE and WorldEdit align spawn_offset to paste anchor
        "Offset": TagIntArray([rel_x, rel_y, rel_z]),
        "Metadata": {
            "WEOffsetX": TagInt(rel_x),
            "WEOffsetY": TagInt(rel_y),
            "WEOffsetZ": TagInt(rel_z),
        },
        "PaletteMax": TagInt(len(palette_list)),
        "Palette": palette_nbt,
        "BlockData": TagByteArray(block_data),
        "BlockEntities": TagList(TAG_COMPOUND, []),
    }

    os.makedirs(os.path.dirname(os.path.abspath(out_path)), exist_ok=True)
    raw = encode_nbt("Schematic", root)
    with gzip.open(out_path, "wb", compresslevel=6) as gz:
        gz.write(raw)

    return {
        "path": os.path.abspath(out_path),
        "width": width,
        "height": height,
        "length": length,
        "palette_size": len(palette_list),
        "non_air_count": len(non_air),
        "bytes": os.path.getsize(out_path),
    }


def verify_schem(path: str) -> Dict[str, Any]:
    with gzip.open(path, "rb") as gz:
        raw = gz.read()
    root_name, root = decode_nbt(raw)
    if root_name != "Schematic":
        raise ValueError(f"Expected root 'Schematic', got {root_name!r}")
    if root.get("Version") != 2:
        raise ValueError(f"Expected Sponge Version=2, got {root.get('Version')}")
    w = int(root["Width"])
    h = int(root["Height"])
    l = int(root["Length"])
    palette = root["Palette"]
    if root.get("PaletteMax") != len(palette):
        raise ValueError("PaletteMax mismatch")
    if palette.get("minecraft:air") != 0:
        raise ValueError("Palette must map minecraft:air -> 0")
    inv_palette = {idx: name for name, idx in palette.items()}
    for bname in inv_palette.values():
        _validate_blockstate_syntax(bname)
    indices = _decode_varint_stream(root["BlockData"], w * h * l)
    non_air = sum(1 for i in indices if i != 0)
    return {
        "width": w,
        "height": h,
        "length": l,
        "palette_size": len(palette),
        "non_air_count": non_air,
        "offset": root.get("Offset"),
        "metadata": root.get("Metadata"),
    }


# ---------------------------------------------------------------------------
# Litematica v6 (.litematic)
# ---------------------------------------------------------------------------

def _pack_litematica_longs(indices: List[int], bits: int) -> List[int]:
    volume = len(indices)
    total_longs = (volume * bits + 63) // 64
    longs = [0] * total_longs
    mask64 = 0xFFFFFFFFFFFFFFFF
    for i, val in enumerate(indices):
        if val == 0:
            continue
        start_bit = i * bits
        long_idx = start_bit >> 6
        bit_offset = start_bit & 63
        longs[long_idx] |= (val << bit_offset) & mask64
        if bit_offset + bits > 64:
            longs[long_idx + 1] |= val >> (64 - bit_offset)
    signed: List[int] = []
    for u in longs:
        signed.append(u - (1 << 64) if u >= (1 << 63) else u)
    return signed


def _unpack_litematica_longs(signed_longs: List[int], volume: int, bits: int) -> List[int]:
    mask64 = 0xFFFFFFFFFFFFFFFF
    u_longs = [v & mask64 for v in signed_longs]
    mask_val = (1 << bits) - 1
    out = [0] * volume
    n_longs = len(u_longs)
    for i in range(volume):
        start_bit = i * bits
        long_idx = start_bit >> 6
        bit_offset = start_bit & 63
        val = (u_longs[long_idx] >> bit_offset) & mask_val
        if bit_offset + bits > 64 and long_idx + 1 < n_longs:
            rem = 64 - bit_offset
            val |= (u_longs[long_idx + 1] << rem) & mask_val
        out[i] = val
    return out


def write_litematic(
    voxels: Dict[Tuple[int, int, int], str],
    out_path: str,
    name: str = "Aethelgard Medieval Fishing Spawn",
    author: str = "MedievalFishingSpawn Builder",
    description: str = "Floating Medieval Sky-Island Fishing RNG Spawn Map",
    region_name: str = "MedievalFishingSpawn",
    data_version: int = 3955,
) -> Dict[str, Any]:
    non_air, (min_x, min_y, min_z), (width, height, length) = _compute_bounds(voxels)
    unique_blocks = sorted(set(non_air.values()))
    for b in unique_blocks:
        _validate_blockstate_syntax(b)
    palette_list = ["minecraft:air"] + unique_blocks
    palette_map: Dict[str, int] = {b: idx for idx, b in enumerate(palette_list)}

    volume = width * height * length
    indices = [0] * volume
    wl = width * length
    for (x, y, z), b in non_air.items():
        lx = x - min_x
        ly = y - min_y
        lz = z - min_z
        indices[ly * wl + lz * width + lx] = palette_map[b]

    bits = max(2, math.ceil(math.log2(len(palette_list))))
    packed_longs = _pack_litematica_longs(indices, bits)

    palette_nbt: List[Dict[str, Any]] = []
    for b in palette_list:
        bname, props = parse_blockstate(b)
        entry: Dict[str, Any] = {"Name": bname}
        if props:
            entry["Properties"] = props
        palette_nbt.append(entry)

    now_ms = int(time.time() * 1000)
    region = {
        "Position": {"x": TagInt(0), "y": TagInt(0), "z": TagInt(0)},
        "Size": {"x": TagInt(width), "y": TagInt(height), "z": TagInt(length)},
        "BlockStatePalette": TagList(TAG_COMPOUND, palette_nbt),
        "BlockStates": TagLongArray(packed_longs),
        "Entities": TagList(TAG_COMPOUND, []),
        "TileEntities": TagList(TAG_COMPOUND, []),
        "PendingBlockTicks": TagList(TAG_COMPOUND, []),
        "PendingFluidTicks": TagList(TAG_COMPOUND, []),
    }

    root = {
        "MinecraftDataVersion": TagInt(data_version),
        "Version": TagInt(6),
        "SubVersion": TagInt(1),
        "Metadata": {
            "Author": author,
            "Name": name,
            "Description": description,
            "TimeCreated": TagLong(now_ms),
            "TimeModified": TagLong(now_ms),
            "RegionCount": TagInt(1),
            "TotalBlocks": TagInt(len(non_air)),
            "TotalVolume": TagInt(volume),
            "EnclosingSize": {
                "x": TagInt(width),
                "y": TagInt(height),
                "z": TagInt(length),
            },
        },
        "Regions": {
            region_name: region,
        },
    }

    os.makedirs(os.path.dirname(os.path.abspath(out_path)), exist_ok=True)
    raw = encode_nbt("", root)
    with gzip.open(out_path, "wb", compresslevel=6) as gz:
        gz.write(raw)

    return {
        "path": os.path.abspath(out_path),
        "width": width,
        "height": height,
        "length": length,
        "palette_size": len(palette_list),
        "bits_per_block": bits,
        "non_air_count": len(non_air),
        "bytes": os.path.getsize(out_path),
    }


def verify_litematic(path: str) -> Dict[str, Any]:
    with gzip.open(path, "rb") as gz:
        raw = gz.read()
    _, root = decode_nbt(raw)
    if root.get("Version") != 6:
        raise ValueError(f"Expected Litematica Version=6, got {root.get('Version')}")
    regions = root["Regions"]
    if not regions:
        raise ValueError("Litematica file has no regions")
    rname, reg = next(iter(regions.items()))
    size = reg["Size"]
    w, h, l = abs(int(size["x"])), abs(int(size["y"])), abs(int(size["z"]))
    palette = reg["BlockStatePalette"]
    if not palette or palette[0].get("Name") != "minecraft:air":
        raise ValueError("Litematica BlockStatePalette[0] must be minecraft:air")
    palette_strs = []
    for entry in palette:
        b = format_blockstate(entry["Name"], entry.get("Properties", {}))
        _validate_blockstate_syntax(b)
        palette_strs.append(b)
    bits = max(2, math.ceil(math.log2(len(palette_strs))))
    volume = w * h * l
    expected_longs = (volume * bits + 63) // 64
    block_states = reg["BlockStates"]
    if len(block_states) != expected_longs:
        raise ValueError(
            f"Expected {expected_longs} longs in BlockStates, got {len(block_states)}"
        )
    decoded = _unpack_litematica_longs(block_states, volume, bits)
    non_air = 0
    sample: List[str] = []
    for idx in decoded:
        if idx >= len(palette_strs):
            raise ValueError(f"Litematica BlockStates references invalid palette idx {idx}")
        if idx != 0:
            non_air += 1
            if len(sample) < 8:
                b = palette_strs[idx]
                if b not in sample:
                    sample.append(b)
    return {
        "region": rname,
        "width": w,
        "height": h,
        "length": l,
        "palette_size": len(palette_strs),
        "bits_per_block": bits,
        "non_air_count": non_air,
        "sample_blocks": sample,
    }
