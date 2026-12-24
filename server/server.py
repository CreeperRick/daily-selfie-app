import base64, re, sqlite3
from pathlib import Path
from fastapi import Depends, FastAPI, Request, HTTPException
from fastapi.responses import FileResponse
import users

ROOT = Path(__file__).parent / "data"
(ROOT / "media").mkdir(parents=True, exist_ok=True)
DB = ROOT / "daily.db"
with sqlite3.connect(DB) as c:
    c.execute("CREATE TABLE IF NOT EXISTS uploads(user TEXT, name TEXT, day TEXT, kind TEXT, PRIMARY KEY(user, name))")
app = FastAPI()

def login(request: Request):
    try:
        raw = request.headers["authorization"].removeprefix("Basic ")
        name, password = base64.b64decode(raw).decode().split(":", 1)
    except Exception:
        raise HTTPException(401)
    if not users.check(name, password):
        raise HTTPException(401)
    return name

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
