"""Export a heroine's layer PNGs into the game's own live-rig format.

usage: python3 -I tools/rig/export_rig.py LAYER_DIR OUT_DIR

LAYER_DIR holds full-canvas PNGs (every layer the same size as the original standing
image, already aligned), named by part id: back_hair, body_inner, body_arms_crossed,
face_base, nose, mouth_closed, mouth_talk, mouth_o, mouth_i, eye_{R,L}_{sclera,iris,
highlight_main,lashes_lower,lashes_upper,closed}, brow_{R,L}, hair_side_{R,L},
hair_bangs, headdress_main, arm_R_chin, arm_R_point.

OUT_DIR gets rig.json plus two sets of cropped WebP images:
  full/  every part at full size, for the tapped/zoomed view
  lite/  7 merged layers at half size, for the lobby (breathing + blinking only)

Edit HEAD below for another heroine (pivots are in original-canvas pixels).
"""
import json
import pathlib
import sys

from PIL import Image

HEAD = {
    "headPivot": [808, 692],   # bottom centre of the face, where the neck meets it
    "shoulderR": [470, 790],   # where arm_R hangs from
    "eyeR": [703, 529],
    "eyeL": [896, 462],
    "mouth": [830, 616],
}

# (id, drive, extra) in draw order. drive tells the renderer how the part moves.
FULL = [
    ("back_hair", "hairBack", {}),
    ("body_inner", "body", {}),
    ("body_arms_crossed", "body", {}),
    ("face_base", "head", {}),
    ("nose", "face", {}),
    ("mouth_closed", "mouthClosed", {}),
    # 말할 때 바꿔 끼우는 입 모양 (다문 입 대신 하나씩 보임)
    ("mouth_talk", "mouthShape", {"shape": "talk"}),
    ("mouth_o", "mouthShape", {"shape": "o"}),
    ("mouth_i", "mouthShape", {"shape": "i"}),
    ("eye_R_sclera", "eyeOpen", {}),
    ("eye_R_iris", "iris", {"clip": "eye_R_sclera"}),
    ("eye_R_highlight_main", "iris", {"clip": "eye_R_sclera"}),
    ("eye_R_lashes_lower", "eyeOpen", {}),
    ("eye_R_lashes_upper", "eyeOpen", {}),
    ("eye_R_closed", "eyeClosed", {}),
    ("eye_L_sclera", "eyeOpen", {}),
    ("eye_L_iris", "iris", {"clip": "eye_L_sclera"}),
    ("eye_L_highlight_main", "iris", {"clip": "eye_L_sclera"}),
    ("eye_L_lashes_lower", "eyeOpen", {}),
    ("eye_L_lashes_upper", "eyeOpen", {}),
    ("eye_L_closed", "eyeClosed", {}),
    ("brow_R", "brow", {}),
    ("brow_L", "brow", {}),
    ("hair_side_R", "hairSide", {}),
    ("hair_side_L", "hairSide", {}),
    ("hair_bangs", "bangs", {}),
    ("headdress_main", "bangs", {}),
    ("arm_R_chin", "arm", {"pose": "chin"}),
    ("arm_R_point", "arm", {"pose": "point"}),
]

LITE = [  # (id, drive, merged full ids)
    ("back", "hairBack", ["back_hair"]),
    ("body", "body", ["body_inner", "body_arms_crossed"]),
    ("face", "head", ["face_base", "nose", "mouth_closed"]),
    ("eyes_open", "eyeOpen", ["eye_R_sclera", "eye_R_iris", "eye_R_highlight_main", "eye_R_lashes_lower",
                              "eye_R_lashes_upper", "eye_L_sclera", "eye_L_iris", "eye_L_highlight_main",
                              "eye_L_lashes_lower", "eye_L_lashes_upper"]),
    ("eyes_closed", "eyeClosed", ["eye_R_closed", "eye_L_closed"]),
    ("front", "head", ["brow_R", "brow_L", "hair_side_R", "hair_side_L", "hair_bangs", "headdress_main"]),
    ("arm", "body", ["arm_R_chin"]),
]
LITE_SCALE = 0.5


def crop(img: Image.Image):
    box = img.getchannel("A").point(lambda a: 255 if a > 8 else 0).getbbox()
    if box is None:
        raise SystemExit("empty layer")
    x0, y0, x1, y1 = box
    pad = 2
    x0, y0 = max(0, x0 - pad), max(0, y0 - pad)
    x1, y1 = min(img.width, x1 + pad), min(img.height, y1 + pad)
    return img.crop((x0, y0, x1, y1)), [x0, y0, x1 - x0, y1 - y0]


def main():
    src, out = pathlib.Path(sys.argv[1]), pathlib.Path(sys.argv[2])
    (out / "full").mkdir(parents=True, exist_ok=True)
    (out / "lite").mkdir(parents=True, exist_ok=True)
    layers = {pid: Image.open(src / f"{pid}.png").convert("RGBA") for pid, _, _ in FULL}
    W, H = next(iter(layers.values())).size
    full = []
    for pid, drive, extra in FULL:
        im, (x, y, w, h) = crop(layers[pid])
        im.save(out / "full" / f"{pid}.webp", quality=92, method=6)
        e = {"id": pid, "file": f"full/{pid}.webp", "x": x, "y": y, "w": w, "h": h, "drive": drive}
        if drive == "hairSide" or drive == "bangs":
            e["root"] = [x + w / 2, y + 0.08 * h]
        e.update(extra)
        full.append(e)
    lite = []
    for lid, drive, ids in LITE:
        m = Image.new("RGBA", (W, H))
        for i in ids:
            m.alpha_composite(layers[i])
        m = m.resize((round(W * LITE_SCALE), round(H * LITE_SCALE)), Image.LANCZOS)
        im, (x, y, w, h) = crop(m)
        im.save(out / "lite" / f"{lid}.webp", quality=90, method=6)
        s = 1 / LITE_SCALE
        lite.append({"id": lid, "file": f"lite/{lid}.webp", "x": x * s, "y": y * s, "w": w * s, "h": h * s,
                     "drive": drive})
    rig = {"version": 1, "canvas": [W, H], **HEAD, "poses": ["chin", "point"], "full": full, "lite": lite}
    (out / "rig.json").write_text(json.dumps(rig, ensure_ascii=False, indent=1))
    print(f"{len(full)} full parts, {len(lite)} lite layers -> {out}")


if __name__ == "__main__":
    main()
