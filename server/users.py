#!/usr/bin/env python3
"""python users.py add NAME | add-test | remove NAME | list   (add again to change a password)"""
import getpass, hashlib, hmac, os, re, sqlite3, sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent / "data"
ROOT.mkdir(exist_ok=True)

def db():
    c = sqlite3.connect(ROOT / "daily.db")
    c.execute("CREATE TABLE IF NOT EXISTS users(name TEXT PRIMARY KEY, salt BLOB, hash BLOB)")
    return c

def digest(password, salt):
    return hashlib.pbkdf2_hmac("sha256", password.encode(), salt, 300_000)

def set_password(name, password):
    salt = os.urandom(16)
    with db() as c:
        c.execute("UPDATE users SET salt=?, hash=? WHERE name=?", (salt, digest(password, salt), name))

def check(name, password):
    row = db().execute("SELECT salt, hash FROM users WHERE name=?", (name,)).fetchone()
    return bool(row) and hmac.compare_digest(row[1], digest(password, row[0]))

if __name__ == "__main__":
    cmd, name = (sys.argv[1:] + ["", ""])[:2]
    with db() as c:
        if cmd == "add" and re.fullmatch(r"[a-z0-9_-]{1,32}", name):
            password, salt = getpass.getpass(), os.urandom(16)
            if len(password) < 8:
                sys.exit("Use at least 8 characters")
            c.execute("INSERT OR REPLACE INTO users VALUES(?,?,?)", (name, salt, digest(password, salt)))
        elif cmd == "add-test":
            salt = os.urandom(16)
            c.execute("INSERT OR REPLACE INTO users VALUES(?,?,?)", ("test", salt, digest("test1234", salt)))
            print("Created: test / test1234  (remove after testing)")
        elif cmd == "remove":
            c.execute("DELETE FROM users WHERE name=?", (name,))
        elif cmd == "list":
            print(*[r[0] for r in c.execute("SELECT name FROM users")], sep="\n")
        else:
            sys.exit(__doc__)
