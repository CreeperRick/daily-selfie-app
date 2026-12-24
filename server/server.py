import base64, re, sqlite3
from pathlib import Path
from fastapi import Depends, FastAPI, Request, HTTPException
from fastapi.responses import FileResponse
import datetime, threading
import users, wrapped as timelapse

ROOT = Path(__file__).parent / "data"
(ROOT / "media").mkdir(parents=True, exist_ok=True)
DB = ROOT / "daily.db"
with sqlite3.connect(DB) as c:
    c.execute("CREATE TABLE IF NOT EXISTS uploads(user TEXT, name TEXT, day TEXT, kind TEXT, PRIMARY KEY(user, name))")
app = FastAPI()
building = threading.Lock()

def login(request: Request):
    try:
        raw = request.headers["authorization"].removeprefix("Basic ")
        name, password = base64.b64decode(raw).decode().split(":", 1)
    except Exception:
        raise HTTPException(401)
    if not users.check(name, password):
        raise HTTPException(401)
    return name

@app.post("/password")
async def password(request: Request, user: str = Depends(login)):
    new = (await request.body()).decode()
    if not 8 <= len(new) <= 200:
        raise HTTPException(400)
    users.set_password(user, new)
    return {"ok": True}

@app.get("/me")
def me(user: str = Depends(login)):
    return {"user": user}

@app.get("/wrapped/{year}")
def wrapped(year: int, user: str = Depends(login)):
    path = ROOT / "wrapped" / f"{user}-{year}-all.mp4"
    if not path.is_file():
        raise HTTPException(404)
    return FileResponse(path, media_type="video/mp4")

@app.put("/upload/{name}")
async def upload(name: str, request: Request, user: str = Depends(login)):
    if not re.fullmatch(r"\d{4}-\d\d-\d\d_\d{6}\.jpg", name):
        raise HTTPException(400)
    folder = ROOT / "media" / user
    folder.mkdir(exist_ok=True)
    part = folder / (name + ".part")
    size = 0
    with part.open("wb") as f:
        async for chunk in request.stream():
            size += f.write(chunk)
    if size == 0 or size != int(request.headers.get("content-length", size)):
        raise HTTPException(400, "incomplete")
    part.rename(folder / name)
    with sqlite3.connect(DB) as c:
        c.execute("INSERT OR REPLACE INTO uploads VALUES(?,?,?,?)",
                  (user, name, name[:10], "photo"))
    return {"ok": True}

def range_file(user, start, end):
    return ROOT / "wrapped" / f"{user}-{start}_{end}.mp4"

@app.post("/timelapse/{start}/{end}")
def make(start: datetime.date, end: datetime.date, user: str = Depends(login)):
    names = timelapse.photos(user, start, end)
    if not names:
        raise HTTPException(404, "no photos")
    with building:
        timelapse.stitch(user, names, range_file(user, start, end))
    return {"photos": len(names)}

@app.get("/timelapse/{start}/{end}")
def fetch(start: datetime.date, end: datetime.date, user: str = Depends(login)):
    path = range_file(user, start, end)
    if not path.is_file():
        raise HTTPException(404)
    return FileResponse(path, media_type="video/mp4")
