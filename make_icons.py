import os, sys
from PIL import Image, ImageDraw
res = sys.argv[1]
logo = Image.open("logo.png").convert("RGBA")
dens = {"mdpi": (48, 108), "hdpi": (72, 162), "xhdpi": (96, 216), "xxhdpi": (144, 324), "xxxhdpi": (192, 432)}
for d, (leg, fg) in dens.items():
    out = os.path.join(res, "mipmap-" + d)
    os.makedirs(out, exist_ok=True)
    sq = logo.resize((leg, leg), Image.LANCZOS)
    sq.save(os.path.join(out, "ic_launcher.png"))
    mask = Image.new("L", (leg * 4, leg * 4), 0)
    ImageDraw.Draw(mask).ellipse((0, 0, leg * 4 - 1, leg * 4 - 1), fill=255)
    mask = mask.resize((leg, leg), Image.LANCZOS)
    rd = Image.new("RGBA", (leg, leg), (0, 0, 0, 0))
    rd.paste(sq, (0, 0), mask)
    rd.save(os.path.join(out, "ic_launcher_round.png"))
    canvas = Image.new("RGBA", (fg, fg), (0, 0, 0, 255))
    inner = int(fg * 0.74)
    canvas.paste(logo.resize((inner, inner), Image.LANCZOS), ((fg - inner) // 2, (fg - inner) // 2))
    canvas.save(os.path.join(out, "ic_launcher_foreground.png"))
v26 = os.path.join(res, "mipmap-anydpi-v26")
os.makedirs(v26, exist_ok=True)
xml = '<?xml version="1.0" encoding="utf-8"?>\n<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n<background android:drawable="@color/ic_launcher_background"/>\n<foreground android:drawable="@mipmap/ic_launcher_foreground"/>\n</adaptive-icon>\n'
for n in ("ic_launcher.xml", "ic_launcher_round.xml"):
    open(os.path.join(v26, n), "w").write(xml)
vals = os.path.join(res, "values")
os.makedirs(vals, exist_ok=True)
open(os.path.join(vals, "ic_launcher_background.xml"), "w").write('<?xml version="1.0" encoding="utf-8"?>\n<resources>\n<color name="ic_launcher_background">#000000</color>\n</resources>\n')
for p in ("drawable/ic_launcher_background.xml", "drawable-v24/ic_launcher_foreground.xml"):
    f = os.path.join(res, p)
    if os.path.exists(f):
        os.remove(f)
print("icons ok")
