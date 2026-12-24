#!/usr/bin/env python3
"""python wrapped.py [year]  -  photo time lapse per user"""
import datetime, sqlite3, subprocess, sys, tempfile
from pathlib import Path
from PIL import Image, ImageOps

ROOT = Path(__file__).resolve().parent / "data"
SECONDS = 0.25

def photos(user, start, end):
    rows = sqlite3.connect(ROOT / "daily.db").execute(
        "SELECT name FROM uploads WHERE user=? AND day BETWEEN ? AND ? ORDER BY name",
        (user, str(start), str(end))).fetchall()
    return [r[0] for r in rows if r[0].endswith(".jpg")]

def stitch(user, names, out):
    out.parent.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=ROOT) as tmp:
        for i, name in enumerate(names):
            photo = ImageOps.exif_transpose(Image.open(ROOT / "media" / user / name)).convert("RGB")
            ImageOps.pad(photo, (1080, 1920), color="black").save(Path(tmp) / f"{i:05}.jpg", quality=95)
        part = Path(tmp) / "out.mp4"
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-framerate", str(1 / SECONDS), "-i", f"{tmp}/%05d.jpg",
                        "-c:v", "libx264", "-crf", "20", "-r", "30", "-pix_fmt", "yuv420p", str(part)], check=True)
        part.replace(out)

if __name__ == "__main__":
    year = sys.argv[1] if len(sys.argv) > 1 else str(datetime.date.today().year - 1)
    for (user,) in sqlite3.connect(ROOT / "daily.db").execute("SELECT name FROM users").fetchall():
        names = photos(user, f"{year}-01-01", f"{year}-12-31")
        if names:
            out = ROOT / "wrapped" / f"{user}-{year}-all.mp4"
            try:
                stitch(user, names, out)
                print("Done:", out)
            except Exception as e:
                print("Failed for", user, e)
