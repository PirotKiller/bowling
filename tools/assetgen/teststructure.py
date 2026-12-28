"""Writes the empty GameTest arena (data/bowling/structures/lane.nbt): 5 wide, 6 tall, 27 long."""
import gzip
import struct

from util import ROOT


def _str(s):
    b = s.encode("utf-8")
    return struct.pack(">H", len(b)) + b


def _tag(tag_type, name, payload):
    return bytes([tag_type]) + _str(name) + payload


def _int_list(values):
    return bytes([3]) + struct.pack(">i", len(values)) + b"".join(struct.pack(">i", v) for v in values)


def _compound_list(items):
    return bytes([10]) + struct.pack(">i", len(items)) + b"".join(items)


def generate():
    air = _tag(8, "Name", _str("minecraft:air")) + b"\x00"
    root = (_tag(3, "DataVersion", struct.pack(">i", 3465))
            + _tag(9, "size", _int_list([5, 6, 27]))
            + _tag(9, "palette", _compound_list([air]))
            + _tag(9, "blocks", _compound_list([]))
            + _tag(9, "entities", _compound_list([])))
    data = _tag(10, "", root + b"\x00")
    out = ROOT / "src" / "main" / "resources" / "data" / "bowling" / "structures" / "lane.nbt"
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_bytes(gzip.compress(data))


if __name__ == "__main__":
    generate()
