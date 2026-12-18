
import os, json, sqlite3, uuid, time, re
import httpx
from bs4 import BeautifulSoup
from fastapi import FastAPI, Request, UploadFile, File, HTTPException, Depends
from fastapi.responses import StreamingResponse, FileResponse, JSONResponse
from fastapi.staticfiles import StaticFiles

KEY = os.environ["FEATHERLESS_API_KEY"]
PW = os.environ.get("APP_PASSWORD", "")
BASE = "https://api.featherless.ai/v1"
db = sqlite3.connect("chats.db", check_same_thread=False)
db.row_factory = sqlite3.Row
db.executescript("""
CREATE TABLE IF NOT EXISTS chats(id TEXT PRIMARY KEY, title TEXT, model TEXT, system TEXT,
  messages TEXT, share TEXT, archived INT DEFAULT 0, updated REAL);
CREATE TABLE IF NOT EXISTS files(id TEXT PRIMARY KEY, name TEXT, text TEXT);
""")
app = FastAPI()

def auth(request: Request):
    if PW and request.headers.get("x-password") != PW:
        raise HTTPException(401, "bad password")

H = {"User-Agent": "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 Chrome/120 Safari/537.36"}

@app.get("/api/models", dependencies=[Depends(auth)])
async def models():
    async with httpx.AsyncClient(timeout=30) as c:
        r = await c.get(f"{BASE}/models", headers={"Authorization": f"Bearer {KEY}"})
    return [m["id"] for m in r.json().get("data", [])]

@app.post("/api/chat", dependencies=[Depends(auth)])
async def chat(request: Request):
    b = await request.json()
    msgs = b["messages"]
    if b.get("system"):
        msgs = [{"role": "system", "content": b["system"]}] + msgs
    payload = {"model": b["model"], "messages": msgs, "stream": True,
               "temperature": b.get("temperature", 0.8), "max_tokens": b.get("max_tokens", 2048)}
    async def gen():
        async with httpx.AsyncClient(timeout=None) as c:
            async with c.stream("POST", f"{BASE}/chat/completions", json=payload,
                                headers={"Authorization": f"Bearer {KEY}"}) as r:
                async for line in r.aiter_lines():
                    if line: yield line + "\n\n"
    return StreamingResponse(gen(), media_type="text/event-stream")

@app.get("/api/chats", dependencies=[Depends(auth)])
def list_chats(archived: int = 0, q: str = ""):
    rows = db.execute("SELECT id,title,model,archived,updated FROM chats WHERE archived=? AND (title LIKE ? OR messages LIKE ?) ORDER BY updated DESC",
                      (archived, f"%{q}%", f"%{q}%")).fetchall()
    return [dict(r) for r in rows]

@app.get("/api/chats/{cid}", dependencies=[Depends(auth)])
def get_chat(cid: str):
    r = db.execute("SELECT * FROM chats WHERE id=?", (cid,)).fetchone()
    if not r: raise HTTPException(404)
    d = dict(r); d["messages"] = json.loads(d["messages"]); return d

@app.put("/api/chats/{cid}", dependencies=[Depends(auth)])
async def save_chat(cid: str, request: Request):
    b = await request.json()
    db.execute("INSERT INTO chats(id,title,model,system,messages,updated) VALUES(?,?,?,?,?,?) "
               "ON CONFLICT(id) DO UPDATE SET title=excluded.title, model=excluded.model, system=excluded.system, messages=excluded.messages, updated=excluded.updated",
               (cid, b.get("title", "New chat"), b.get("model"), b.get("system", ""), json.dumps(b["messages"]), time.time()))
    db.commit(); return {"ok": True}

@app.post("/api/chats/{cid}/archive", dependencies=[Depends(auth)])
async def archive(cid: str, request: Request):
    v = int((await request.json()).get("archived", 1))
    db.execute("UPDATE chats SET archived=? WHERE id=?", (v, cid)); db.commit(); return {"ok": True}

@app.delete("/api/chats/{cid}", dependencies=[Depends(auth)])
def delete(cid: str):
    db.execute("DELETE FROM chats WHERE id=?", (cid,)); db.commit(); return {"ok": True}

@app.post("/api/chats/{cid}/share", dependencies=[Depends(auth)])
def share(cid: str):
    t = uuid.uuid4().hex[:12]
    db.execute("UPDATE chats SET share=? WHERE id=?", (t, cid)); db.commit(); return {"url": f"/s/{t}"}

@app.get("/api/shared/{t}")
def shared(t: str):
    r = db.execute("SELECT title,model,messages FROM chats WHERE share=?", (t,)).fetchone()
    if not r: raise HTTPException(404)
    return {"title": r["title"], "model": r["model"], "messages": json.loads(r["messages"])}

@app.get("/s/{t}")
def shared_page(t: str): return FileResponse("static/index.html")

@app.get("/api/export/{cid}", dependencies=[Depends(auth)])
def export(cid: str):
    c = get_chat(cid)
    md = f"# {c['title']}\n\n" + "\n\n".join(f"**{m['role']}**: {m['content']}" for m in c["messages"])
    return JSONResponse({"markdown": md})

@app.post("/api/upload", dependencies=[Depends(auth)])
async def upload(file: UploadFile = File(...)):
    raw = await file.read()
    text = raw.decode("utf-8", errors="replace")[:200000]
    fid = uuid.uuid4().hex
    db.execute("INSERT INTO files VALUES(?,?,?)", (fid, file.filename, text)); db.commit()
    return {"id": fid, "name": file.filename, "text": text}

@app.get("/api/files", dependencies=[Depends(auth)])
def files():
    return [dict(r) for r in db.execute("SELECT id,name,length(text) AS size FROM files")]

@app.get("/api/search", dependencies=[Depends(auth)])
async def search(q: str):
    async with httpx.AsyncClient(timeout=20, headers=H, follow_redirects=True) as c:
        r = await c.post("https://html.duckduckgo.com/html/", data={"q": q})
    soup = BeautifulSoup(r.text, "html.parser"); out = []
    for a in soup.select(".result")[:8]:
        t = a.select_one(".result__a"); s = a.select_one(".result__snippet")
        if t: out.append({"title": t.get_text(strip=True), "url": t.get("href"), "snippet": s.get_text(strip=True) if s else ""})
    return out

@app.get("/api/scrape", dependencies=[Depends(auth)])
async def scrape(url: str):
    async with httpx.AsyncClient(timeout=25, headers=H, follow_redirects=True) as c:
        r = await c.get(url)
    soup = BeautifulSoup(r.text, "html.parser")
    for t in soup(["script", "style", "nav", "footer", "noscript"]): t.decompose()
    text = re.sub(r"\n\s*\n+", "\n\n", soup.get_text("\n"))[:30000]
    return {"url": url, "title": soup.title.string if soup.title else "", "text": text}

app.mount("/", StaticFiles(directory="static", html=True), name="static")
