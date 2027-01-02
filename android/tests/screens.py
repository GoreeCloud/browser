"""Uses Browser the way a person does: taps what is on screen, types, and looks at the result.

  python3 screens.py --serial emulator-5582 --apk app-x86_64-proof.apk --shots out
Emulator only. It changes settings such as the text size and turns the network off for a moment.
"""
import argparse, base64, hashlib, http.server, json, pathlib, re, subprocess, sys, threading, time, uuid, xml.etree.ElementTree as ET

PACKAGE = "com.goreecloud.browser.proof"
PORT = 8111
results = []
args = None
DENSITY, HEIGHT, EDGE = 2.625, 2400, 2274

STORY = "<!doctype html><meta name=viewport content='width=device-width'><title>Twelve books for a long winter</title><body style='font:20px/1.6 serif;margin:0'>" \
    "<div style='height:240px;background:linear-gradient(#cfe6ff,#1f4f91)'></div><div style='padding:20px'><h1>Twelve books for a long winter</h1>" \
    + "".join(f"<p>Chapter {i}. Snow kept falling, and the kettle was never empty for long. {'The marmot slept.' if i == 9 else ''}</p>" for i in range(1, 40)) + "</div>"
ASK = """<!doctype html><meta name=viewport content='width=device-width'><title>Cedar Loop</title><body style='font:20px sans-serif'><h1>Cedar Loop</h1>
<button style='height:80px;width:90%' onclick="navigator.geolocation.getCurrentPosition(p=>say('here'),e=>say('no '+e.code))">Where am I</button>
<button style='height:80px;width:90%' onclick="say('answer '+confirm('Start the walk now?'))">Start</button>
<a href='/file.bin' style='display:block;height:80px'>Get the map</a><a href='/again' style='display:block;height:80px'>Next page</a>
<select style='height:80px;width:90%' onchange="say('chose '+this.value)"><option>Short<option>Long</select>
<p id=o>waiting</p><script>function say(t){document.title=t;document.getElementById('o').textContent=t}</script>"""
NOTE = """<!doctype html><meta name=viewport content='width=device-width'><title>empty</title><body style='margin:0'><textarea id=t style='width:100%;height:200px;font:20px serif'></textarea>
<div style='height:4000px'></div><script>setInterval(()=>document.title=(t.value||'empty')+' at '+Math.round(scrollY),200)</script>"""
KEY = """<!doctype html><meta name=viewport content='width=device-width'><title>passkey</title><body style='font:20px sans-serif'>
<button style='height:80px;width:90%' onclick="try{navigator.credentials.get({publicKey:{challenge:new Uint8Array(32),timeout:60000}}).then(()=>say('used'),e=>say('refused'))}catch(e){say('refused')}">Continue with a passkey</button>
<script>function say(t){document.title=t+(window.PublicKeyCredential?', offered':', not offered')}</script>"""
# "ads.localhost" is this computer too, so the only thing that can stop it is a list.
SHOP = """<!doctype html><meta name=viewport content='width=device-width'><title>shop</title><h1>Shop</h1><script>function t(x){document.title=x}</script>
<script src="http://ads.localhost:%d/tag.js" onerror="t('ad stopped')"></script><p>Boots</p>""" % PORT
def lib():
    """Two ways websites ask for a shared part: plainly, and with a fingerprint the engine must agree with."""
    inside = pathlib.Path(__file__).parent.parent / "app/src/main/assets/extensions/shield/parts"; where = "code.jquery.com/jquery-3.7.1.min.js"
    part = next(p for p in json.loads((inside / "parts.json").read_text())["parts"] if where in p["at"]); print_ = base64.b64encode(hashlib.sha256((inside / part["file"]).read_bytes()).digest()).decode()
    return f"""<!doctype html><meta name=viewport content='width=device-width'><title>lib</title><h1>Library</h1><script>var got=[]</script>
<script src="https://{where}" onload="got.push('plain '+jQuery.fn.jquery);jQuery=undefined" onerror="got.push('plain failed')"></script>
<script src="https://{where}?2" integrity="sha256-{print_}" crossorigin="anonymous" onload="got.push('checked '+jQuery.fn.jquery)" onerror="got.push('checked failed')"></script>
<script>addEventListener('load',()=>document.title=got.join(', '))</script>"""
PINNED = """<!doctype html><meta name=viewport content='width=device-width'><title>Pinned</title><body style='margin:0;font:20px sans-serif'><p style='margin:0;background:#fc6'>First line of the page</p>
<div style='position:fixed;bottom:0;left:0;right:0;background:#c9f;height:40px'>Pinned to the bottom</div>""" + "".join(f"<p>Line {i}</p>" for i in range(1, 80)) + "<p style='background:#3fd'>Last line of the page</p><p style='height:60px'>"
MAP_NAME = f"Cedar {uuid.uuid4().hex[:10]}.bin"
SIZE, slow = 6_000_000, {"wait": .05, "page": 0}
transfer_ranges = []
transfer_delay = .8
resume_waiting = threading.Event()
resume_release = threading.Event()
resume_release.set()
resume_sent = threading.Event()
wrong_tail = threading.Event()
wrong_tail_sent = threading.Event()
probe_requests = {}
probe_lock = threading.Lock()


def probe_count(path):
    with probe_lock:
        return probe_requests.get(path, 0)


def register_probe(token):
    assert re.fullmatch(r"[0-9a-f]{32}", token)
    paths = f"/startup-probe?{token}", f"/startup-asset?{token}"
    with probe_lock:
        assert not any(p in probe_requests for p in paths)
        probe_requests.update(dict.fromkeys(paths, 0))
    return paths


def remove_probe(*paths):
    with probe_lock:
        for path in paths:
            probe_requests.pop(path, None)


OVER = "position:fixed;left:0;right:0;bottom:0;background:#fff;z-index:9999;padding:20px;font-size:20px"
def notice(kind):
    """A page with something over it. Its title says which button was pressed, and whether the page can scroll."""
    press = lambda what, label, more="": f"<button {more} onclick=\"window.said='{what}';document.getElementById('n').remove();document.body.style.overflow=''\">{label}</button> "
    parts = {
        "maker": f'<div id="n"><div id="onetrust-consent-sdk" style="{OVER}">We value your cookies. {press("yes", "Accept", "id=onetrust-accept-btn-handler")}{press("no", "Reject All", "id=onetrust-reject-all-handler")}</div></div>',
        "stranger": f'<div id="n" style="{OVER}">Wir verwenden Cookies. {press("yes", "Alle akzeptieren")}{press("no", "Alle ablehnen")}</div>',
        "yesonly": f'<div id="n" style="{OVER}">This site uses cookies. {press("yes", "OK")}</div>',
        "pay": f'<div id="n" style="{OVER}">Accept cookies, or read without ads for 4,99 € per month. {press("yes", "Accept")}{press("paid", "Subscribe")}</div>',
        "wall": f'<div id="n" role="dialog" style="{OVER};top:0">Subscribe to continue reading. {press("paid", "Subscribe")}</div>',
        "letter": f'<div id="n" role="dialog" style="{OVER}">Join our newsletter for 10% off. <input type="email"> {press("joined", "Sign up")}{press("closed", "×", "aria-label=Close")}</div>',
        "frame": '<div id="n"><div id="sp_message_container_1"><iframe src="/framed" style="position:fixed;left:0;right:0;bottom:0;width:100%;height:200px;background:#fff;z-index:9999"></iframe></div></div>',
    }
    tell = "setInterval(()=>{const n=document.getElementById('n'),e=n&&(n.querySelector('#onetrust-consent-sdk,iframe')||n);document.title=(window.said||'nothing')+(e&&e.getBoundingClientRect().height>1&&getComputedStyle(e).opacity!=='0'?' there':' gone')+(getComputedStyle(document.body).overflowY==='hidden'?' stuck':' free')},200)"
    return f"<meta name=viewport content='width=device-width'><title>start</title><body style='overflow:hidden'><main><h1>A page</h1>{'<p>Snow kept falling.</p>' * 60}</main>{parts[kind]}<script>{tell}</script>"
FRAMED = "<body>We and our partners use cookies. <button onclick=\"document.title='yes'\">Accept all</button><button onclick=\"parent.postMessage('no','*');parent.said='no'\">Reject all</button>"


class Site(http.server.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, *_): pass

    def do_GET(self):
        route = self.path.split("?", 1)[0]
        if route in ("/identity/fallback.html", "/identity/scenario.js", "/identity/opening.js",
                     "/identity/unanswered.js", "/identity/retry"):
            body = (b"<!doctype html><title>Retry started</title>" if route == "/identity/retry" else
                    (pathlib.Path(__file__).parent / route[1:]).read_bytes())
            self.send_response(200)
            self.send_header("Content-Type", "text/javascript" if route.endswith(".js") else "text/html")
            self.send_header("Cache-Control", "no-store")
            self.send_header("X-Content-Type-Options", "nosniff")
            self.send_header("Content-Security-Policy", "default-src 'none'; script-src 'self'; style-src 'unsafe-inline'; form-action 'none'")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)
            return
        if self.path.startswith(("/startup-probe?", "/startup-asset?")):
            token = self.path.split("?", 1)[1]
            if not re.fullmatch(r"[0-9a-f]{32}", token):
                self.send_error(400); return
            with probe_lock:
                known = self.path in probe_requests
                if known: probe_requests[self.path] += 1
            if not known:
                self.send_error(404); return
            if self.path.startswith("/startup-probe?"):
                body = f"<title>startup pending</title><script src='/startup-asset?{token}'></script>"
            else:
                body = "document.title='startup control loaded'"
            data = body.encode()
            self.send_response(200)
            self.send_header("Content-Type", "application/javascript" if self.path.startswith("/startup-asset?") else "text/html; charset=utf-8")
            self.send_header("Cache-Control", "no-store")
            self.send_header("Content-Length", str(len(data)))
            self.end_headers(); self.wfile.write(data); return
        if self.path in ("/file.bin", "/interrupted.bin"):
            interrupted = self.path == "/interrupted.bin"
            filename = "Ridge map.bin" if interrupted else MAP_NAME
            start = int((re.search(r"bytes=(\d+)-", self.headers.get("Range", "")) or [0, 0])[1])
            if interrupted:
                with probe_lock:
                    transfer_ranges.append(start)
            held = not interrupted and not resume_release.is_set()
            if held:
                resume_waiting.set()
                if not resume_release.wait(30):
                    self.send_error(504)
                    return
            if not interrupted and wrong_tail.is_set() and 0 < start < SIZE - 1:
                # Valid tail of the same file, but it skips one byte of the requested interval.
                start += 1
                wrong_tail_sent.set()
            self.send_response(206 if start else 200)
            for k, v in {"Content-Type": "application/octet-stream", "Content-Length": SIZE - start, "ETag": '"one"', "Accept-Ranges": "bytes",
                         "Content-Disposition": f'attachment; filename="{filename}"', **({"Content-Range": f"bytes {start}-{SIZE - 1}/{SIZE}"} if start else {})}.items():
                self.send_header(k, str(v))
            self.end_headers()
            if held: resume_sent.set()
            try:
                while start < SIZE:
                    n = min(100_000, SIZE - start)
                    self.wfile.write(bytes((start + i) % 251 for i in range(n))); start += n; time.sleep(transfer_delay if interrupted else slow["wait"])
            except OSError:
                pass
            return
        body = {"/transfer": ASK.replace("/file.bin", "/interrupted.bin"), "/story": STORY, "/note": NOTE, "/ask": ASK, "/pinned": PINNED, "/shop": SHOP, "/lib": lib() if self.path.startswith("/lib") else "", "/tag.js": "document.title='ad loaded'", "/list.txt": "# A test list\n0.0.0.0 ads.localhost\n0.0.0.0 tracker.example\n", "/key": KEY, "/slow": STORY, "/again": "<title>Second page</title><h1>Second page</h1>"}.get(self.path.split("?")[0])
        if self.path.startswith("/notice?"): body = notice(self.path.split("?")[1].split("&")[0])
        if self.path == "/framed": body = FRAMED
        if self.path == "/slow": time.sleep(slow["page"])
        self.send_response(200 if body else 404)
        data = (body or "").encode()
        self.send_header("Content-Type", "text/html; charset=utf-8"); self.send_header("Content-Length", str(len(data))); self.end_headers(); self.wfile.write(data)


def adb(*command, binary=False, timeout=120):
    done = subprocess.run(["adb", "-s", args.serial, *command], capture_output=True, timeout=timeout)
    return done.stdout if binary else done.stdout.decode(errors="replace")


def shell(command): return adb("shell", command)


def control(method, **values):
    out = shell(f"content call --uri content://{PACKAGE}.controls --method {method} --arg {base64.b64encode(json.dumps(values).encode()).decode()}")
    found = re.search(r"b64=([A-Za-z0-9+/=]+)", out)
    if not found: raise RuntimeError(f"{method}: {out[-400:]}")
    answer = json.loads(base64.b64decode(found[1]))
    if "error" in answer: raise RuntimeError(f"{method}: {answer['error']}")
    return answer


def check(name, ok, detail=""):
    results.append((name, bool(ok), str(detail)[:600]))
    print(("PASS " if ok else "FAIL ") + name + (f"  [{str(detail)[:600]}]" if detail != "" else ""), flush=True)


def until(test, seconds=25, every=.7):
    end = time.time() + seconds
    while time.time() < end:
        value = test()
        if value: return value
        time.sleep(every)
    return None


class Node:
    def __init__(self, el, parent):
        self.el, self.parent = el, parent
        self.text, self.name = el.get("text", ""), el.get("content-desc", "")
        self.clickable, self.enabled = el.get("clickable") == "true", el.get("enabled") == "true"
        self.box = list(map(int, re.findall(r"-?\d+", el.get("bounds", "[0,0][0,0]"))))
        self.kids = [Node(k, self) for k in el]

    def all(self):
        yield self
        for k in self.kids: yield from k.all()

    def words(self): return " ".join(filter(None, [n.text or n.name for n in self.all()]))


def screen():
    for _ in range(6):
        shell("uiautomator dump /sdcard/w.xml >/dev/null 2>&1")
        text = shell("cat /sdcard/w.xml")
        if "<hierarchy" in text:
            root = Node(ET.fromstring(text[text.index("<hierarchy"):]), None)
            # The emulator's own parts can freeze and cover the app. Browser itself is checked at the end.
            wait = "responding" in text and PACKAGE not in text and find("Wait", root, exact=True)
            if wait: shell(f"input tap {(wait.box[0] + wait.box[2]) // 2} {(wait.box[1] + wait.box[3]) // 2}"); time.sleep(2); continue
            if PACKAGE in text: return root
        time.sleep(1)
    raise RuntimeError("The screen could not be read")


def find(label, root=None, exact=False):
    """The smallest match, because the space around a sheet is also a way to close it."""
    found = [n for n in (root or screen()).all() if any(t and (t == label if exact else label.lower() in t.lower()) for t in (n.text, n.name))]
    return min(found, key=lambda n: (n.box[2] - n.box[0]) * (n.box[3] - n.box[1]) or 1e9, default=None)


def reach(label, exact=False):
    """Scrolls down until it is on screen."""
    for _ in range(12):
        if find(label, exact=exact): return
        shell("input swipe 500 1500 500 700 250"); time.sleep(.8)


def tap(label, exact=False, seconds=12):
    n = until(lambda: find(label, exact=exact), seconds)
    if not n: raise RuntimeError(f"“{label}” is not on screen: {screen().words()[:500]}")
    x, y = (n.box[0] + n.box[2]) // 2, (n.box[1] + n.box[3]) // 2
    shell(f"input tap {x} {y}"); time.sleep(.9)


def seen(label, seconds=15): return until(lambda: find(label), seconds)


def shot(name):
    time.sleep(.6)
    pathlib.Path(args.shots, name + ".png").write_bytes(adb("exec-out", "screencap", "-p", binary=True))


def rows(color):
    """The first and last row of the screen that show this color near the right edge, read from the real pixels."""
    raw = adb("exec-out", "screencap", binary=True)
    wide, tall = int.from_bytes(raw[:4], "little"), int.from_bytes(raw[4:8], "little")
    start = len(raw) - wide * tall * 4
    hit = [y for y in range(tall) if all(abs(a - b) < 12 for a, b in zip(raw[start + (y * wide + wide - 60) * 4:][:3], color))]
    return (hit[0], hit[-1]) if hit else None


def inspect(name, root=None):
    """Everything that can be tapped has a name and is big enough for a finger."""
    bad = []
    for n in (root or screen()).all():
        if not n.clickable or n.el.get("package") != PACKAGE or "gecko" in n.el.get("class", "").lower(): continue
        w, h = (n.box[2] - n.box[0]) / DENSITY, (n.box[3] - n.box[1]) / DENSITY
        if w <= 0 or h <= 0: continue
        if not n.words().strip() and n.box[3] > EDGE: continue  # half of it is still below the edge
        # A row that is cut off by an edge of the screen, or of a list, can't be measured. It counts once it has been scrolled into view.
        if h < 43 and (n.box[1] <= 2 or n.box[3] >= EDGE - 2 or any(up.el.get("scrollable") == "true" and (n.box[1] <= up.box[1] + 2 or n.box[3] >= up.box[3] - 2) for up in above(n))): continue
        if not n.words().strip(): bad.append(f"no name at {n.box}")
        elif h < 43 or w < 24: bad.append(f"{n.words()[:40]!r} is {w:.0f} by {h:.0f}")
    check(f"{name}: every button has a name and room for a finger", not bad, bad[:6])


def above(n):
    while n.parent: n = n.parent; yield n


def keyboard_away():
    if "mInputShown=true" in shell("dumpsys input_method"): shell("input keyevent 4"); time.sleep(.8)


def clear_way():
    """Something else in front would take every tap and every key: a frozen System UI with its hidden notice, or a lock screen.
    It is named, then moved aside. Browser itself is never helped along: a frozen Browser still fails."""
    front = lambda: shell("dumpsys window | grep mCurrentFocus").strip()
    if until(lambda: PACKAGE in front(), 5, 1): return
    print("INFO in front of Browser:", front(), flush=True)
    if "Application Not Responding: com.android.systemui" in front(): shell("kill -9 $(pidof com.android.systemui)")
    shell("wm dismiss-keyguard")
    until(lambda: PACKAGE in front(), 40, 2) or shell(f"am start -W -n {PACKAGE}/com.goreecloud.browser.MainActivity")
    time.sleep(3)


def back(): shell("input keyevent 4"); time.sleep(.8)
def new_tab(): tap("Tabs, "); tap("New tab", exact=True)
def field(label):
    """The place to type, not the words above it."""
    n = until(lambda: next((n for n in screen().all() if n.name == label and "EditText" in (n.el.get("class") or "")), None), 12)
    shell(f"input tap {n.box[2] - 30} {(n.box[1] + n.box[3]) // 2}"); time.sleep(.9)
def hold(label):
    n = until(lambda: find(label, exact=True), 12); x, y = (n.box[0] + n.box[2]) // 2, (n.box[1] + n.box[3]) // 2
    shell(f"input swipe {x} {y} {x} {y} 900"); time.sleep(.9)
def tab(): s = control("status"); return s["tabs"][s["selected"]] if s["selected"] >= 0 else {}
def loaded(url, seconds=40): return until(lambda: (t := tab()) and url in t["url"] and not t["loading"] and (t["title"] or t["problem"]) and t, seconds)


def go(address):
    tap("Search or type an address") if find("Search or type an address") else tap("Change address")
    time.sleep(.6)
    shell("input keyevent KEYCODE_MOVE_END; input keyevent --longpress 67"); shell(f"input text '{address}'"); time.sleep(.4)
    shell("input keyevent 66"); time.sleep(1)


HOME = f"http://localhost:{PORT}"


def setup():
    check("The first start shows setup", seen("Browse anywhere"))
    shot("Setup1"); inspect("Setup 1")
    tap("Set up", exact=True); seen("Make it yours"); shot("Setup2"); inspect("Setup 2")
    check("Startpage is the starting search engine", find("Startpage"))
    tap("Search with Startpage"); seen("Brave Search"); check("The engines can be compared", find("Brave Search") and find("GoreeCloud Search") and find("Until then, Startpage searches")); shot("Engines"); tap("Brave Search")
    check("Another engine can be picked", seen("Search with Brave Search", 5))
    tap("Search with Brave"); tap("Startpage", exact=True)
    tap("Next", exact=True); check("The last step says what is kept", seen("It all stays on this phone")); shot("Setup3"); inspect("Setup 3")
    tap("Start", exact=True); check("Setup ends on Home", seen("Your trail starts here")); shot("HomeFirst"); inspect("Home")
    new_tab(); check("New Tab is a page of its own", seen("Put the places you go most")); shot("NewTabFirst"); inspect("New Tab, the first time")
    check("Setup is not shown again", control("status")["setup"])


def browse():
    go(f"localhost:{PORT}/story")
    check("A typed address opens", loaded("/story"), tab())
    check("The first tip appears", seen("Tip 1 of 4")); shot("PageTip"); inspect("Page with a tip")
    for _ in range(3): tap("Next", exact=True)
    tap("Done", exact=True); check("The tips end", not find("Tip ") and control("status")["tip"] == 4)
    tap("Menu", exact=True); seen("Bring back a tab"); shot("Menu"); inspect("Menu"); tap("Find", exact=True)
    shell("input text marmot"); check("Find in page counts the matches", seen("1 of 1")); shot("Find"); tap("Close find")
    shell("input swipe 500 1500 500 500 250"); time.sleep(1.2)
    here = screen(); check("Both bars step aside while reading", not find("Tabs, ", here) and not find("Change address", here)); shot("Reading")
    shell("input swipe 500 700 500 1300 250"); check("Both bars come back", seen("Tabs, ", 6) and find("Change address")); shot("BarsBack")
    tap("Menu", exact=True); tap("Bookmark", exact=True); check("A page can be bookmarked", control("status")["bookmarks"] == 1)
    tap("Menu", exact=True); tap("Desktop site"); time.sleep(2); tap("Menu", exact=True); check("The desktop site turns on", find("On", exact=True)); back()


def rewind():
    before = len(control("status")["tabs"])
    new_tab(); check("New tab opens from Tabs", seen("Where to?")); go(f"localhost:{PORT}/ask"); loaded("/ask")
    tap("Tabs, "); seen("Awake"); inspect("Tabs"); tap("Close waiting") if find("Close waiting") else tap("Close Cedar Loop")
    check("Closing a tab works", until(lambda: len([t for t in control("status")["tabs"] if t["url"]]) == before, 6))
    tap("Rewind. Bring back"); check("The closed tab is in Rewind", seen("You closed Cedar Loop")); inspect("Rewind")
    tap("You closed Cedar Loop"); check("Rewind brings it back", loaded("/ask"), tab())


def questions():
    tap("Where am I"); check("A site must ask for the location", seen("Share where you are with localhost?")); shot("Permission"); inspect("Location question")
    tap("Don’t share"); check("No means no", until(lambda: tab()["title"] == "no 1", 8), tab()["title"])
    tap("Start", exact=True); check("A page's question is shown", seen("Start the walk now?")); shot("Question"); tap("OK", exact=True)
    check("The page gets the answer", until(lambda: tab()["title"] == "answer true", 8), tab()["title"])
    control("open", url=f"{HOME}/key"); loaded("/key"); tap("Continue with a passkey"); check("A website never waits for a passkey", until(lambda: tab()["title"] == "refused, not offered", 5), tab()["title"]); control("close", index=control("status")["selected"]); loaded("/ask")
    link = find("Next page", exact=True); print("INFO", sorted({n.el.get("class") or "" for n in screen().all()}))
    shell(f"input tap {link.box[0] + 200} {link.box[1] + int(120 * DENSITY)}"); check("A list opens as a sheet", seen("Pick one")); tap("Long", exact=True); check("The choice arrives", until(lambda: tab()["title"] == "chose Long", 8), tab()["title"])


def map_bytes(pending):
    """Read exactly one file belonging to this emulator run, never an older copy."""
    if not args.serial.startswith("emulator-") or shell("getprop ro.kernel.qemu").strip() != "1":
        raise RuntimeError("Download fixtures require an emulator")
    if not re.fullmatch(r"Cedar [0-9a-f]{10}\.bin", MAP_NAME):
        raise RuntimeError("Unexpected fixture name")
    name = (".pending-*-" if pending else "") + f"'{MAP_NAME}'"
    command = f'set -- /sdcard/Download/{name}; [ "$#" = 1 ] && [ -f "$1" ] && [ ! -L "$1" ] && cat "$1"'
    result = subprocess.run(["adb", "-s", args.serial, "exec-out", command], capture_output=True, timeout=20)
    if result.returncode or result.stderr or not result.stdout:
        raise RuntimeError("Could not read one fixture file")
    return result.stdout


def downloads():
    slow["wait"] = .8
    tap("Get the map"); check("A download asks first", seen(f"Save {MAP_NAME}?")); shot("Save"); tap("Save", exact=True)
    check("It shows how far it is", seen("%")); tap("Pause", exact=True)
    paused = until(lambda: (d := control("status")["downloads"][0])["state"] == "Paused" and d, 8); time.sleep(2)
    check("Pause stops it", paused and control("status")["downloads"][0]["done"] - paused["done"] < 400_000, paused)
    expected = (bytes(range(251)) * (SIZE // 251 + 1))[:SIZE]
    before = map_bytes(pending=True)
    settled = control("status")["downloads"][0]
    check("Paused bytes match the fixture up to the recorded offset",
          settled["state"] == "Paused" and settled["name"] == MAP_NAME and 0 < len(before) == settled["done"] < SIZE
          and before == expected[:len(before)], len(before))
    # Hold the response headers until the user has paused the new attempt.
    resume_waiting.clear()
    resume_sent.clear()
    resume_release.clear()
    try:
        tap("Resume", exact=True)
        if not resume_waiting.wait(15):
            raise RuntimeError("The resume request never reached the fixture")
        tap("Pause", exact=True)
        frozen = until(lambda: (d := control("status")["downloads"][0])["state"] == "Paused" and d, 8)
        check("Pause takes effect while the resume response is pending", frozen)
    finally:
        resume_release.set()
    check("The fixture sent the delayed response", resume_sent.wait(10))
    time.sleep(2)
    after = control("status")["downloads"][0]
    check("A late response cannot restart a paused download",
          frozen and after["state"] == "Paused" and after["done"] == frozen["done"], after)
    check("A late response preserves the paused bytes", map_bytes(pending=True) == before)
    wrong_tail_sent.clear()
    wrong_tail.set()
    try:
        tap("Resume", exact=True)
        check("The fixture received a partial request", wrong_tail_sent.wait(10))
        rejected = until(lambda: (d := control("status")["downloads"][0])["state"] == "Stopped" and d, 12)
        check("A mismatched range leaves the partial download at its saved offset",
              rejected and frozen and rejected["done"] == frozen["done"], rejected)
        preserved = map_bytes(pending=True)
        check("Rejection preserves every byte before retry", preserved == before, len(preserved))
    finally:
        wrong_tail.clear()
    slow["wait"] = .01; tap("Resume", exact=True)
    check("Resume finishes it", until(lambda: control("status")["downloads"][0]["state"] == "Done", 40), control("status")["downloads"])
    saved = map_bytes(pending=False)
    check("The saved file is complete and right", saved == expected, len(saved))
    back()


def passkey_focus():
    return f"{PACKAGE}/com.goreecloud.browser.PasskeyProof" in shell("dumpsys window | grep mCurrentFocus")


def passkey_screen():
    """Read only a new hierarchy from this invocation, never a shared file on the device."""
    if not passkey_focus():
        return None
    result = subprocess.run(["adb", "-s", args.serial, "exec-out", "uiautomator", "dump", "/dev/tty"],
                            capture_output=True, timeout=20)
    xml = result.stdout
    start, end = xml.find(b"<hierarchy"), xml.find(b"</hierarchy>")
    if result.returncode or start < 0 or end < start or not passkey_focus():
        return None
    try:
        tree = ET.fromstring(xml[start:end + len(b"</hierarchy>")])
    except ET.ParseError:
        return None
    if tree.tag != "hierarchy" or not len(tree) or "text" in tree.attrib or "content-desc" in tree.attrib:
        return None
    if any(n.tag != "node" or n.get("package") != PACKAGE for n in tree.iter() if n is not tree):
        return None
    return Node(tree, None)


def passkey_words(root):
    """Check both fields, even when a visible title has an accessibility label."""
    return " ".join(value for node in root.all() for value in (node.text, node.name) if value)


def passkeys():
    """Drive the isolated Compose simulation, never a credential provider."""
    if shell("getprop ro.kernel.qemu").strip() != "1":
        raise RuntimeError("Passkey scenarios require an emulator")
    control("passkeys")
    site = "identity.example.test"

    def visible(label):
        root = passkey_screen()
        if root:
            return next((n for n in root.all() if n.el.get("package") == PACKAGE and
                         label in (n.text, n.name) and n.enabled), None)

    def expect(title, *copy, hidden=True):
        def ready():
            root = passkey_screen()
            return root if root and find(title, root, exact=True) else None
        root = until(ready, 20)
        if not root:
            raise RuntimeError(f"Missing passkey screen: {title}")
        words = passkey_words(root)
        check("Passkeys: " + title, all(part in words for part in copy) and
              (not hidden or not any(part in words.lower() for part in ("alex", "sam", "@example.test"))))

    def press(label):
        node = until(lambda: visible(label), 12)
        if not node or not passkey_focus():
            raise RuntimeError(f"Passkey action unavailable: {label}")
        left, top, right, bottom = node.box
        if right <= left or bottom <= top:
            raise RuntimeError(f"Empty passkey target: {label}")
        shell(f"input tap {(left + right) // 2} {(top + bottom) // 2}")
        time.sleep(.5)

    def interrupt():
        # Relaunching the singleTask main activity would discard the proof above it.
        shell("am start -W -a android.settings.SETTINGS")
        if "com.android.settings" not in shell("dumpsys window | grep mCurrentFocus"):
            raise RuntimeError("Settings did not take focus")
        back()
        if not until(passkey_focus, 8):
            raise RuntimeError("Passkey proof did not regain focus")

    expect("Passkey simulation", "Manage passkeys")
    press("Use a passkey")
    expect("Use a passkey?", site)
    shot("Passkey-use")
    press("Unlock to choose")
    expect("Verify on this phone", site)
    press("Simulate verification")
    expect("Choose an account", site, "alex@example.test", "sam@example.test", hidden=False)
    press("Alex")
    expect("Sign in as Alex?", site, "alex@example.test", hidden=False)
    press("Choose another account")
    press("Sam")
    expect("Sign in as Sam?", site, "sam@example.test", hidden=False)
    press("Use passkey")
    expect("Back to Identity", "sent nothing")
    press("All scenarios")
    press("Save a passkey")
    expect("Save a passkey?", site, "on this phone only", "lose your phone", hidden=False)
    press("Save on this phone")
    expect("Verify on this phone", site)
    press("Simulate verification")
    expect("Passkey preview complete", "confirmation", "No key was created")
    press("All scenarios")
    for option, title in (("No saved passkey", "No passkey here"), ("Request ended", "Request ended"),
                          ("Site mismatch", "Request blocked")):
        press(option)
        expect(title, "Return to Identity")
        press("Return to Identity")
        expect("GoreeCloud Identity", "Use a password")
        press("All scenarios")

    press("Use a passkey")
    press("Unlock to choose")
    press("Simulate verification")
    press("Sam")
    expect("Sign in as Sam?", site, hidden=False)
    interrupt()
    expect("Request ended", "Return to Identity")
    press("Return to Identity")
    press("Continue with a passkey")
    expect("Use a passkey?", site)
    press("Cancel")
    press("Use a password")
    expect("Password sign-in", "never asks for a password")
    press("All scenarios")
    for scenario, start in (("Use a passkey", "Unlock to choose"), ("Save a passkey", "Save on this phone")):
        press(scenario)
        press(start)
        expect("Verify on this phone", site)
        interrupt()
        expect("Request ended", "Return to Identity")
        press("Return to Identity")
        press("All scenarios")

    press("Use a passkey")
    press("Unlock to choose")
    press("Simulate verification")
    expect("Choose an account", site, "sam@example.test", hidden=False)
    interrupt()
    expect("Request ended", "Return to Identity")
    press("Return to Identity")
    press("All scenarios")

    press("Dark mode")
    press("Manage passkeys")
    expect("Your passkeys", "Unlock passkeys")
    press("Unlock passkeys")
    expect("Verify on this phone")
    interrupt()
    expect("Your passkeys", "Unlock passkeys")
    press("Unlock passkeys")
    expect("Verify on this phone")
    press("Simulate verification")
    expect("On this phone", site, "alex@example.test", hidden=False)
    interrupt()
    expect("Your passkeys", "Unlock passkeys")
    press("Unlock passkeys")
    expect("Verify on this phone")
    press("Simulate verification")
    expect("On this phone", site, "alex@example.test", hidden=False)
    press("Alex")
    expect("Alex’s passkey", site, "alex@example.test", hidden=False)
    shot("Passkey-detail-dark")
    interrupt()
    expect("Your passkeys", "Unlock passkeys")
    press("Unlock passkeys")
    press("Cancel")
    expect("Your passkeys", "Unlock passkeys")
    press("Close simulation")
    press("Exit simulation")


def identity_fallback():
    for mode in ("get", "create", "silent"):
        url = f"{HOME}/identity/fallback.html?{mode}"
        try:
            control("open", url=url, private=mode == "create")
            loaded(url)
            if not until(lambda: tab().get("title") == "Fixture ready", 5):
                raise RuntimeError("Identity fixture failed to load")
            tap("Try a passkey")
            if mode == "silent":
                check("Identity recovers from silence", until(lambda: tab().get("title") == "Retry available", 12))
                tap("Try a passkey")
                check("A second press restarts Identity", until(lambda: tab().get("title") == "Retry started", 8))
            else:
                check(f"Identity recovers after {mode}", until(lambda: tab().get("title") == "Refused", 4))
                tap("Use password")
                check(f"Password option works after {mode}", until(lambda: tab().get("title") == "Password available", 5))
        finally:
            state = control("status")
            index = state["selected"]
            if index >= 0 and state["tabs"][index]["url"] in (url, HOME + "/identity/retry"):
                control("close", index=index)


def private():
    visits = control("status")["visits"]
    tap("Menu", exact=True); tap("New private tab"); check("A private tab says what it does", seen("No trail here")); inspect("Private")
    black = adb("exec-out", "screencap", "-p", binary=True)
    check("Private tabs stay out of screenshots", len(black) < 60_000, len(black))
    control("settings", privateScreenshots=True); time.sleep(1); shot("Private")
    control("settings", privateScreenshots=False)
    tap("Search privately"); time.sleep(1); shell(f"input text 'localhost:{PORT}/again'"); shell("input keyevent 66"); loaded("/again")
    check("Private pages leave no trail", control("status")["visits"] == visits)
    tap("Tabs, "); check("Private tabs have their own list", seen("Private, 1")); tap("Close all", exact=True); check("Closing private tabs asks first", seen("Close all private tabs?")); tap("Close 1 tab", exact=True)
    check("Closing them leaves nothing", not any(t["private"] for t in control("status")["tabs"]))
    tap("Rewind. Bring back"); check("Rewind never saw it", not find("Second page")); back()


def broken():
    control("open", url="https://expired.badssl.com/")
    check("A bad certificate is refused", seen("can’t prove who it is", 40), tab()); shot("Certificate"); inspect("Certificate")
    tap("Go back"); time.sleep(1)
    control("open", url="https://nothing-here.invalid/"); check("A missing site is explained", seen("There’s no site here", 40), tab()); shot("Missing")
    shell("svc wifi disable; svc data disable"); time.sleep(5)
    control("open", url="https://example.com/"); check("No internet is explained", seen("No internet right now", 30), tab()); shot("Offline"); inspect("Offline")
    shell("svc wifi enable; svc data enable"); check("The page opens by itself when the internet returns", until(lambda: "Example" in tab()["title"], 60), tab())
    check("A real site is marked secure", tab()["secure"])


def trackers():
    control("open", url="https://www.theguardian.com/international"); loaded("theguardian", 60)
    check("Trackers are blocked and counted", until(lambda: tab()["blocked"] > 0, 60), tab())
    tap("trackers blocked here"); check("The list names them", seen("Blocked on this page")); shot("Blocked"); inspect("Blocked"); tap("Close", exact=True)


def transfer_status():
    return next(d for d in control("status")["downloads"] if d["name"] == "Ridge map.bin")


def ranges():
    with probe_lock:
        return list(transfer_ranges)


def start_transfer():
    global transfer_delay
    transfer_delay = .8
    with probe_lock:
        transfer_ranges.clear()
    control("open", url=HOME + "/transfer")
    loaded("/transfer")
    tap("Get the map")
    if not seen("Save Ridge map.bin?"):
        raise RuntimeError("Missing transfer prompt")
    tap("Save", exact=True)
    check("The transfer starts before interruption", until(lambda: transfer_status()["done"] > 0, 15))
    tap("Pause", exact=True)
    tap("Resume", exact=True)
    check("A range request is active before interruption",
          until(lambda: len(ranges()) == 2 and ranges()[1] > 0
                and transfer_status()["state"] == "Running"
                and transfer_status()["done"] > ranges()[1], 15))


def finish_transfer():
    global transfer_delay
    check("Reconnecting does not restart the transfer",
          transfer_status()["state"] == "Stopped" and len(ranges()) == 2)
    tap("Menu", exact=True)
    reach("Downloads")
    tap("Downloads")
    offset = transfer_status()["done"]
    transfer_delay = .01
    tap("Resume", exact=True)
    check("Manual resume requests the stopped offset",
          until(lambda: len(ranges()) == 3 and ranges()[-1] == offset and offset > 0, 12))
    check("The interrupted transfer finishes", until(lambda: transfer_status()["state"] == "Done", 40))
    saved = adb("exec-out", "cat '/sdcard/Download/Ridge map.bin'", binary=True)
    check("The interrupted download matches every byte",
          saved == (bytes(range(251)) * (SIZE // 251 + 1))[:SIZE], len(saved))
    back()


def interrupted_navigation(epoch):
    """Witness each tab's requests before recovery, after recovery and on explicit retry."""
    down = until(lambda: (s := control("status"))["opened"] >= 0
                 and not s["ready"] and not s["shield"]["up"], 20, .25)
    check("Live disconnect revokes browser readiness", down)
    if not down:
        raise RuntimeError("No observed interruption")
    check("Loss stops the active transfer", until(lambda: transfer_status()["state"] == "Stopped", 8))
    tap("Resume", exact=True)
    offset = transfer_status()["done"]
    time.sleep(1)
    check("Resume during interruption sends no request and makes no progress",
          transfer_status()["state"] == "Stopped" and transfer_status()["done"] == offset
          and len(ranges()) == 2)
    back()
    probes = [register_probe(uuid.uuid4().hex) for _ in range(2)]
    def quiet():
        return all(probe_count(path) == 0 for pair in probes for path in pair)
    try:
        for private, (page, _) in zip((False, True), probes):
            control("open", url=HOME + page, private=private)
            t = tab()
            check(("Private" if private else "Regular") + " navigation waits for manual retry",
                  t["url"] == HOME + page and t["private"] == private
                  and not t["live"] and not t["placed"] and "Protection isn’t ready" in t["problem"])
        time.sleep(1)
        state = control("status")
        check("Neither page nor asset arrived during the interruption",
              not state["ready"] and not state["shield"]["up"] and quiet())
        control("shield", releaseRules=True)
        recovered = until(lambda: (s := control("status"))["ready"] and s["shield"]["up"]
                          and s["shield"]["readyConnection"] > epoch, 30, .25)
        check("A fresh rule acknowledgement restores native readiness", recovered)
        if not recovered:
            raise RuntimeError("No fresh acknowledgement")
        time.sleep(1)
        check("Reconnection did not replay either navigation", quiet())
        for page, asset in probes:
            tabs = control("status")["tabs"]
            index = next(i for i, t in enumerate(tabs) if t["url"] == HOME + page)
            control("select", index=index)
            t = tab()
            check("Selection alone does not retry the " + ("private" if t["private"] else "regular") + " page",
                  not t["live"] and probe_count(page) == probe_count(asset) == 0)
            control("retry")
            check(("Private" if t["private"] else "Regular") + " retry loads both page and asset",
                  until(lambda: probe_count(page) > 0 and probe_count(asset) > 0
                        and tab().get("title") == "startup control loaded", 35, .5))
    finally:
        try:
            urls = {HOME + page for page, _ in probes}
            tabs = control("status")["tabs"]
            for index in reversed(range(len(tabs))):
                if tabs[index]["url"] in urls:
                    control("close", index=index)
        finally:
            for pair in probes:
                remove_probe(*pair)


def shield():
    """Ad blocker, clean links, sites left out, and Local copies from GoreeCloud Labs."""
    s = lambda: control("status")["shield"]; lists = lambda: {l["id"]: l for l in s()["lists"]}; title = lambda want, seconds=20: until(lambda: want in tab().get("title", ""), seconds, .5)
    go_ = lambda path, **k: (control("open", url=f"{HOME}/{path}", **k), loaded(f"/{path}"))
    check("Protection is running, with both lists from inside", s()["up"] and lists()["stevenblack"]["count"] > 50000 and lists()["oisd"]["count"] > 100000, s())
    go_("shop?1"); check("Without a rule for it, the test ad loads", title("ad loaded"), tab()["title"])
    # Settings, Protection, Ads and trackers, Add a list
    tap("Menu", exact=True); tap("Settings", exact=True); tap("Find a setting"); shell("input text protection"); time.sleep(1); keyboard_away(); tap("Protection", exact=True); check("Protection opens", seen("Something not working?")); shot("Protection-real"); inspect("Protection")
    tap("Ads and trackers", exact=True); seen("Block ads and trackers"); shot("Ads-real"); reach("Add a list"); tap("Add a list", exact=True); check("A list can be added", seen("Browser reads lists of names")); inspect("Add a list")
    tap("https://"); shell(f"input text http://localhost:{PORT}/list.txt"); time.sleep(.6); shot("AddList"); keyboard_away(); tap("Add it", exact=True)
    own = until(lambda: next((l for i, l in lists().items() if i.startswith("own-") and l["count"] > 0), None), 20); check("The new list is read", own and own["count"] == 2, lists()); check("And shown", seen("Updated today")); shot("AdsOwn"); inspect("Ads and trackers"); back(); back(); back(); back() if not find("Menu", exact=True) else None
    before = s()["stopped"]; go_("shop?2"); check("The ad is stopped", title("ad stopped"), tab()["title"]); check("The page counts it", until(lambda: tab()["blocked"] == 1, 8), tab()); check("So does the week", until(lambda: s()["stopped"] == before + 1, 8), (before, s()["stopped"]))
    tap("ads and trackers blocked here"); check("The page names it", seen("ads.localhost")); shot("BlockedOne"); inspect("Blocked on this page"); tap("Something not working?"); check("One tap leaves this site out", title("ad loaded"), (tab()["title"], s()["free"])); check("And is remembered", s()["free"] == ["localhost"], s()["free"])
    control("shield", guard="localhost"); check("Protected again, the ad is stopped", title("ad stopped"), tab()["title"])
    before = s()["stopped"]; go_("shop?3", private=True); check("Private tabs are protected too", title("ad stopped"), tab()["title"]); time.sleep(1); check("But they are not counted", s()["stopped"] == before, (before, s()["stopped"])); control("close", index=control("status")["selected"])
    control("open", url=f"{HOME}/shop?4&utm_source=mail&fbclid=1&id=7"); loaded("/shop?4"); check("A link is cleaned before the page sees it", tab()["url"].endswith("/shop?4&id=7"), tab()["url"]); check("And counted", until(lambda: s()["cleaned"] >= 1, 8), s()["cleaned"])
    start_transfer()
    # The phone may end the engine's helper at any time.
    # Every page and helper has a process of the same name, so all of them go at once.
    epoch = s()["readyConnection"]
    check("Protection acknowledged rules before the interruption", epoch > 0, epoch)
    def child_pids():
        table = subprocess.run(["adb", "-s", args.serial, "shell", "ps -A -o PID,NAME"],
                               capture_output=True, timeout=15, check=True).stdout.decode()
        if not table.splitlines() or table.splitlines()[0].split() != ["PID", "NAME"]:
            raise RuntimeError("Could not read the Android process table")
        return {l.split()[0] for l in table.splitlines()[1:]
                if PACKAGE in l and "GeckoChildProc" in l and l.split()[0].isdigit()}
    control("shield", holdNextRules=True)
    try:
        kids = child_pids()
        check("The helper processes were found", bool(kids), sorted(kids))
        if kids:
            killed = subprocess.run(["adb", "-s", args.serial, "shell", "kill -9 " + " ".join(sorted(kids))],
                                    capture_output=True, timeout=15)
            check("The phone accepts the process termination", killed.returncode == 0,
                  killed.stderr.decode(errors="replace"))
            check("The phone ends the helper processes", until(lambda: kids.isdisjoint(child_pids()), 8, .2), sorted(kids))
        interrupted_navigation(epoch)
    finally:
        control("shield", releaseRules=True)
    # A new port can reconnect between polls. Require a new acknowledged connection,
    # not merely an existing true 'up' flag or observation of a brief false value.
    check("Protection comes back with rules acknowledged on a new connection",
          until(lambda: s()["readyConnection"] > epoch, 25, .2))
    go_("shop?5"); check("And stops ads again", title("ad stopped"), tab()["title"])
    finish_transfer()
    control("shield", refresh=True); fresh = until(lambda: all(lists()[i]["checked"] > 0 or lists()[i]["problem"] for i in ("stevenblack", "oisd")), 150, 3)
    check("Steven Black is compared with its maker's", lists()["stevenblack"]["checked"] > 0 and lists()["stevenblack"]["count"] > 50000, lists()["stevenblack"]); print("INFO OISD", lists()["oisd"], flush=True); check("OISD is compared, or its older copy stays", fresh and lists()["oisd"]["count"] > 100000, lists()["oisd"])
    restart(); check("Lists survive a restart", until(lambda: lists()["stevenblack"]["checked"] > 0 and any(i.startswith("own-") for i in lists()), 15), lists()); go_("shop?6"); check("And still stop ads", title("ad stopped"), tab()["title"]); print("INFO start", [l.split("Browser : ")[-1] for l in shell("logcat -d -s Browser:I").splitlines() if " after " in l or "waited" in l][-4:], flush=True)
    # The very first page after a sudden stop is protected too: it never opens before the lists are there.
    first = []
    for i in range(3):
        shell(f"am force-stop {PACKAGE}"); shell(f"am start -W -n {PACKAGE}/com.goreecloud.browser.MainActivity -a android.intent.action.VIEW -d '{HOME}/shop?first{i}'"); first.append(until(lambda: f"first{i}" in tab().get("url", "") and tab()["title"].startswith("ad ") and tab()["title"], 40))
    check("Even the first page after a start is protected", first == ["ad stopped"] * 3, first)
    # GoreeCloud Labs: nothing is on by itself.
    tap("Menu", exact=True); tap("Settings", exact=True); reach("Something new to try"); check("Labs shows that there is something new", find("Something new to try")); tap("GoreeCloud Labs", exact=True); seen("Local copies"); check("Every experiment starts off", find("Off", exact=True) and not find("Turn all of them off")); shot("Labs-real"); inspect("GoreeCloud Labs")
    tap("Local copies"); reach("Turn all of them off"); check("One tap turns it on", find("Turn all of them off")); shot("LabsOn"); shell("input swipe 500 700 500 1500 250"); time.sleep(1); tap("How it works"); check("It explains itself", seen("Many websites load the same parts")); shot("Local-real"); inspect("Local copies"); reach("What is kept"); tap("What is kept", exact=True); check("Every part is listed", seen("angular 1.8.3")); shot("Parts"); inspect("What is kept"); back(); back(); back(); back() if not find("Menu", exact=True) else None
    kept = s()["kept"]; shell("svc wifi disable; svc data disable"); time.sleep(5); go_("lib?1"); check("Shared parts work without any internet", title("plain 3.7.1"), tab()["title"]); check("Also when the page checks their fingerprint", title("checked 3.7.1", 5), tab()["title"]); check("They are counted", until(lambda: s()["kept"] >= kept + 1, 8), (kept, s()["kept"])); shell("svc wifi enable; svc data enable"); time.sleep(8)
    control("shield", local=False, drop=True); check("An own list can be removed", until(lambda: not any(i.startswith("own-") for i in lists()), 8), lists()); go_("shop?7"); check("Then its addresses load again", title("ad loaded"), tab()["title"])


def startup_gate():
    """A real loopback server witnesses denial, timeout, retry and positive control."""
    prior = control("status")
    old = json.loads(prior["options"])
    control("settings", ready=True, tip=0)
    page, asset = register_probe(uuid.uuid4().hex)
    try:
        control("options", **{**old, "holdShield": True})
        shell(f"am force-stop {PACKAGE}")
        shell(f"am start -W -n {PACKAGE}/com.goreecloud.browser.MainActivity -a android.intent.action.VIEW -d '{HOME}{page}'")
        waiting = until(lambda: (s := control("status"))["shield"]["startupFailed"] and s, 35, .5)
        check("Withheld rules reach the startup timeout", waiting is not None)
        if waiting is None:
            raise RuntimeError("Startup did not reach the injected failure")
        selected = waiting["tabs"][waiting["selected"]] if waiting["selected"] >= 0 else {}
        check("Startup timeout does not release the pending page",
              not waiting["ready"] and waiting["opened"] == -1 and not waiting["shield"]["up"]
              and page in selected.get("url", "") and not selected.get("placed"))
        check("No main-page or subresource request reached the server before timeout",
              probe_count(page) == probe_count(asset) == 0)
        clear_way()
        check("Startup failure explains why the page was not opened", seen("Protection isn’t ready"))
        check("A first-use tip does not cover the startup failure", not find("Tip 1 of 4"))
        shot("ProtectionStartupFailure"); inspect("Protection startup failure")
        tap("Try again", exact=True)
        second = until(lambda: (s := control("status"))["shield"]["startupAttempt"] > waiting["shield"]["startupAttempt"]
                       and s["shield"]["startupFailed"] and s, 35, .5)
        check("Retry with rules still missing remains closed", second is not None and not second["ready"]
              and probe_count(page) == probe_count(asset) == 0)
        if second is None:
            raise RuntimeError("Retry did not reach the injected failure")
        control("shield", releaseRules=True)
        tap("Try again", exact=True)
        recovered = until(lambda: (s := control("status"))["ready"] and s["shield"]["up"]
                          and s["shield"]["startupAttempt"] > second["shield"]["startupAttempt"]
                          and s["shield"]["readyConnection"] > 0 and s, 35, .5)
        check("Retry acknowledges rules and releases startup", recovered is not None)
        check("Positive control loads the same pending page and its asset",
              until(lambda: probe_count(page) > 0 and probe_count(asset) > 0
                    and tab().get("title") == "startup control loaded", 40, .5))
        check("Successful retry clears the startup error",
              not control("status")["shield"]["startupFailed"])
    finally:
        # A proof-only fault must not affect the next test, even if an assertion or UI action fails.
        try:
            control("options", **old)
            control("settings", ready=prior["setup"], tip=prior["tip"])
            # Remove only the disposable fixture tab, never another tab.
            tabs = control("status")["tabs"]
            for index in reversed(range(len(tabs))):
                if tabs[index]["url"] == HOME + page: control("close", index=index)
            restart()
        finally:
            remove_probe(page, asset)


def pause_on_home():
    """Looking at Home for a while is not a failure, and the first touch gets protection ready before a page is asked for."""
    control("settings", ready=True, tip=4)
    for _ in range(len(control("status")["tabs"])): control("close", index=0)
    control("flush"); restart(); time.sleep(16)
    s = control("status")
    check("Sixteen seconds on Home raise no alarm", not s["shield"]["startupFailed"] and s["opened"] == -1, (s["shield"]["startupFailed"], s["opened"]))
    new_tab()
    check("The first touch gets protection ready, with no page open", until(lambda: (s := control("status"))["ready"] and s["opened"] > 0 and not any(t["live"] for t in s["tabs"]), 40), control("status")["opened"])
    control("open", url=f"{HOME}/again"); check("The first page then opens", loaded("/again")); check("Without a warning", not find("Protection isn’t ready"))


def own_pages(mode):
    """Every page of Browser's own, with the drawings' sample content."""
    shell(f"cmd uimode night {'yes' if mode == 'dark' else 'no'}"); time.sleep(1.5)
    control("sample")
    restart()
    control("sample"); time.sleep(1)
    tap("Tabs, "); seen("Asleep"); shot(f"Tabs-{mode}"); inspect(f"Tabs, {mode}")
    tap("Group tabs", exact=True); tap("Bus 14 times"); check(f"Tabs can be chosen for a group, {mode}", seen("1 selected") and find("Group 1 tab")); shot(f"Group-{mode}"); inspect(f"Choosing tabs, {mode}"); tap("Stop choosing")
    hold("Bus 14 times"); check(f"Holding a tab chooses several, {mode}", seen("1 selected") and find("Close 1 tab")); shot(f"Select-{mode}"); tap("Stop choosing")
    tap("New tab", exact=True); check(f"The signpost shows the places and what was closed, {mode}", seen("Where to?") and find("Harbor Library") and find("Just closed")); shot(f"NewTab-{mode}"); inspect(f"New Tab, {mode}")
    tap("Edit", exact=True); shot(f"NewTabEdit-{mode}"); tap("Done", exact=True)
    tap("Home", exact=True); check(f"Home opens from the bar, {mode}", seen("Today’s trail")); shot(f"Home-{mode}"); inspect(f"Home, {mode}")
    tap("Search or type an address"); shell("input text winter"); seen("Go to this address", 2); time.sleep(1.5); here = screen(); check(f"Typing finds open tabs, bookmarks and earlier pages, {mode}", find("Open in a tab", here) and find("Your bookmarks", here) and find("Today", here)); shot(f"Address-{mode}"); inspect(f"Address, {mode}"); back(); back() if find("Your bookmarks") else None
    tap("Menu", exact=True); shot(f"Menu-{mode}"); inspect(f"Menu, {mode}"); tap("Bring back a tab"); seen("Go back to any moment"); shot(f"Rewind-{mode}"); back()
    for item, there in (("Downloads", "Saved in your phone"), ("Bookmarks", "Find a bookmark"), ("Settings", "Find a setting")):
        tap("Menu", exact=True); tap(item, exact=True); check(f"{item} opens, {mode}", seen(there)); shot(f"{item}-{mode}"); inspect(f"{item}, {mode}")
        if item != "Settings": back()
    for i in range(1, 5): shell("input swipe 500 1900 500 700 600"); time.sleep(1); shot(f"Settings{i}-{mode}"); inspect(f"Settings, part {i + 1}, {mode}")

    for item, there in (("Off unless you connect", "OpenRouter"), ("Other screenshots", "Allow until I leave"), ("Answers, and the tips", "What do you need?"), ("You see exactly what is sent", "What went wrong?"), ("About Browser", "Engine age")):
        reach(item); tap(item); check(f"{item} opens, {mode}", seen(there)); shot(f"{item.split()[0].strip(',')}-{mode}"); inspect(f"{item}, {mode}"); back()
    back(); tap("Menu", exact=True); tap("Settings", exact=True)
    for item, there in (("stopped this week", "Something not working?"), ("Try it before", "Tell me about new ones")):
        reach(item); tap(item); check(f"{item} opens, {mode}", seen(there)); shot(f"{'Protection' if 'week' in item else 'Labs'}-{mode}"); inspect(f"{item}, {mode}")
        if "week" in item:
            for name, words in (("Ads and trackers", "Block ads and trackers"), ("Clean links", "Skip the middleman"), ("Cookie notices", "Say no for me")): tap(name, exact=True); check(f"{name} opens, {mode}", seen(words)); shot(f"{name.split()[0]}-{mode}"); inspect(f"{name}, {mode}"); back()
        else: tap("How it works"); check(f"Local copies opens, {mode}", seen("Many websites load")); shot(f"Local-{mode}"); inspect(f"Local copies, {mode}"); back()
        back()
    back()


def settings():
    """Every new control changes what it says, and nothing is deleted without a question."""
    control("sample"); tap("Menu", exact=True); tap("Settings", exact=True); seen("Find a setting")
    tap("Dark", exact=True); shot("Settings-picked-dark"); tap("Like my phone", exact=True)
    slide = lambda label, part: (reach(label, exact=True), (n := find(label, exact=True)), shell(f"input tap {int(n.box[0] + (n.box[2] - n.box[0]) * part)} {(n.box[1] + n.box[3]) // 2}"), time.sleep(1))
    tap("Find a setting"); shell("input text bigger"); time.sleep(1); here = screen(); check("Looking for a setting shows only that one", find("Websites will look like this", here) and not find("Block trackers", here)); shot("Settings-find"); keyboard_away()
    boxes = [n for n in screen().all() if n.name == "Text on websites"]
    if boxes: n = boxes[0]; shell(f"input tap {n.box[2] - 20} {(n.box[1] + n.box[3]) // 2}"); time.sleep(1)
    check("The text slider changes websites", control("status")["text"] == 150, control("status")["text"]); shot("Settings-largest")
    if boxes: shell(f"input tap {int(n.box[0] + (n.box[2] - n.box[0]) * .35)} {(n.box[1] + n.box[3]) // 2}"); time.sleep(1)
    check("And back to normal", control("status")["text"] == 100, control("status")["text"])
    tap("Clear", exact=True)
    reach("See the page through the bars"); tap("See the page through the bars"); check("Frosted glass turns off", control("status")["glass"] is False); tap("See the page through the bars"); check("And on", control("status")["glass"] is True)
    reach("Clears Rewind"); slide("Keep my pages for", .1)
    check("Keeping fewer days asks before it deletes", seen("Delete pages older than 1 day?", 6) and control("status")["days"] == 30); shot("Fewer"); tap("Keep them"); check("Saying no keeps them", control("status")["days"] == 30)
    slide("Keep my pages for", .95); check("Keeping more days just happens", control("status")["days"] == 90); slide("Keep my pages for", .65); time.sleep(.5)
    if find("Keep them"): tap("Delete", exact=True)
    check("The trail goes back to 30 days", control("status")["days"] == 30); back(); back() if not find("Menu", exact=True) else None


def places():
    """The signpost: add a place, open it, change it, take it away."""
    for _ in range(len(control("status")["tabs"])): control("close", index=0)
    control("sample"); new_tab(); seen("Where to?")
    reach("Add a place"); tap("Add a place", exact=True); check("Places can be typed or picked", seen("Or pick one")); shot("AddPlace"); inspect("Add a place")
    tap("library.example") if find("library.example") else tap("Address", exact=True); shell(f"input text localhost:{PORT}/again"); time.sleep(.6); shot("AddPlaceTyped"); check("The Add button stays above the keyboard", find("Add Localhost")); tap("Add Localhost")
    got = control("status")["places"]; check("The new place is on the signpost", len(got) == 5 and got[4]["url"].endswith("/again"), got); shot("FivePlaces")
    tap(f"localhost"); check("One tap goes there", loaded("/again"), tab()); new_tab(); seen("Where to?")
    tap("Home", exact=True); check("The Home button opens Home", seen("Today’s trail")); tap("Menu", exact=True); tap("New Tab", exact=True); check("The menu opens a new tab too", seen("Where to?"))
    tap("Edit", exact=True); tap("Change Harbor Library"); check("A place can be changed", seen("Change this place")); shot("ChangePlace"); inspect("Change a place"); tap("Remove", exact=True)
    check("And taken away", [p["title"] for p in control("status")["places"]][0] == "Overnight bread"); tap("Done", exact=True)
    tap("Bring back"); check("What was just closed comes back", until(lambda: "slowlight.example/low" in tab().get("url", ""), 10), tab())


def groups():
    """Tabs can be put together, named, opened as a group, changed and taken apart. A restart keeps them."""
    for _ in range(len(control("status")["tabs"])): control("close", index=0)
    for page in ("story", "again", "note"): control("open", url=f"{HOME}/{page}"); loaded(f"/{page}")
    of = lambda: {t["url"].rsplit("/", 1)[1]: t["group"] for t in control("status")["tabs"] if t["url"]}
    tap("Tabs, "); check("Each tab shows its page", until(lambda: all(t["pictured"] for t in control("status")["tabs"]), 10), [t["pictured"] for t in control("status")["tabs"]])
    tap("Group tabs", exact=True); check("Nothing can be grouped before tabs are chosen", find("Choose tabs to group")); tap("Second page"); tap("Twelve books"); check("It counts them", seen("2 selected"))
    field("Name the group"); shell("input text Winter%strip"); time.sleep(.5); check("The button stays above the keyboard", find("Group 2 tabs")); shot("GroupNamed"); keyboard_away(); tap("Plum", exact=True); tap("Group 2 tabs", exact=True)
    check("Both tabs are in the group", of() == {"story": "Winter trip", "again": "Winter trip", "note": ""}, of()); check("The list shows it once", seen("2 tabs in this group")); shot("Grouped"); inspect("Tabs with a group")
    tap("2 tabs in this group"); check("A group opens", seen("More for the group Winter trip") and find("Second page") and not find("Private, ")); shot("GroupOpen"); inspect("An open group")
    tap("New tab", exact=True); go(f"localhost:{PORT}/ask"); loaded("/ask"); check("A new tab there joins the group", of().get("ask") == "Winter trip", of())
    control("flush"); time.sleep(2); restart(); check("A restart keeps the group", of().get("ask") == "Winter trip" and of().get("note") == "", of())
    tap("Tabs, "); tap("More for the group Winter trip"); tap("Change name or color"); field("Name the group"); shell("input keyevent KEYCODE_MOVE_END; input keyevent --longpress 67 67 67 67"); shell("input text pack"); keyboard_away(); tap("Save", exact=True)
    check("Its name can be changed", of()["ask"] not in ("", "Winter trip") and of()["ask"].endswith("pack"), of())
    tap("More for the group"); tap("Take the tabs out"); check("It can be taken apart, and its tabs stay", set(of().values()) == {""} and len(of()) == 4, of())
    tap("Group tabs", exact=True); tap("Second page"); tap("Group 1 tab", exact=True); check("Without a name it gets a number", of()["again"] == "Group 1", of())
    tap("More for the group Group 1"); tap("Close its tab"); check("Closing its tabs ends it", until(lambda: "again" not in of(), 6) and not find("Group 1", exact=True), of()); back()


def notices():
    """Cookie notices go and hear no. What asks for money stays. Each page says what was pressed on it."""
    wait = lambda want, kind: (control("open", url=f"{HOME}/notice?{kind}"), until(lambda: tab().get("title", "") == want, 15), tab().get("title"))[1:]
    for name, kind, want in (("A well-known notice hears no", "maker", "no gone free"), ("So does an unknown one in German", "stranger", "no gone free"), ("One that can only be agreed to is hidden, not agreed to", "yesonly", "nothing gone free"),
                             ("A newsletter pop-up is closed", "letter", "closed gone free"), ("A notice in a frame hears no", "frame", "no gone free")):
        got = wait(want, kind); check(name, got[0], got[1])
    shot("NoticeGone")
    for name, kind in (("Pay or accept stays as it is", "pay"), ("A paywall stays as it is", "wall")):
        control("open", url=f"{HOME}/notice?{kind}"); time.sleep(6); check(name, tab()["title"] == "nothing there stuck", tab()["title"])
    control("shield", notices=False); control("open", url=f"{HOME}/notice?maker&off"); time.sleep(5); check("Turned off, a notice stays", tab()["title"] == "nothing there stuck", tab()["title"]); control("shield", notices=True)
    control("shield", show=f"{HOME}/"); control("open", url=f"{HOME}/notice?maker&site"); time.sleep(5); check("A site can show its notices again", tab()["title"] == "nothing there stuck", tab()["title"])
    tap("Menu", exact=True); tap("Settings", exact=True); reach("Ads, trackers"); tap("Protection", exact=True); tap("Cookie notices", exact=True); reach("Remove notices on localhost again"); check("It is on the list", find("Shown on these sites")); shot("NoticesSite"); inspect("Cookie notices with a site")
    tap("Remove notices on localhost again"); back(); back(); back(); got = wait("no gone free", "maker&again"); check("And lose them again", got[0], got[1])
    control("open", url=f"{HOME}/notice?maker&private", private=True); check("Private tabs too", until(lambda: tab().get("title") == "no gone free", 15), tab().get("title")); control("close", index=control("status")["selected"])


def close_all():
    """One button closes every open tab, after a question, and leaves private tabs alone."""
    control("sample"); control("open", url=f"{HOME}/again", private=True, select=False); mine = lambda: [t for t in control("status")["tabs"] if t["url"] and not t["private"]]; secret = lambda: [t for t in control("status")["tabs"] if t["url"] and t["private"]]
    before, hidden = len(mine()), len(secret()); tap("Tabs, "); tap("Open, "); tap("Close all", exact=True)
    check("Close all asks first", seen(f"Close all {before} open tabs?")); shot("CloseAll"); inspect("Close all"); tap("Keep", exact=True); check("Keep closes nothing", len(mine()) == before, len(mine()))
    tap("Close all", exact=True); tap(f"Close {before} tabs", exact=True); check("Close all closes every open tab", until(lambda: not mine(), 10), len(mine())); check("Private tabs stay open", hidden and len(secret()) == hidden, (hidden, len(secret())))
    tap("Private, "); tap("Close all", exact=True); tap("Close 1 tab", exact=True); control("open", url=f"{HOME}/story"); loaded("/story")
    tap("Menu", exact=True); tap("Bring back a tab"); check("Rewind still has what was closed", seen("You closed")); back()


def server():
    """GoreeCloud Search is the default for whoever has a server. Without one, Startpage searches by itself."""
    tap("Menu", exact=True); tap("Settings", exact=True); reach("Live suggestions"); check("Without a server, Startpage searches", find("Sends each letter to Startpage") or find("letter to Startpage")); shot("Search-none")
    tap("Search with GoreeCloud", exact=True); tap("Until then, Startpage searches"); tap("https://"); shell("input text https://search.example"); time.sleep(.6); keyboard_away(); shot("Search-server"); tap("Use it", exact=True)
    check("With a server, GoreeCloud Search searches", seen("GoreeCloud Search doesn’t offer them")); shot("Search-own")
    tap("Search with GoreeCloud", exact=True); tap("Change your search server"); tap("Remove", exact=True); check("Without it again, Startpage takes over", seen("letter to Startpage")); back()


def bars():
    """Where a website starts and ends while the bars are there, and while they are not."""
    control("open", url=f"{HOME}/pinned"); loaded("/pinned"); time.sleep(1.5)
    def edge(word): n = find(word); return n and n.box
    top, nav, first, pinned = edge("Change address"), edge("Tabs, "), edge("First line of the page"), edge("Pinned to the bottom")
    check("The page starts under the top bar", first and first[1] >= top[3], (top, first)); check("What a website pins to the bottom stays above the lower bar", pinned and pinned[3] <= nav[1] + 4, (nav, pinned)); shot("Pinned")
    shell("input swipe 500 1500 500 900 300"); time.sleep(1.5); check("The bars are gone", not find("Tabs, ")); now = rows((204, 153, 255)); check("Pinned things move down with the bar", now and now[1] > nav[3] and now[1] >= EDGE - 6, (nav, now)); shot("PinnedAway")
    for _ in range(9): shell("input swipe 500 1900 500 300 90")
    time.sleep(2); calm = [bool(find("Tabs, ")) for _ in range(4)]; check("The bars stay calm at the end of a page", len(set(calm)) == 1, calm); shot("PinnedEnd"); last, foot = rows((51, 255, 221)), rows((204, 153, 255)); check("The last line can be read", last and foot and last[1] < foot[0], (last, foot))
    if not calm[0]: shell("input swipe 500 900 500 1200 200"); time.sleep(1)
    check("Home is in the bar at the bottom", (home := edge("Home")) and home[1] >= edge("Change address")[3] and abs(home[1] - edge("Tabs, ")[1]) < 4, (home, edge("Change address")))
    check("A small move up brings both back", find("Tabs, ") and find("Change address"))
    # Slow and quick swipes from the very top: the page follows the whole finger, and the bars leave once, without flicker.
    moved = []
    for pace in (150, 400, 900, 1800):
        control("open", url=f"{HOME}/note?{pace}"); loaded(f"/note?{pace}"); clear_way(); time.sleep(1); turns = control("status")["turns"]
        shell(f"input swipe 500 1700 500 900 {pace}"); time.sleep(2.5)
        moved.append((pace, round(int(tab()["title"].split(" at ")[1]) * DENSITY), control("status")["turns"] - turns, control("status")["heard"]))
    # Measured where Browser hands the finger to the engine. How far the page then goes also depends on how many touch
    # points a slow emulator delivers, with or without the bars: 40 swipes of each kind went equally far.
    check("The engine hears the whole finger while the bars leave", all(abs(h - 800) <= 3 for *_, h in moved), moved)
    check("The page goes along and never jumps back", all(m >= 400 for _, m, *_ in moved), moved)
    check("The bars leave once, without flicker", all(t == 1 for _, _, t, _ in moved), moved)
    control("open", url=f"{HOME}/pinned?last"); loaded("/pinned?last"); time.sleep(1)
    control("sample"); [control("open", url=f"{HOME}/again?{i}", select=False) for i in range(9)]; tap("Tabs, "); seen("Group tabs"); shell("input swipe 500 1600 500 700 200"); time.sleep(1); check("The bar steps aside in a long list", not find("New tab", exact=True)); shot("TabsLong")
    shell("input swipe 500 900 500 1300 200"); time.sleep(1); check("And comes back there too", find("New tab", exact=True)); back()


def moves():
    """Browser's own animations, slowed down so that pictures can be compared with the approved ones."""
    restart()
    burst = lambda name, n: [shot(f"Move-{name}-{i}") for i in range(n)]
    for mode in ("light", "dark"):
        shell(f"cmd uimode night {'yes' if mode == 'dark' else 'no'}"); control("sample")
        slow["page"] = 5; shell("settings put global animator_duration_scale 6"); control("open", url=f"{HOME}/slow"); time.sleep(1.5); burst(f"open-{mode}", 2); loaded("/slow"); burst(f"land-{mode}", 5); slow["page"] = 0
        shell("settings put global animator_duration_scale 10"); control("sample"); tap("Menu", exact=True); tap("Bring back a tab"); tap("Overnight bread"); burst(f"rewind-{mode}", 9); time.sleep(6); check(f"The Rewind animation ends on the page, {mode}", seen("Change address", 25))
        shell("svc wifi disable; svc data disable"); time.sleep(5); control("open", url=f"https://example.com/?{mode}"); check(f"The path ends at a signpost, {mode}", seen("No internet right now", 30)); shot(f"Move-online-{mode}-start")
        shell("settings put global animator_duration_scale 8; svc wifi enable; svc data enable"); until(lambda: not tab().get("problem"), 60, .2); burst(f"online-{mode}", 7); check(f"The page opens after the signpost, {mode}", until(lambda: "Example" in tab()["title"], 60))
    shell("settings put global animator_duration_scale 1"); control("open", url=f"{HOME}/story"); loaded("/story"); control("sample")
    tap("Menu", exact=True); tap("Bring back a tab"); n = find("Overnight bread"); shell(f"input tap {n.box[0] + 60} {n.box[1] + 20}"); time.sleep(3); check("At normal speed the animation is over in three seconds", find("Change address"))
    shell("settings put global animator_duration_scale 0; cmd uimode night no")


def big_text():
    shell("cmd uimode night no; settings put system font_scale 2.0"); restart(); control("sample"); time.sleep(1)
    tap("Tabs, "); shot("Big-Tabs"); inspect("Tabs at twice the text size"); tap("New tab", exact=True); shot("Big-NewTab"); inspect("New Tab at twice the text size"); tap("Menu", exact=True); shot("Big-Menu"); back(); tap("Home", exact=True); shot("Big-Home"); tap("Menu", exact=True); reach("Settings", exact=True); tap("Settings", exact=True); shot("Big-Settings"); inspect("Settings at twice the text size"); [(shell("input swipe 500 1900 500 700 600"), time.sleep(1), shot(f"Big-Settings{i}")) for i in range(1, 5)]; back()
    control("settings", ready=False); restart(); seen("Browse anywhere"); shot("Big-Setup"); check("Setup can be finished at twice the text size", find("Set up", exact=True) and find("Skip", exact=True))
    control("settings", ready=True); shell("settings put system font_scale 1.0")


def widgets():
    for name in ("search", "trail"):
        for night in (False, True):
            picture = control("widget", name=name, night=night, **({"stop": "Twelve books for a long winter", "more": "Three more stops today"} if name == "trail" else {}))
            pathlib.Path(args.shots, f"Widget-{name}-{'night' if night else 'day'}.png").write_bytes(base64.b64decode(picture["png"]))
    check("Both widgets are offered to the home screen", shell("dumpsys appwidget").count(PACKAGE + "/com.goreecloud.browser.widget") >= 2)


def restart():
    shell(f"am force-stop {PACKAGE}"); shell(f"am start -W -n {PACKAGE}/com.goreecloud.browser.MainActivity"); time.sleep(2); clear_way()


def kills():
    """Type, kill the app without warning, start it again, and look for the words. Many times."""
    control("settings", ready=True, tip=4); lost_tab, lost_words, lost_place = [], [], []
    for i in range(args.kills):
        for _ in range(len(control("status")["tabs"])): control("close", index=0)
        control("open", url=f"{HOME}/note"); loaded("/note")
        word = f"word{i}"
        clear_way()
        shell("input tap 500 400"); time.sleep(.5); shell(f"input text {word}"); shell("input keyevent 111"); shell("input swipe 500 1700 500 900 200")
        # The emulator sometimes swaps letters while typing fast. What the page really holds is what must come back.
        # The page also glides on for a moment, so wait until it stands still.
        def still():
            one = tab()["title"]; time.sleep(.7)
            return one == tab()["title"] and not one.startswith("empty") and not one.endswith(" 0") and one
        before = until(still, 6)
        if not before:  # the emulator dropped the swipe, so the page never moved
            shell("input swipe 500 1700 500 900 200"); before = until(still, 12)
        if not before:  # nothing arrives at all: something of the emulator itself is in the way. Look, clear it and type again
            print("INFO nothing arrives:", tab().get("title"), screen().words()[:200]); shot(f"blocked-{i}")
            shell("input swipe 500 900 500 1700 200"); shell("input tap 500 400"); time.sleep(.5); shell(f"input text {word}"); shell("input keyevent 111"); shell("input swipe 500 1700 500 900 200")
            before = until(still, 12)
            if not before: raise RuntimeError("Taps do not reach the page, so nothing was tested")
        time.sleep(args.wait)
        shell(f"kill -9 $(pidof {PACKAGE})"); restart()
        after = until(lambda: (t := tab()) and "/note" in t.get("url", "") and before and t["title"].split(" at ")[0] == before.split(" at ")[0] and not t["title"].endswith(" 0") and t["title"], 12)
        place = lambda title: int(title.split(" at ")[1])
        # Four pixels are less than the thickness of a letter.
        after = after and (until(lambda: abs(place(tab()["title"]) - place(before)) <= 4 and before, 3) or tab()["title"])
        if "/note" not in tab().get("url", ""): lost_tab.append(i)
        elif not after: lost_words.append((i, before, tab()["title"]))
        elif after != before: lost_place.append((i, before, after))
        if i == 0 or i % 10 == 9: print("INFO", before, "->", tab().get("title"), "form", tab().get("form"), "history", tab().get("history"))
        if i % 10 == 9: print(f"INFO {i + 1} stops: {len(lost_tab)} tabs, {len(lost_words)} texts, {len(lost_place)} places lost", flush=True)
    check(f"{args.kills} sudden stops: the tab came back every time", not lost_tab, lost_tab)
    check(f"{args.kills} sudden stops: the typed words came back every time", not lost_words, lost_words[:8])
    check(f"{args.kills} sudden stops: the place on the page came back every time", not lost_place, lost_place[:8])


def main():
    global args, DENSITY, HEIGHT, EDGE
    p = argparse.ArgumentParser()
    p.add_argument("--serial", required=True); p.add_argument("--apk"); p.add_argument("--shots", default="out"); p.add_argument("--only"); p.add_argument("--kills", type=int, default=0); p.add_argument("--wait", type=float, default=2, help="seconds between typing and the sudden stop")
    args = p.parse_args()
    if not args.serial.startswith("emulator-"): sys.exit("Emulator only")
    pathlib.Path(args.shots).mkdir(exist_ok=True, parents=True)
    threading.Thread(target=http.server.ThreadingHTTPServer(("127.0.0.1", PORT), Site).serve_forever, daemon=True).start()
    adb("reverse", f"tcp:{PORT}", f"tcp:{PORT}")
    shell("settings put global hide_error_dialogs 1; settings put global window_animation_scale 0; settings put global transition_animation_scale 0; settings put global animator_duration_scale 0; cmd uimode night no; svc wifi enable; svc data enable")
    DENSITY = int(re.findall(r"\d+", shell("wm density"))[-1]) / 160
    HEIGHT = int(re.findall(r"\d+", shell("wm size"))[-1])
    EDGE = HEIGHT - 48 * DENSITY
    if args.apk: print(adb("install", "-r", "--user", "0", args.apk, timeout=600).strip())
    since = shell("date '+%m-%d %H:%M:%S.000'").strip()
    restart()
    steps = [setup, browse, rewind, questions, downloads, private, trackers, shield, startup_gate, pause_on_home, identity_fallback, passkeys, broken, widgets, bars, places, groups, notices, close_all, settings, server, moves, lambda: own_pages("light"), lambda: own_pages("dark"), big_text]
    names = ["setup", "browse", "rewind", "questions", "downloads", "private", "trackers", "shield", "startup-gate", "pause", "identity", "passkeys", "broken", "widgets", "bars", "places", "groups", "notices", "close", "settings", "server", "moves", "light", "dark", "big"]
    if args.kills: steps, names = steps + [kills], names + ["kills"]
    for name, step in zip(names, steps):
        if args.only and name not in args.only.split(","): continue
        try: step()
        except Exception as error:
            check(f"{name}: finished", False, repr(error))
            try: shot(f"stopped-{name}")
            except Exception: pass
            restart()
    bad = [l[:240] for l in shell(f"logcat -d -T '{since}' ActivityManager:E AndroidRuntime:E '*:S'").splitlines() if PACKAGE in l and ("ANR in" in l or "Process: " in l)]
    check("Browser never froze or crashed", not bad, bad)
    failed = [r[0] for r in results if not r[1]]
    json.dump(results, open(pathlib.Path(args.shots, "screens.json"), "w"), indent=1)
    print(f"\n{len(results) - len(failed)} of {len(results)} passed" + "".join("\nFAILED: " + f for f in failed))
    sys.exit(bool(failed))


if __name__ == "__main__": main()
