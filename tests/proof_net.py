"""A pretend web, two proxies with sign-in, and a log of who asked for what. Loopback only."""
import base64, hashlib, json, secrets, socket, socketserver, struct, threading, time
from urllib.parse import parse_qs, urlsplit

WEB, HTTP_PROXY, SOCKS_PROXY, PLAIN_SOCKS, STUN = 8000, 8101, 8102, 8103, 3478
# Made up afresh for every run.
SIGN_IN = {"http": ("worker", secrets.token_hex(8)), "socks": ("traveller", secrets.token_hex(8))}
ZONE = "browser-proof.test"
log, lock = [], threading.Lock()


def note(**entry):
    with lock:
        log.append({"t": time.time(), **entry})


def entries(since=0):
    with lock:
        return [e for e in log if e["t"] >= since]


LEAK = """<!doctype html><meta charset=utf-8><title>leak %(s)s</title>
<link rel=dns-prefetch href="//prefetch-%(s)s.%(z)s"><link rel=preconnect href="http://preconnect-%(s)s.%(z)s">
<link rel=prefetch href="http://nextpage-%(s)s.%(z)s/"><link rel=icon href="http://icon-%(s)s.%(z)s/i.png">
<h1>Space %(s)s</h1><img src="http://img-%(s)s.%(z)s/i.png"><iframe src="http://frame-%(s)s.%(z)s/x"></iframe>
<script>
const h = n => n + "-%(s)s.%(z)s";
fetch("http://" + h("fetch") + "/x", {mode: "no-cors"}).catch(() => 0);
try { new WebSocket("ws://" + h("socket") + "/x"); } catch {}
navigator.sendBeacon("http://" + h("beacon") + "/x", "1");
new Worker("/w.js?s=%(s)s");
try { new SharedWorker("/shared.js?s=%(s)s"); } catch {}
if (navigator.serviceWorker) navigator.serviceWorker.register("/sw.js?s=%(s)s").then(() => fetch("/note?sw=ok"), e => fetch("/note?sw=" + encodeURIComponent(e)));
else fetch("/note?sw=missing");
try {
  const p = new RTCPeerConnection({iceServers: [{urls: "stun:%(stun)s"}, {urls: "stun:" + h("stun") + ":3478"}]});
  p.createDataChannel("x"); p.onicecandidate = e => e.candidate && fetch("/note?ice=" + encodeURIComponent(e.candidate.candidate));
  p.createOffer().then(o => p.setLocalDescription(o));
} catch {}
</script>"""
FORM = """<!doctype html><meta charset=utf-8><meta name=viewport content="width=device-width"><title>form</title>
<style>input,textarea{display:block;width:95%;height:90px;font-size:24px;margin:8px}</style>
<form autocomplete=on><input id=name name=name><input id=secret name=secret type=password><textarea id=story name=story></textarea></form>
<script>setInterval(() => fetch("/report?" + new URLSearchParams({name: document.getElementById("name").value,
 secret: document.getElementById("secret").value.length, story: document.getElementById("story").value, at: document.activeElement.id})), 700)</script>"""


MEDIA = """<!doctype html><meta charset=utf-8><title>media</title><script>(async () => {
const out = {}, type = (n, t) => out[n] = window.MediaSource && MediaSource.isTypeSupported(t);
type("h264", 'video/mp4; codecs="avc1.42E01E"'); type("aac", 'audio/mp4; codecs="mp4a.40.2"'); type("vp9", 'video/webm; codecs="vp9"');
type("av1", 'video/mp4; codecs="av01.0.05M.08"'); type("opus", 'audio/webm; codecs="opus"'); type("hevc", 'video/mp4; codecs="hvc1.1.6.L93.B0"');
for (const [n, k] of [["paid_video", "com.widevine.alpha"], ["clear_key", "org.w3.clearkey"]]) {
  try { await navigator.requestMediaKeySystemAccess(k, [{initDataTypes: ["cenc"], videoCapabilities: [{contentType: 'video/webm; codecs="vp9"'}]}]); out[n] = true; }
  catch (e) { out[n] = String(e.name); }
}
out.agent = navigator.userAgent; fetch("/media-report?" + new URLSearchParams(out)); })()</script>"""


def web(rfile, sock, via, user=None):
    """Answers plain web requests on an open connection until it closes."""
    while True:
        line = rfile.readline(65536).decode("latin1").split()
        if len(line) < 3:
            return
        headers = {}
        while (h := rfile.readline(65536).strip()):
            k, _, v = h.decode("latin1").partition(":")
            headers[k.lower()] = v.strip()
        body = rfile.read(int(headers.get("content-length", 0)))
        method, target = line[0], line[1]
        if via == "http" and user is None:
            want = base64.b64encode(":".join(SIGN_IN["http"]).encode()).decode()
            if headers.get("proxy-authorization") != "Basic " + want:
                note(via=via, host=target, refused=True)
                sock.sendall(b"HTTP/1.1 407 Sign in\r\nProxy-Authenticate: Basic realm=\"proof\"\r\nContent-Length: 0\r\n\r\n")
                continue
            if method == "CONNECT":
                note(via=via, host=target.rsplit(":", 1)[0], path="CONNECT")
                sock.sendall(b"HTTP/1.1 200 OK\r\n\r\n")
                return web(rfile, sock, via, user="signed-in")
        url = urlsplit(target if "://" in target else "http://" + headers.get("host", "?") + target)
        q = {k: v[0] for k, v in parse_qs(url.query, keep_blank_values=True).items()}
        note(via=via, host=url.hostname, path=url.path, q=q, ua=headers.get("user-agent", "")[:120], proxied_header="proxy-authorization" in headers)
        if headers.get("upgrade", "").lower() == "websocket":
            key = base64.b64encode(hashlib.sha1((headers["sec-websocket-key"] + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").encode()).digest()).decode()
            sock.sendall(f"HTTP/1.1 101 Switching\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: {key}\r\n\r\n".encode())
            return
        s, kind, text = q.get("s", ""), "text/html", ""
        if url.path == "/leak":
            text = LEAK % {"s": s, "z": ZONE, "stun": q["stun"]}
        elif url.path == "/form":
            text = FORM
        elif url.path == "/media":
            text = MEDIA
        elif url.path.startswith("/page/"):
            n = url.path[6:]
            text = f"<!doctype html><title>Page {n}</title><h1>Page {n}</h1>" + "<p>Some text to lay out. " * 400
        elif url.path in ("/w.js", "/shared.js", "/sw.js"):
            name = {"/w.js": "worker", "/shared.js": "shared", "/sw.js": "service"}[url.path]
            kind, text = "text/javascript", f'fetch("http://{name}-{s}.{ZONE}/x", {{mode: "no-cors"}}).catch(() => 0);'
        data = text.encode()
        sock.sendall((f"HTTP/1.1 200 OK\r\nContent-Type: {kind}; charset=utf-8\r\nContent-Length: {len(data)}\r\n"
                      "Access-Control-Allow-Origin: *\r\nCache-Control: no-store\r\n\r\n").encode() + data)


def socks(rfile, sock, via="socks", signed=True):
    version, count = rfile.read(2)
    methods = rfile.read(count)
    if (2 if signed else 0) not in methods:
        note(via=via, host="?", refused=True)
        return sock.sendall(b"\x05\xff")
    user = "nobody"
    sock.sendall(b"\x05\x02" if signed else b"\x05\x00")
    if signed:
        rfile.read(1)
        user = rfile.read(rfile.read(1)[0]).decode()
        given = rfile.read(rfile.read(1)[0]).decode()
        if (user, given) != SIGN_IN["socks"]:
            note(via=via, host="?", refused=True)
            return sock.sendall(b"\x01\x01")
        sock.sendall(b"\x01\x00")
    _, _, _, kind = rfile.read(4)
    host = rfile.read(rfile.read(1)[0]).decode() if kind == 3 else socket.inet_ntoa(rfile.read(4)) if kind == 1 else rfile.read(16).hex()
    struct.unpack(">H", rfile.read(2))
    note(via=via, host=host, path="CONNECT", by_name=kind == 3)
    sock.sendall(b"\x05\x00\x00\x01\x00\x00\x00\x00\x00\x00")
    web(rfile, sock, via, user)


class Listener(socketserver.ThreadingTCPServer):
    allow_reuse_address = daemon_threads = True

    def __init__(self, port, work):
        class Handler(socketserver.StreamRequestHandler):
            def handle(self):
                try:
                    work(self.rfile, self.connection)
                except (OSError, ValueError, IndexError):
                    pass
        super().__init__(("127.0.0.1", port), Handler)
        threading.Thread(target=self.serve_forever, daemon=True).start()

    def stop(self):
        self.shutdown()
        self.server_close()


def start():
    def stun():
        s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        s.bind(("127.0.0.1", STUN))
        while True:
            data, who = s.recvfrom(2048)
            note(via="udp", host="stun", path=str(len(data)))
    threading.Thread(target=stun, daemon=True).start()
    return {"web": Listener(WEB, lambda r, c: web(r, c, "direct")),
            "http": Listener(HTTP_PROXY, lambda r, c: web(r, c, "http")),
            "socks": Listener(SOCKS_PROXY, socks),
            "plain-socks": Listener(PLAIN_SOCKS, lambda r, c: socks(r, c, "plain-socks", signed=False))}


if __name__ == "__main__":
    start()
    print("ready", flush=True)
    while True:
        time.sleep(5)
        print(json.dumps(entries(time.time() - 5)), flush=True)
