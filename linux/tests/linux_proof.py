"""Milestone 0 on Linux: drives the engine proof and records what really happened.

  python3 linux_proof.py --app build/browser-proof --capture     (records name lookups; needs sudo tcpdump)
"""
import argparse, json, os, pathlib, re, secrets, shutil, subprocess, sys, tempfile, threading, time
sys.path.insert(0, str(pathlib.Path(__file__).parents[2] / "tests"))
import proof_net as net

HIDDEN = "q" + secrets.token_hex(5)
args = None
results, facts = [], {}
work = pathlib.Path(tempfile.mkdtemp(prefix="browser-proof-"))


def check(name, ok, detail=""):
    results.append((name, bool(ok), str(detail)[:900]))
    print(("PASS " if ok else "FAIL ") + name + (f"  [{str(detail)[:900]}]" if detail != "" else ""), flush=True)


class Browser:
    """One Space, which on Linux is one process."""

    def __init__(self, space, **options):
        self.space = space
        self.errors = open(work / f"{space}.log", "ab")
        self.process = subprocess.Popen([args.app], stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=self.errors)
        self.write({"space": space, "data": str(work / space), **options})
        self.obey(do="status")

    def write(self, order):
        self.process.stdin.write((json.dumps(order) + "\n").encode())
        self.process.stdin.flush()

    def obey(self, **order):
        self.write(order)
        answer = []
        reader = threading.Thread(target=lambda: answer.append(self.process.stdout.readline()), daemon=True)
        reader.start()
        reader.join(40)
        if not answer or not answer[0]:
            raise RuntimeError(f"{self.space} gave no answer. {(work / (self.space + '.log')).read_text()[-700:]}")
        return json.loads(answer[0])

    def settle(self, seconds=45):
        end = time.time() + seconds
        while time.time() < end:
            s = self.obey(do="status")
            tab = s["tabs"][s["selected"]]
            if not tab["loading"] and (tab["title"] or tab["problem"]):
                return tab
            time.sleep(0.5)
        return s["tabs"][s["selected"]]

    def family(self):
        """This process and everything it started."""
        parents = {}
        for p in pathlib.Path("/proc").glob("[0-9]*"):
            try:
                parents[int(p.name)] = int(re.search(r"PPid:\s+(\d+)", (p / "status").read_text())[1])
            except (OSError, TypeError):
                pass
        mine = {self.process.pid}
        while more := {c for c, p in parents.items() if p in mine and c not in mine}:
            mine |= more
        return mine

    def close(self, kill=False):
        if kill:
            self.process.kill()
        else:
            self.process.stdin.close()
        try:
            self.process.wait(20)
        except subprocess.TimeoutExpired:
            self.process.kill()


def read(pid, name):
    try:
        return pathlib.Path(f"/proc/{pid}/{name}").read_text(errors="replace").replace("\0", " ")
    except OSError:
        return ""


def memory(browser):
    total, count = 0, 0
    for pid in browser.family():
        found = re.search(r"^Pss:\s+(\d+)", read(pid, "smaps_rollup"), re.M)
        if found:
            total, count = total + int(found[1]), count + 1
    return {"total_mb": total // 1024, "processes": count}


def sandbox():
    b = Browser("personal")
    b.obey(do="open", url=f"http://127.0.0.1:{net.WEB}/page/1")
    tab = b.settle()
    rows = []
    for pid in sorted(b.family() | {tab["pid"]}):
        command, status = read(pid, "cmdline"), read(pid, "status")
        kind = re.search(r"--type=(\S+)", command)
        try:
            own = os.readlink(f"/proc/{pid}/ns/user") != os.readlink("/proc/self/ns/user")
        except OSError as error:
            own = error.strerror
        rows.append({"kind": "page" if pid == tab["pid"] else kind[1] if kind else command[-60:] or "unreadable",
                     "seccomp": (re.findall(r"Seccomp:\s+(\d)", status) or ["?"])[0], "own_namespace": own,
                     "depth": len((re.findall(r"NSpid:\s+(.*)", status) or [""])[0].split()), "off": "--no-sandbox" in command})
    facts["sandbox"] = rows
    facts["engine said"] = (work / "personal.log").read_text()[-1500:]
    check("A page opens", tab["title"] == "Page 1", tab)
    pages = [r for r in rows if r["kind"] in ("page", "renderer")]
    check("The page sandbox is on for every page process",
          pages and all(r["seccomp"] == "2" and r["own_namespace"] and r["depth"] > 1 and not r["off"] for r in pages), rows)
    b.close()


def refusal():
    """On a system that blocks the sandbox, no website may open at all."""
    b = Browser("refused")
    began = time.time()
    b.obey(do="open", url=f"http://127.0.0.1:{net.WEB}/page/1")
    tab = b.settle()
    time.sleep(3)
    check("Without a full sandbox, no website opens", tab["problem"] == "The page sandbox is off" and not net.entries(began), tab)
    b.close()


def leak_page(space, proxy, via, **options):
    name = f"{space}.{net.ZONE}"
    b = Browser(space, proxy=proxy, testWorkerOrigins=f"http://page-{name}", **options)
    began = time.time()
    b.obey(do="open", url=f"http://page-{name}/leak?s={space}&stun=127.0.0.1:{net.STUN}")
    tab = b.settle()
    time.sleep(12)
    mine = [e for e in net.entries(began) if f"-{space}." in str(e["host"])]
    asked = sorted({e["host"].split(".")[0].rsplit("-", 1)[0] for e in mine if not e.get("refused") and e["host"].endswith(net.ZONE)})
    facts[f"{space} arrived"] = asked
    facts[f"{space} tab"] = tab
    facts[f"{space} notes"] = [e["q"] for e in mine if e.get("path") == "/note"][:12]
    udp = [e for e in net.entries(began) if e["via"] == "udp"]
    return b, mine, asked, udp


def spaces():
    http_user, socks_user = net.SIGN_IN["http"], net.SIGN_IN["socks"]
    signed = {"type": "http", "host": "127.0.0.1", "port": net.HTTP_PROXY, "username": http_user[0], "password": http_user[1]}
    wanted = {"page", "img", "fetch", "frame", "socket", "worker"}
    b, mine, asked, udp = leak_page("work", signed, "http")
    check("A web proxy with a sign-in works", wanted <= set(asked), asked)
    check("work: nothing arrives any other way", mine and {e["via"] for e in mine} == {"http"} and not udp, udp)
    began = time.time()
    b.obey(do="open", url=f"http://127.0.0.1:{net.WEB}/page/own")
    b.settle()
    facts["own address without the rule went by"] = sorted({e["via"] for e in net.entries(began) if e.get("path") == "/page/own"})
    b.close()
    b, *_ = leak_page("loop-work", signed, "http", loopbackThroughProxy=True)
    began = time.time()
    b.obey(do="open", url=f"http://127.0.0.1:{net.WEB}/page/own")
    b.settle()
    facts["own address with the rule went by"] = sorted({e["via"] for e in net.entries(began) if e.get("path") == "/page/own"})
    b.close()
    b, mine, asked, udp = leak_page("travel", {"type": "socks", "host": "127.0.0.1", "port": net.PLAIN_SOCKS}, "plain-socks")
    check("A SOCKS proxy without a sign-in works", wanted <= set(asked), asked)
    check("travel: nothing arrives any other way", mine and {e["via"] for e in mine} == {"plain-socks"} and not udp, udp)
    b.close()
    b, mine, asked, udp = leak_page("signed", {"type": "socks", "host": "127.0.0.1", "port": net.SOCKS_PROXY, "username": socks_user[0], "password": socks_user[1]}, "socks")
    facts["SOCKS proxy with a sign-in works"] = wanted <= set(asked)
    check("A SOCKS proxy with a sign-in never leaks, whether or not it works", not [e for e in mine if e["via"] == "direct"], facts["signed tab"])
    b.close()
    # The proxy is off: the page must fail.
    b = Browser("down", proxy={"type": "http", "host": "127.0.0.1", "port": 8109})
    began = time.time()
    b.obey(do="open", url=f"http://page-down.{net.ZONE}/page/down")
    tab = b.settle()
    check("When the proxy is off, the page fails instead of going direct",
          tab["problem"] and not [e for e in net.entries(began) if "down" in str(e["host"])], tab["problem"])
    b.close()
    began = time.time()
    b, mine, asked, udp = leak_page("control", None, "direct")
    b.obey(do="open", url=f"http://127.0.0.1:{net.WEB}/leak?s=control&stun=127.0.0.1:{net.STUN}")
    b.settle()
    time.sleep(8)
    direct = len([e for e in net.entries(began) if e["via"] == "udp"])
    check("Control: the recorder does see WebRTC when it is direct", direct, direct)
    b.close()


def dns():
    """Names must stay inside the proxy, and encrypted DNS must hide them. The recorder has to prove it is awake first."""
    b = Browser("dnsplain")
    b.obey(do="open", url="https://example.com/")
    tab = b.settle()
    check("A real secure page opens", tab["title"] and not tab["problem"], tab)
    b.close()
    b = Browser("dnshidden", secureDns="https://dns.quad9.net/dns-query")
    b.obey(do="open", url="https://example.org/")
    tab = b.settle()
    check("With encrypted DNS the page still opens", tab["title"] and not tab["problem"], tab)
    b.close()


def recorded(path):
    time.sleep(2)
    raw = path.read_bytes()

    def seen(name):
        return b"".join(bytes([len(p)]) + p.encode() for p in name.split(".")) in raw
    parts = ("page", "img", "fetch", "frame", "socket", "worker", "shared", "service", "beacon", "prefetch", "preconnect", "nextpage", "icon", "stun")
    check("Control: the recorder sees ordinary name lookups", seen("example.com") and seen(f"img-control.{net.ZONE}"),
          [seen("example.com"), seen(f"img-control.{net.ZONE}")])
    lost = [f"{p}-{s}" for s in ("work", "travel", "signed", "down", "loop-work") for p in parts if seen(f"{p}-{s}.{net.ZONE}")]
    check("No name from a proxied Space is ever looked up outside its proxy", not lost, lost)
    check("With encrypted DNS the name is hidden", not seen("example.org"), seen("example.org"))


def typed_text():
    window = lambda: subprocess.run(["xdotool", "search", "--sync", "--onlyvisible", "--pid", str(b.process.pid)], capture_output=True, text=True, timeout=20).stdout.split()[-1]
    press = lambda *a: (subprocess.run(["xdotool", *a], check=True, timeout=20), time.sleep(0.4))
    b = Browser("forms")
    began = time.time()
    b.obey(do="open", url=f"http://127.0.0.1:{net.WEB}/form")
    b.settle()

    def report(since):
        rows = [e for e in net.entries(since) if e.get("path") == "/report"]
        return rows[-1]["q"] if rows else None
    w = window()
    press("mousemove", "--window", w, "300", "60")
    press("click", "1")
    press("type", "--delay", "30", "marigold"); press("key", "Tab")
    press("type", "--delay", "30", HIDDEN); press("key", "Tab")
    press("type", "--delay", "30", "a half written story")
    time.sleep(2)
    typed = report(began)
    check("Typing reaches the page", typed and typed["name"] == "marigold" and typed["secret"] == str(len(HIDDEN)) and typed["story"] == "a half written story", typed)
    saved = work / "tab.json"
    b.obey(do="save", path=str(saved))
    time.sleep(2)
    check("A tab can be saved, readable only by its owner", saved.exists() and saved.stat().st_mode & 0o077 == 0)
    b.close(kill=True)
    again = time.time()
    b = Browser("forms")
    b.obey(do="open", restore=str(saved))
    b.settle()
    time.sleep(3)
    back = report(again)
    check("Typed text comes back after the app is killed", back and back["name"] == "marigold" and back["story"] == "a half written story", back)
    check("The password does not come back", back and back["secret"] == "0", back and back["secret"])
    everything = [p for p in work.rglob("*") if p.is_file()]
    holding = lambda word: [str(p.relative_to(work)) for p in everything if word.encode() in (d := p.read_bytes()) or word.encode("utf-16-le") in d]
    check("Control: the typed text is found in the saved files", holding("marigold"), holding("marigold"))
    check("The password is not in any saved file", not holding(HIDDEN), holding(HIDDEN))
    b.close()


def media():
    b = Browser("media")
    began = time.time()
    b.obey(do="open", url=f"http://127.0.0.1:{net.WEB}/media")
    b.settle()
    time.sleep(6)
    rows = [e["q"] for e in net.entries(began) if e.get("path") == "/media-report"]
    facts["media"] = rows[-1] if rows else None
    check("The page reports which video it can play", rows, rows)
    b.close()


def ten_tabs(addresses, name):
    b = Browser("tabs" + secrets.token_hex(2))
    time.sleep(3)
    idle = memory(b)
    steps, titles = [], []
    for i, address in enumerate(addresses, 1):
        b.obey(do="open", url=address)
        tab = b.settle()
        titles.append((tab["title"][:40], tab["problem"]))
        time.sleep(2)
        if i in (1, 5, 10):
            steps.append({"tabs": i, **memory(b)})
    for i in range(9):
        b.obey(do="freeze", index=i)
    time.sleep(8)
    asleep = memory(b)
    b.obey(do="select", index=0)
    first = b.settle()
    facts[name] = {"idle": idle, "steps": steps, "nine asleep": asleep, "titles": titles}
    check(f"{name}: ten tabs open, sleep and wake", all(t for t, _ in titles) and first["title"], {"mb": steps[-1]["total_mb"], "asleep": asleep["total_mb"]})
    b.close()


def main():
    global args
    p = argparse.ArgumentParser()
    p.add_argument("--app", required=True)
    p.add_argument("--capture", action="store_true")
    p.add_argument("--only")
    p.add_argument("--pages")
    p.add_argument("--out", default="linux-proof.json")
    args = p.parse_args()
    net.start()
    pcap, recorder = work / "dns.pcap", None
    if args.capture:
        recorder = subprocess.Popen(["sudo", "tcpdump", "-Z", "root", "-U", "-i", "any", "-w", str(pcap), "port", "53"], stderr=subprocess.DEVNULL)
        time.sleep(3)
    steps = {"sandbox": sandbox, "dns": dns, "spaces": spaces}
    if args.capture:
        steps["recorded"] = lambda: (subprocess.run(["sudo", "chmod", "a+r", str(pcap)], check=True), recorded(pcap))
    steps |= {"typed text": typed_text, "media": media,
              "tabs": lambda: ten_tabs([f"http://127.0.0.1:{net.WEB}/page/{i}" for i in range(1, 11)], "ten simple tabs")}
    if args.pages:
        steps["pages"] = lambda: ten_tabs([l.strip() for l in open(args.pages) if l.strip()], "ten real pages")
    if args.only == "refusal":
        steps = {"refusal": refusal}
    for name, step in steps.items():
        if args.only and name not in args.only.split(","):
            continue
        try:
            step()
        except Exception as error:
            check(f"{name}: finished", False, repr(error))
    if recorder:
        subprocess.run(["sudo", "kill", str(recorder.pid)])
    json.dump({"results": results, "facts": facts}, open(args.out, "w"), indent=1)
    print(json.dumps(facts, indent=1)[:9000])
    failed = [r[0] for r in results if not r[1]]
    print(f"\n{len(results) - len(failed)} of {len(results)} passed" + "".join("\nFAILED: " + f for f in failed))
    shutil.rmtree(work, ignore_errors=True)
    os._exit(bool(failed))


if __name__ == "__main__":
    main()
