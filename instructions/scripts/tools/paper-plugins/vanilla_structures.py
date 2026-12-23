"""List and inspect MC 26.3 vanilla structure .nbt keys, dimensions, Jigsaw connectors, and containers from the local Loom cache

@tool: vanilla_structures
@scope: paper-plugins
@summary: List and inspect MC 26.3 vanilla structure .nbt keys, dimensions, Jigsaw connectors, and containers from the local Loom cache
@usage: [--prefix <path>] [--inspect] [--limit <n>]
@triggers: vanilla structure,trial_chambers,jigsaw,nbt structure,structure preset
"""

import argparse
import glob
import gzip
import io
import os
import struct
import sys
import zipfile


def read_nbt(data: bytes) -> dict:
    r = io.BytesIO(data)

    def rs() -> str:
        n = struct.unpack(">H", r.read(2))[0]
        return r.read(n).decode("utf-8", "replace")

    def rv(t: int):
        if t == 1:
            return struct.unpack(">b", r.read(1))[0]
        if t == 2:
            return struct.unpack(">h", r.read(2))[0]
        if t == 3:
            return struct.unpack(">i", r.read(4))[0]
        if t == 4:
            return struct.unpack(">q", r.read(8))[0]
        if t == 5:
            return struct.unpack(">f", r.read(4))[0]
        if t == 6:
            return struct.unpack(">d", r.read(8))[0]
        if t == 7:
            n = struct.unpack(">i", r.read(4))[0]
            return r.read(n)
        if t == 8:
            return rs()
        if t == 9:
            et = r.read(1)[0]
            n = struct.unpack(">i", r.read(4))[0]
            return [rv(et) for _ in range(n)]
        if t == 10:
            d = {}
            while True:
                nt_raw = r.read(1)
                if not nt_raw:
                    break
                nt = nt_raw[0]
                if nt == 0:
                    break
                k = rs()
                d[k] = rv(nt)
            return d
        if t == 11:
            n = struct.unpack(">i", r.read(4))[0]
            return list(struct.unpack(f">{n}i", r.read(4 * n)))
        if t == 12:
            n = struct.unpack(">i", r.read(4))[0]
            return list(struct.unpack(f">{n}q", r.read(8 * n)))
        raise ValueError(f"Unknown NBT tag type: {t}")

    root_type = r.read(1)[0]
    rs()
    return rv(root_type)


def find_structure_jar(explicit_jar: str | None) -> str:
    if explicit_jar:
        if os.path.isfile(explicit_jar):
            return explicit_jar
        raise FileNotFoundError(f"JAR not found: {explicit_jar}")

    base = os.path.expandvars(r"%USERPROFILE%\.gradle\caches\fabric-loom")
    patterns = [
        os.path.join(base, "26.3*", "minecraft-common.jar"),
        os.path.join(base, "26.3*", "minecraft-extracted_server.jar"),
        os.path.join(base, "26.3*", "minecraft-client.jar"),
        os.path.join(base, "*", "minecraft-common.jar"),
        os.path.join(base, "*", "minecraft-extracted_server.jar"),
        os.path.join(base, "*", "minecraft-client.jar"),
    ]
    for pat in patterns:
        matches = sorted(glob.glob(pat))
        if matches:
            return matches[-1]
    raise FileNotFoundError(f"No cached Minecraft JAR found under {base}")


def inspect_entry(zf: zipfile.ZipFile, entry_name: str) -> str:
    raw = zf.read(entry_name)
    data = gzip.decompress(raw) if raw[:2] == b"\x1f\x8b" else raw
    root = read_nbt(data)
    pal = root.get("palette") or (root.get("palettes", [[]])[0])
    doors = 0
    mobs = 0
    loot_jg = 0
    containers = 0
    door_tags = set()

    for blk in root.get("blocks", []):
        st = pal[blk["state"]]
        nm = st.get("id") or st.get("Name", "")
        if nm == "minecraft:jigsaw":
            nbt = blk.get("nbt", {})
            jn = str(nbt.get("name", ""))
            jt = str(nbt.get("target", ""))
            if any(x in jn or x in jt for x in ("in_connector", "entrance", "corridor_connector", "hallway", "door")):
                doors += 1
                door_tags.add((jn, jt))
            if "spawner" in jn or "spawner" in jt or "mob" in jn:
                mobs += 1
            if any(x in jn or x in jt for x in ("reward", "chest", "vault", "loot")):
                loot_jg += 1
        elif any(c in nm for c in ("chest", "barrel", "shulker_box", "dispenser", "dropper", "hopper")):
            containers += 1

    key = "minecraft:" + entry_name.removeprefix("data/minecraft/structure/").removesuffix(".nbt")
    sz = root.get("size", [0, 0, 0])
    return (
        f"{key:48s} sz={str(sz):14s} "
        f"doors={doors} mobs={mobs} lootJg={loot_jg} containers={containers} tags={sorted(door_tags)}"
    )


def main() -> int:
    parser = argparse.ArgumentParser(
        description="List and inspect MC 26.3 vanilla structure .nbt files from the local Fabric Loom cache."
    )
    parser.add_argument("--prefix", default="", help="Structure path prefix (e.g. trial_chambers/hallway)")
    parser.add_argument("--inspect", action="store_true", help="Parse NBT to print size, Jigsaw tags, and containers")
    parser.add_argument("--limit", type=int, default=30, help="Max entries to display (default: 30)")
    parser.add_argument("--jar", default=None, help="Explicit Minecraft JAR path")
    args = parser.parse_args()

    try:
        jar_path = find_structure_jar(args.jar)
    except FileNotFoundError as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        return 1

    prefix = args.prefix.lstrip("/").removeprefix("minecraft:")
    zip_prefix = f"data/minecraft/structure/{prefix}"

    with zipfile.ZipFile(jar_path, "r") as zf:
        matches = sorted(
            n for n in zf.namelist()
            if n.startswith(zip_prefix) and n.endswith(".nbt")
        )
        print(f"JAR: {jar_path} | Matches: {len(matches)} (showing up to {args.limit})")
        for name in matches[: max(0, args.limit)]:
            if args.inspect:
                print(inspect_entry(zf, name))
            else:
                print("minecraft:" + name.removeprefix("data/minecraft/structure/").removesuffix(".nbt"))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
