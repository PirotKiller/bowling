"""Sanity-check the generated assets: JSON parses, every referenced model /
texture / OBJ exists, and element data obeys Minecraft's model rules."""
import json
import sys

from util import ASSETS, MODID

errors = []
VALID_ANGLES = {-45, -22.5, 0, 22.5, 45}


def ref_path(loc, kind):
    ns, path = loc.split(":", 1) if ":" in loc else ("minecraft", loc)
    if ns != MODID:
        return None
    if kind == "texture":
        return ASSETS / "textures" / (path + ".png")
    if kind == "model":
        return ASSETS / "models" / (path + ".json")
    return ASSETS / path


def check_model(f, m, where):
    for k, v in m.get("textures", {}).items():
        if not v.startswith("#"):
            p = ref_path(v, "texture")
            if p and not p.exists():
                errors.append(f"{where}: texture {k} -> missing {v}")
    if "parent" in m:
        p = ref_path(m["parent"], "model")
        if p and not p.exists():
            errors.append(f"{where}: missing parent {m['parent']}")
    if m.get("loader") == "forge:obj":
        p = ref_path(m["model"], "obj")
        if not p.exists():
            errors.append(f"{where}: missing obj {m['model']}")
        elif not p.with_suffix(".mtl").exists():
            errors.append(f"{where}: missing mtl for {m['model']}")
    if m.get("loader") == "forge:separate_transforms":
        check_model(f, m["base"], where + "[base]")
        for k, sub in m["perspectives"].items():
            check_model(f, sub, where + f"[{k}]")
    for o in m.get("overrides", []):
        p = ref_path(o["model"], "model")
        if p and not p.exists():
            errors.append(f"{where}: override -> missing {o['model']}")
    tex_keys = set(m.get("textures", {}))
    for i, el in enumerate(m.get("elements", [])):
        for c in el["from"] + el["to"]:
            if not -16 <= c <= 32:
                errors.append(f"{where}: element {i} coord {c} outside -16..32")
        r = el.get("rotation")
        if r and r["angle"] not in VALID_ANGLES:
            errors.append(f"{where}: element {i} bad angle {r['angle']}")
        for face, fd in el["faces"].items():
            if any(not 0 <= u <= 16 for u in fd.get("uv", [])):
                errors.append(f"{where}: element {i} {face} uv out of range {fd['uv']}")
            t = fd["texture"]
            if t.startswith("#") and t[1:] not in tex_keys and "parent" not in m and "template" not in where:
                errors.append(f"{where}: element {i} {face} unresolved {t}")


def main():
    n = 0
    for f in sorted(ASSETS.rglob("*.json")):
        n += 1
        rel = f.relative_to(ASSETS).as_posix()
        try:
            data = json.loads(f.read_text(encoding="utf-8"))
        except Exception as e:  # noqa: BLE001
            errors.append(f"{rel}: invalid JSON ({e})")
            continue
        if rel.startswith("models/"):
            check_model(f, data, rel)
        elif rel.startswith("blockstates/"):
            for key, v in data.get("variants", {}).items():
                for vv in v if isinstance(v, list) else [v]:
                    p = ref_path(vv["model"], "model")
                    if p and not p.exists():
                        errors.append(f"{rel}: {key} -> missing {vv['model']}")
            item = ASSETS / "models" / "item" / (f.stem + ".json")
            if not item.exists():
                errors.append(f"{rel}: no item model for block item")
    pngs = list(ASSETS.rglob("*.png"))
    print(f"checked {n} json files, {len(pngs)} textures, "
          f"{len(list(ASSETS.rglob('*.obj')))} obj meshes")
    if errors:
        print("\n".join(errors))
        sys.exit(1)
    print("OK - no problems found")


if __name__ == "__main__":
    main()
