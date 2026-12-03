#!/usr/bin/env python3
"""Draws both apps' launcher icons from one set of shapes, so the vector the phone shows and the
512 px store icon cannot drift apart.

  python3 scripts/render_icons.py          # writes everything below
  python3 scripts/render_icons.py --check  # exits 1 if a committed resource differs

Each app gets, on the 108-unit adaptive-icon grid (everything inside the 66-unit safe zone):
- res/drawable/ic_launcher_foreground.xml, the shapes in colour;
- res/drawable/ic_launcher_monochrome.xml, one colour for Android 13 themed icons;
- res/values/colors.xml, ic_launcher_background;
- res/mipmap-anydpi-v26/ic_launcher.xml, the adaptive icon;
- fastlane .../images/icon.png, 512 px, drawn here at 16x and downsampled with Pillow;
- fastlane .../images/featureGraphic.png, 1024x500: the icon, the app's name and one line.

Both sit on OTG Master's purple. OTG Master: the USB-C end of a flash drive. Container Master:
a storage box with a label plate.
"""
import pathlib
import sys

from PIL import Image, ImageDraw

PURPLE = "#6750A4"
DARK, MID, LIGHT, LINES, HOLE = "#3D4247", "#5A6168", "#D7DCE0", "#9AA1A8", "#22262A"

# (x0, y0, x1, y1, corner radius, colour, monochrome role), drawn in order. The role says what the
# themed icon does with the shape: "fill" draws it, "cut" cuts it out of the shape drawn before it,
# None leaves it out.
APPS = {
    "app": {
        "res": "otg-app/src/main/res",
        "store": "fastlane/metadata/android/en-US/images/icon.png",
        "what": "OTG Master's launcher icon: a USB-C flash drive seen from above, plug up, running off the bottom",
        "feature": ("OTG Master", ["Open USB drives on Android,", "encrypted or not. No root needed."]),
        "shapes": [
            (45, 24, 63, 44, 4, LIGHT, "fill"),           # the USB-C plug's metal shell
            (47.5, 33.2, 60.5, 34.8, 0.8, LINES, "cut"),  # its seam
            (33, 40, 75, 128, 9, MID, "fill"),            # the drive's body, past the bottom edge; its collar shows
            (33, 50, 75, 128, 0, DARK, None),             # the body below the collar
            (40, 60, 68, 128, 5, "#464B51", "cut"),       # the grip recess, also past the edge
        ],
    },
    "container-app": {
        "res": "container-app/src/main/res",
        "store": "container-app/fastlane/metadata/android/en-US/images/icon.png",
        "what": "Container Master's launcher icon: a storage box with a label plate",
        "feature": ("Container Master", ["Open containers, archives and", "disk images on your phone."]),
        "shapes": [
            (33, 44, 75, 76, 3, DARK, "fill"),         # box
            (30, 35, 78, 46, 3, MID, "fill"),          # lid
            (48, 39, 60, 42, 1.5, DARK, "cut"),        # handle slot in the lid
            (43, 53, 65, 66, 1.5, LIGHT, None),        # label plate (cut below, with the box)
            (46, 56.5, 62, 58, 0.75, LINES, "fill"),   # label text
            (46, 60.5, 57, 62, 0.75, LINES, "fill"),
        ],
        # The label plate is cut out of the box, not the lid drawn after it.
        "mono": [("fill", (33, 44, 75, 76, 3)), ("cut", (43, 53, 65, 66, 1.5)),
                 ("fill", (30, 35, 78, 46, 3)), ("cut", (48, 39, 60, 42, 1.5)),
                 ("fill", (46, 56.5, 62, 58, 0.75)), ("fill", (46, 60.5, 57, 62, 0.75))],
    },
}


def path(x0, y0, x1, y1, r):
    return (f"M{x0 + r:g},{y0:g} H{x1 - r:g} A{r:g},{r:g} 0 0 1 {x1:g},{y0 + r:g} V{y1 - r:g} "
            f"A{r:g},{r:g} 0 0 1 {x1 - r:g},{y1:g} H{x0 + r:g} A{r:g},{r:g} 0 0 1 {x0:g},{y1 - r:g} "
            f"V{y0 + r:g} A{r:g},{r:g} 0 0 1 {x0 + r:g},{y0:g} Z")


def vector(what, paths):
    body = "\n".join(
        f'    <path\n        android:fillColor="{c}"\n'
        + ('        android:fillType="evenOdd"\n' if eo else "")
        + f'        android:pathData="{d}" />' for c, d, eo in paths)
    return ('<?xml version="1.0" encoding="utf-8"?>\n'
            f"<!-- {what}. Written by scripts/render_icons.py; change it there. -->\n"
            '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
            '    android:width="108dp"\n    android:height="108dp"\n'
            '    android:viewportWidth="108"\n    android:viewportHeight="108">\n'
            f"{body}\n</vector>\n")


def monochrome(app):
    """Each "cut" becomes a hole (even-odd) in the "fill" before it; the result is one colour."""
    steps = app.get("mono") or [(sh[6], sh[:5]) for sh in app["shapes"] if sh[6]]
    out = []
    for role, rect in steps:
        if role == "fill":
            out.append(["#FFFFFFFF", path(*rect), False])
        elif out:
            out[-1][1] += " " + path(*rect)
            out[-1][2] = True
    return [tuple(p) for p in out]


def png(shapes, size=512, scale=16):
    u = size * scale / 108.0
    img = Image.new("RGBA", (size * scale, size * scale), PURPLE)
    d = ImageDraw.Draw(img)
    for x0, y0, x1, y1, r, colour, _ in shapes:
        d.rounded_rectangle([x0 * u, y0 * u, x1 * u, y1 * u], radius=r * u, fill=colour)
    return img.resize((size, size), Image.LANCZOS)


FONT = "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"
FONT_BOLD = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"


def feature(app):
    """1024x500: a dark ground that warms to purple at the foot, the icon, the name and one line."""
    from PIL import ImageFont
    w, h = 1024, 500
    img = Image.new("RGB", (w, h))
    top, foot = (0x12, 0x12, 0x12), (0x33, 0x2A, 0x4B)
    for y in range(h):
        t = max(0.0, (y - 150) / (h - 150))
        img.paste(tuple(round(a + (b - a) * t) for a, b in zip(top, foot)), (0, y, w, y + 1))
    icon = png(app["shapes"], size=200)
    mask = Image.new("L", icon.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, 199, 199], radius=44, fill=255)
    img.paste(icon, (80, 150), mask)
    d = ImageDraw.Draw(img)
    name, lines = app["feature"]
    size = 72
    while ImageFont.truetype(FONT_BOLD, size).getlength(name) > w - 330 - 40:
        size -= 2
    d.text((330, 150), name, font=ImageFont.truetype(FONT_BOLD, size), fill="#FFFFFF")
    for i, line in enumerate(lines):
        d.text((330, 268 + i * 46), line, font=ImageFont.truetype(FONT, 32), fill="#B9B9C3")
    return img


def files(app):
    res = pathlib.Path(app["res"])
    return {
        res / "drawable/ic_launcher_foreground.xml":
            vector(app["what"], [(sh[5], path(*sh[:5]), False) for sh in app["shapes"]]),
        res / "drawable/ic_launcher_monochrome.xml":
            vector(app["what"] + ", in one colour for themed icons", monochrome(app)),
        res / "values/colors.xml":
            '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n'
            "    <!-- Both apps' icons sit on this purple. Written by scripts/render_icons.py. -->\n"
            f'    <color name="ic_launcher_background">{PURPLE}</color>\n</resources>\n',
        res / "mipmap-anydpi-v26/ic_launcher.xml":
            '<?xml version="1.0" encoding="utf-8"?>\n'
            '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
            '    <background android:drawable="@color/ic_launcher_background" />\n'
            '    <foreground android:drawable="@drawable/ic_launcher_foreground" />\n'
            '    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />\n'
            '</adaptive-icon>\n',
    }


def main():
    check = "--check" in sys.argv
    stale = []
    for app in APPS.values():
        for f, text in files(app).items():
            if check:
                if not f.exists() or f.read_text() != text:
                    stale.append(str(f))
            else:
                f.parent.mkdir(parents=True, exist_ok=True)
                f.write_text(text)
        if not check:
            png(app["shapes"]).save(app["store"])
            feature(app).save(str(pathlib.Path(app["store"]).with_name("featureGraphic.png")))
    if stale:
        print("out of date, run scripts/render_icons.py:\n  " + "\n  ".join(stale))
        sys.exit(1)


if __name__ == "__main__":
    main()
