#!/usr/bin/env python3
"""python wrapped.py [year]  -  photo time lapse per user"""
import datetime, sqlite3, subprocess, sys, tempfile
from pathlib import Path
from PIL import Image, ImageOps

ROOT = Path(__file__).resolve().parent / "data"
year = sys.argv[1] if len(sys.argv) > 1 else str(datetime.date.today().year - 1)
SECONDS = 0.25
VF = ("scale=1080:1920:force_original_aspect_ratio=decrease,"
      "pad=1080:1920:(ow-iw)/2:(oh-ih)/2,setsar=1,fps=30,format=yuv420p")
def stitch(user, names):
    with tempfile.TemporaryDirectory(dir=ROOT) as tmp:
        for i, name in enumerate(names):
            photo = ImageOps.exif_transpose(Image.open(ROOT / "media" / user / name)).convert("RGB")
            ImageOps.pad(photo, (1080, 1920), color="black").save(Path(tmp) / f"{i:05}.jpg", quality=95)
        out = ROOT / "wrapped" / f"{user}-{year}-all.mp4"
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-framerate", str(1 / SECONDS), "-i", f"{tmp}/%05d.jpg",
                        "-c:v", "libx264", "-crf", "20", "-r", "30", "-pix_fmt", "yuv420p", str(out)], check=True)
        print("Done:", out)

(ROOT / "wrapped").mkdir(exist_ok=True)
db = sqlite3.connect(ROOT / "daily.db")
for (user,) in db.execute("SELECT name FROM users").fetchall():
    rows = db.execute("SELECT name FROM uploads WHERE user=? AND day LIKE ? ORDER BY name",
                      (user, year + "-%")).fetchall()
    rows = [r[0] for r in rows if r[0].endswith(".jpg")]
    if rows:
        try:
            stitch(user, rows)
        except Exception as e:
            print("Failed for", user, e)
