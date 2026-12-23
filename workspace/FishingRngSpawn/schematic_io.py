"""Pure-Python Minecraft NBT, Sponge Schematic v2 (.schem), and Litematica v6 (.litematic) I/O.

Supports MC 1.21+ / 26.3 DataVersion 3955 with zero external dependencies.
- Sponge .schem v2: unsigned LEB128 VarInt BlockData + WEOffset centered on spawn.
- Litematica .litematic v6: LSB-first spanning 64-bit LongArray + BlockStatePalette (air at 0).
- Full round-trip reader & verifier for both formats.
"""
from __future__ import annotations

import gzip
import math
import os
import struct
import time
from typing import Any, Dict, List, Tuple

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
# Blockstate parsing helpers
# ---------------------------------------------------------------------------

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
    if not name.startswith("minecraft:") or len(name) <= len("minecraft:"):
        raise ValueError(f"Invalid block name in palette: {block!r}")
    if " " in name:
        raise ValueError(f"Whitespace in block name: {block!r}")
    for k, v in props.items():
        if not k or not v or " " in k or " " in v:
            raise ValueError(f"Invalid blockstate property {k}={v} in {block!r}")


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

    palette_nbt = {b: TagInt(idx) for idx, b in enumerate(palette_list)}
    root = {
        "Version": TagInt(2),
        "DataVersion": TagInt(data_version),
        "Width": TagShort(width),
        "Height": TagShort(height),
        "Length": TagShort(length),
        "Offset": TagIntArray([min_x + ox, min_y + oy, min_z + oz]),
        "Metadata": {
            "WEOffsetX": TagInt(min_x - sx),
            "WEOffsetY": TagInt(min_y - sy),
            "WEOffsetZ": TagInt(min_z - sz),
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
        raise ValueError(f"Expected Version=2, got {root.get('Version')}")
    w = int(root["Width"])
    h = int(root["Height"])
    l = int(root["Length"])
    palette = root["Palette"]
    if root.get("PaletteMax") != len(palette):
        raise ValueError("PaletteMax does not match Palette length")
    inv_palette: Dict[int, str] = {}
    for bname, idx in palette.items():
        _validate_blockstate_syntax(bname)
        inv_palette[int(idx)] = bname
    if inv_palette.get(0) != "minecraft:air":
        raise ValueError("Palette index 0 must be minecraft:air")

    volume = w * h * l
    decoded = _decode_varint_stream(root["BlockData"], volume)
    non_air = 0
    sample: List[str] = []
    for idx in decoded:
        if idx not in inv_palette:
            raise ValueError(f"BlockData references invalid palette index {idx}")
        if idx != 0:
            non_air += 1
            if len(sample) < 8:
                b = inv_palette[idx]
                if b not in sample:
                    sample.append(b)
    return {
        "width": w,
        "height": h,
        "length": l,
        "palette_size": len(palette),
        "non_air_count": non_air,
        "sample_blocks": sample,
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
    # Convert uint64 -> int64 for NBT TAG_Long_Array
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
    name: str = "Fishing RNG Harbor Spawn",
    author: str = "FishingRngSpawn Builder",
    description: str = "Coastal Archipelago Fishing RNG Spawn Map",
    data_version: int = 3955,
) -> Dict[str, Any]:
    non_air, (min_x, min_y, min_z), (width, height, length) = _compute_bounds(voxels)
    unique_blocks = sorted(set(non_air.values()))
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
            "FishingRngSpawn": region,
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
