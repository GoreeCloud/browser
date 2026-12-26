"""Milestone 0: drives the proof build and records what really happened.

On an emulator it also records every packet that leaves, so a leak has nowhere to hide:
  python3 engine_proof.py --serial emulator-5580 --apk app-x86_64-proof.apk --capture net.pcap
On a phone over USB it checks everything that needs no root:
  python3 engine_proof.py --serial SERIAL --phone --pages pages.txt
"""
import argparse, base64, json, pathlib, re, secrets, struct, subprocess, sys, time
sys.path.insert(0, str(pathlib.Path(__file__).parents[2] / "tests"))
import proof_net as net

PACKAGE = "com.goreecloud.browser.proof"
HIDDEN = "q" + secrets.token_hex(5)  # typed into the password box, then looked for in every saved file
args = None
results, facts = [], {}


def adb(*command, check=True, timeout=120):
    done = subprocess.run(["adb", "-s", args.serial, *command], capture_output=True, text=True, timeout=timeout)
    if check and done.returncode:
        raise RuntimeError(f"adb {command[:3]}: {done.stderr or done.stdout}")
    return done.stdout


def shell(command, **kw):
    return adb("shell", command, **kw)


def touch(command):
    """Taps and typing go to our own page only, never to whatever else is on the screen."""
    front = shell("dumpsys activity activities | grep -E 'topResumedActivity|ResumedActivity:' | head -1")
    if PACKAGE not in front:
        raise RuntimeError("Another app is in front, so nothing was typed")
    shell("input " + command)


def control(method, **values):
    arg = base64.b64encode(json.dumps(values).encode()).decode()
    out = shell(f"content call --uri content://{PACKAGE}.controls --method {method} --arg {arg}")
    found = re.search(r"b64=([A-Za-z0-9+/=]+)", out)
    if not found:
        raise RuntimeError(f"{method}: {out[-600:]}")
    answer = json.loads(base64.b64decode(found[1]))
    if "error" in answer:
        raise RuntimeError(f"{method}: {answer['error']}")
    return answer


def check(name, ok, detail=""):
    results.append((name, bool(ok), str(detail)[:900]))
    print(("PASS " if ok else "FAIL ") + name + (f"  [{str(detail)[:900]}]" if detail != "" else ""), flush=True)


def until(test, seconds=40, every=1.0):
    end = time.time() + seconds
    while time.time() < end:
        value = test()
        if value:
            return value
        time.sleep(every)
    return None


def restart(clear_tabs=False, **options):
    shell(f"am force-stop {PACKAGE}")
    if options:
        control("options", **options)
        shell(f"am force-stop {PACKAGE}")
    control("settings", ready=True, tip=9)  # setup and tips have their own tests in screens.py
    start = shell(f"am start -W -n {PACKAGE}/com.goreecloud.browser.MainActivity")
    status = until(lambda: (s := control("status"))["ready"] and s, 60)
    if clear_tabs and status:
        for _ in status["tabs"]:
            control("close", index=0)
    return status or control("status"), re.search(r"TotalTime: (\d+)", start)


def settled(index=None, seconds=60):
    def test():
        s = control("status")
        tab = s["tabs"][s["selected"] if index is None else index]
        return s if tab["placed"] and not tab["loading"] and (tab["title"] or tab["problem"]) else None
    return until(test, seconds)


def processes():
    rows = []
    for line in shell("ps -A -o USER,PID,LABEL,NAME").splitlines()[1:]:
        user, pid, label, name = line.split(None, 3)
        if name.startswith(PACKAGE) or name.startswith("com.goreecloud.browser"):
            rows.append({"user": user, "pid": pid, "label": label, "name": name})
    return rows


def memory():
    total, parts = 0, []
    for p in processes():
        found = re.search(r"TOTAL PSS:\s+(\d+)", shell(f"dumpsys meminfo {p['pid']}", check=False))
        swap = re.search(r"TOTAL SWAP PSS:\s+(\d+)", shell(f"dumpsys meminfo {p['pid']}", check=False))
        kb = int(found[1]) if found else 0
        parts.append((p["name"].split(":")[-1], kb // 1024, int(swap[1]) // 1024 if swap else 0))
        total += kb
    free = re.search(r"MemAvailable:\s+(\d+)", shell("cat /proc/meminfo"))
    return {"total_mb": total // 1024, "processes": parts, "available_mb": int(free[1]) // 1024}


def packets(path):
    """Yields (ip protocol, source port, target address, target port, payload) for every packet."""
    data = open(path, "rb").read()
    order = "<" if data[:4] in (b"\xd4\xc3\xb2\xa1", b"\x4d\x3c\xb2\xa1") else ">"
    link = struct.unpack(order + "I", data[20:24])[0]
    at = 24
    while at + 16 <= len(data):
        size = struct.unpack(order + "I", data[at + 8:at + 12])[0]
        frame, at = data[at + 16:at + 16 + size], at + 16 + size
        ip = frame[{1: 14, 113: 16, 276: 20}.get(link, 0):]
        if len(ip) >= 40 and ip[0] >> 4 == 6:
            kind, target, body = ip[6], ip[24:40].hex(), ip[40:]
        elif len(ip) >= 20 and ip[0] >> 4 == 4:
            kind, target, body = ip[9], ".".join(map(str, ip[16:20])), ip[(ip[0] & 15) * 4:]
        else:
            continue
        if kind in (6, 17) and len(body) >= 8:
            start = 8 if kind == 17 else (body[12] >> 4) * 4 if len(body) > 12 else 20
            yield kind, *struct.unpack(">H", body[:2]), target, *struct.unpack(">H", body[2:4]), body[start:]


def looked_up(*names):
    """Which of these names were asked for over ordinary, readable DNS."""
    seen = set()
    for proto, _, _, port, body in packets(args.capture):
        if port == 53:
            for name in names:
                if b"".join(bytes([len(p)]) + p.encode() for p in name.split(".")) in body:
                    seen.add(name)
    return seen


def names_seen():
    """Every name asked for so far, by any app. It shows what the engine contacts by itself."""
    seen = set()
    for proto, _, _, port, body in packets(args.capture):
        at, parts = 12, []
        while port == 53 and proto == 17 and at < len(body) and body[at]:
            parts.append(body[at + 1:at + 1 + body[at]].decode(errors="replace")); at += body[at] + 1
        if parts: seen.add(".".join(parts))
    return sorted(seen)


def sandbox():
    rows = processes()
    pages = [p for p in rows if "tab" in p["name"].lower()]
    facts["processes"] = rows
    check("Pages run in their own processes", pages, [p["name"].split(":")[-1] for p in rows])
    check("The page sandbox is on for every page process",
          pages and all("isolated_app" in p["label"] and re.search(r"_a?i\d+$", p["user"]) for p in pages),
          sorted({(p["user"], p["label"]) for p in pages}))


def spaces(home):
    http_user, socks_user = net.SIGN_IN["http"], net.SIGN_IN["socks"]
    where = {"personal": None,
             "work": {"type": "http", "host": home, "port": net.HTTP_PROXY, "username": http_user[0], "password": http_user[1]},
             "travel": {"type": "socks", "host": home, "port": net.SOCKS_PROXY, "username": socks_user[0], "password": socks_user[1]},
             # Nothing has ever listened here.
             "down": {"type": "http", "host": home, "port": 8109}}
    status, _ = restart(clear_tabs=True, spaces=where, testWorkers=True)
    check("Every guard is set before a page opens", status["guards"] and all(v is True for v in status["guards"].values()), status["guards"])
    began = time.time()
    for space, via in (("work", "http"), ("travel", "socks")):
        control("open", url=f"http://page-{space}.{net.ZONE}/leak?s={space}&stun={home}:{net.STUN}", space=space)
        settled()
        time.sleep(12)
        mine = [e for e in net.entries(began) if f"-{space}." in str(e["host"])]
        asked = sorted({e["host"].split(".")[0].rsplit("-", 1)[0] for e in mine if not e.get("refused")})
        check(f"{space}: the page and its parts arrive through its own proxy", {"page", "img", "fetch", "frame", "socket", "worker"} <= set(asked), asked)
        check(f"{space}: nothing arrives any other way", mine and {e["via"] for e in mine} == {via}, sorted({(e["via"], e["host"]) for e in mine if e["via"] != via}))
        facts[f"{space} notes"] = [e["q"] for e in mine if e.get("path") == "/note"]
        facts[f"{space} arrived"] = asked
    if not args.phone:
        check("No WebRTC packet skips the proxy", not [e for e in net.entries(began) if e["via"] == "udp"])
    # The same site in two Spaces: a background worker there could belong to either one.
    began = time.time()
    for space in ("work", "travel"):
        control("open", url=f"http://both.{net.ZONE}/leak?s=both{space}&stun={home}:{net.STUN}", space=space)
        settled()
        time.sleep(8)
    wrong = [(e["via"], e["host"]) for e in net.entries(began)
             if ("-bothwork." in str(e["host"]) and e["via"] != "http") or ("-bothtravel." in str(e["host"]) and e["via"] != "socks")]
    check("One site open in two Spaces never crosses over", not wrong, wrong)
    facts["both arrived"] = sorted({(e["via"], str(e["host"]).split(".")[0]) for e in net.entries(began)})
    # Positive controls: the same page with a direct connection must be seen by every recorder.
    began = time.time()
    control("open", url=f"http://{home}:{net.WEB}/leak?s=control&stun={home}:{net.STUN}", space="personal")
    settled()
    time.sleep(12)
    check("Control: the direct Space connects directly", any(e["via"] == "direct" for e in net.entries(began)))
    facts["control udp"] = len([e for e in net.entries(began) if e["via"] == "udp"])
    if not args.phone:  # video call packets cannot travel over the USB link
        check("Control: the recorder does see WebRTC when it is direct", facts["control udp"] > 0, facts["control udp"])


def recorded():
    if args.capture:
        names = [f"{n}-{s}.{net.ZONE}" for s in ("work", "travel", "bothwork", "bothtravel", "down") for n in
                 ("page", "img", "fetch", "frame", "socket", "worker", "shared", "service", "beacon", "prefetch", "preconnect", "nextpage", "icon", "stun")]
        control_names = [f"{n}-control.{net.ZONE}" for n in ("img", "fetch", "frame", "socket", "worker", "prefetch", "stun")]
        time.sleep(2)
        seen = looked_up(*control_names)
        check("Control: the recorder does see name lookups when they are direct", f"img-control.{net.ZONE}" in seen, sorted(seen))
        check("No name from a proxied Space is ever looked up outside its proxy", not looked_up(*names, f"both.{net.ZONE}"), sorted(looked_up(*names, f"both.{net.ZONE}")))
        zone = net.ZONE.split(".")[0].encode()
        # Traffic to a proxy, and the proxy's own replies, are where these names belong.
        stray = [(p, dst, port) for p, source, dst, port, body in packets(args.capture)
                 if not {source, port} & {net.HTTP_PROXY, net.SOCKS_PROXY} and any(s in body for s in (b"-work." + zone, b"-travel." + zone))]
        check("No other packet carries a proxied Space's names", not stray, stray[:5])


def proxy_down():
    began = time.time()
    control("open", url=f"http://page-down.{net.ZONE}/page/down", space="down")
    status = settled()
    time.sleep(5)
    came = [e for e in net.entries(began) if "-down." in str(e["host"])]
    problem = status and status["tabs"][status["selected"]]["problem"]
    check("When the proxy is off, the page fails instead of going direct", not came and problem, (problem, came))


def dns():
    """Encrypted DNS: the name being visited must not be readable on the network."""
    restart(clear_tabs=True, secureDns="")
    control("open", url="https://example.com/")
    status = settled()
    time.sleep(3)
    before = looked_up("example.com")
    facts["every name looked up"] = names_seen()
    check("A real secure page opens", status and status["tabs"][status["selected"]]["secure"], status and status["tabs"][status["selected"]])
    check("Control: ordinary DNS shows the name", "example.com" in before)
    began = len(list(packets(args.capture)))
    restart(clear_tabs=True, secureDns="https://dns.quad9.net/dns-query")
    control("open", url="https://example.net/")
    status = settled()
    time.sleep(3)
    check("With encrypted DNS the page still opens", status and status["tabs"][status["selected"]]["secure"], status and status["tabs"][status["selected"]]["problem"])
    seen = looked_up("example.net", "dns.quad9.net")
    check("With encrypted DNS the name is hidden", "example.net" not in seen, sorted(seen))
    extra = [n for n in names_seen() if re.search(r"telemetry|portal-detection|push[.]services|location[.]services|cloudflare-dns|incoming[.]", n)]
    check("The engine sends no statistics and runs no checks of its own", not extra, extra)
    facts["dns packets"] = [began, len(list(packets(args.capture)))]


def typed_text(home):
    restart(clear_tabs=True, spaces={"personal": None})
    began = time.time()
    control("open", url=f"http://{home}:{net.WEB}/form")
    settled()
    size = list(map(int, re.search(r"(\d+)x(\d+)", shell("wm size").splitlines()[-1]).groups()))
    density = int(re.findall(r"\d+", shell("wm density"))[-1])

    def report(since):
        rows = [e for e in net.entries(since) if e.get("path") == "/report"]
        return rows[-1]["q"] if rows else None

    def tapped():
        # The address bar takes 72 dp at the top, so the first field on the page is below that.
        touch(f"tap {size[0] // 2} {size[1] * 7 // 100 + 60 + 72 * density // 160}")
        time.sleep(2)
        r = report(began)
        return r and r.get("at") == "name" and r
    where = until(tapped, 20)
    check("The page takes the keyboard", where, report(began))
    touch("text marigold")
    touch("keyevent 61"); touch("text " + HIDDEN)
    touch("keyevent 61"); touch("text a%shalf%swritten%sstory")
    time.sleep(2)
    typed = report(began)
    check("Typing reaches the page", typed and typed["name"] == "marigold" and typed["secret"] == str(len(HIDDEN)) and typed["story"] == "a half written story", typed)
    control("flush")
    time.sleep(2)
    again = time.time()
    restart()
    back = until(lambda: report(again + 1), 40)
    time.sleep(3)
    back = report(again + 1)
    check("Typed text comes back after the app is killed", back and back["name"] == "marigold" and back["story"] == "a half written story", back)
    check("The password does not come back", back and back["secret"] == "0", back and back["secret"])
    if args.capture:
        found = shell(f"grep -rlaE '{HIDDEN}' /data/data/{PACKAGE} || true").split()
        kept = shell(f"grep -rlaE 'marigold' /data/data/{PACKAGE} || true").split()
        plain = shell(f"grep -rlaE 'rewind_days|\"tip\"' /data/data/{PACKAGE} || true").split()
        check("Control: the search does find ordinary saved text", plain, plain)
        check("Typed text is encrypted wherever it is saved", not kept, kept)
        check("The password is not in any saved file", not found, found)


def ten_tabs(addresses, name, **options):
    status, total = restart(clear_tabs=True, spaces={"personal": None}, **options)
    time.sleep(5)
    idle = memory()
    timings, steps = [], []
    for i, address in enumerate(addresses, 1):
        t = time.time()
        control("open", url=address)
        ok = settled(seconds=60)
        timings.append(round(time.time() - t, 1) if ok else None)
        time.sleep(3)
        if i in (1, 5, 10):
            m = memory()
            s = control("status")
            steps.append({"tabs": i, "total_mb": m["total_mb"], "available_mb": m["available_mb"], "swapped_mb": sum(p[2] for p in m["processes"]), "live": sum(t["live"] for t in s["tabs"]), "processes": len(m["processes"])})
    final = control("status")
    after = memory()
    for index in (0, 4, 9):
        control("select", index=index)
        settled(seconds=60)
    alive = control("status")
    facts[name] = {"start_ms": total and int(total[1]), "idle_mb": idle["total_mb"], "steps": steps, "seconds": timings,
                   "breakdown": after["processes"], "titles": [(t["title"][:40], t["problem"]) for t in final["tabs"]],
                   "live_after_return": sum(t["live"] for t in alive["tabs"])}
    check(f"{name}: ten tabs open and the app stays up", len(alive["tabs"]) == len(addresses) and all(t["title"] for t in alive["tabs"]),
          {"mb": steps[-1]["total_mb"], "live": steps[-1]["live"], "idle": idle["total_mb"]})


def killed_page():
    """Kill a page's process, as Android does when memory is short."""
    control("select", index=0)
    settled()
    pages = [p for p in processes() if "tab" in p["name"].lower()]
    shell("kill -9 " + " ".join(p["pid"] for p in pages))
    time.sleep(4)
    control("select", index=1)
    status = settled()
    check("The app survives losing its page processes, and a tab comes back", status and status["tabs"][1]["title"] and status["tabs"][1]["live"],
          [(t["live"], t["problem"]) for t in status["tabs"]] if status else "")


def steady():
    log = shell(f"logcat -d -T '{steady.since}' ActivityManager:E AndroidRuntime:E '*:S'", check=False)
    bad = [l[:200] for l in log.splitlines() if PACKAGE in l and ("ANR in" in l or "Process: " in l)]
    check("Browser never froze or crashed", not bad, bad)


def permissions_used():
    listing = shell(f"dumpsys package {PACKAGE}")
    facts["permissions"] = sorted(set(re.findall(r"^\s+(android\.permission\.[A-Z_]+)", listing, re.M)))


def main():
    global args
    p = argparse.ArgumentParser()
    p.add_argument("--serial", required=True)
    p.add_argument("--apk")
    p.add_argument("--capture")
    p.add_argument("--phone", action="store_true")
    p.add_argument("--pages")
    p.add_argument("--only", help="step names, separated by commas")
    p.add_argument("--out", default="proof.json")
    p.add_argument("--shots")
    args = p.parse_args()
    net.start()
    home = "127.0.0.1" if args.phone else "10.0.2.2"
    if args.phone:
        for port in (net.WEB, net.HTTP_PROXY, net.SOCKS_PROXY):
            adb("reverse", f"tcp:{port}", f"tcp:{port}")
    if args.apk:
        print(adb("install", "-r", "--user", "0", args.apk, timeout=600).strip())
    simple = [f"http://{home}:{net.WEB}/page/{i}" for i in range(1, 11)]
    real = [l.strip() for l in open(args.pages) if l.strip()] if args.pages else None
    steps = [("start", lambda: restart(clear_tabs=True, spaces={"personal": None}))]
    if not args.phone:
        # The emulator's own home screen can freeze and cover the page with a message.
        # Those messages are hidden, and steady() checks that Browser itself never freezes or crashes.
        shell("settings put global hide_error_dialogs 1; am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS")
        steady.since = shell("date '+%m-%d %H:%M:%S.000'").strip()
    if args.capture:
        # The emulator records its mobile connection, not its Wi-Fi.
        shell("svc wifi disable; svc data enable; settings put global private_dns_mode off")
        time.sleep(15)
        steps.append(("dns", dns))
    steps += [("spaces", lambda: spaces(home)), ("proxy down", proxy_down), ("recorded names", recorded), ("typed text", lambda: typed_text(home)),
              ("simple tabs", lambda: ten_tabs(simple, "ten simple tabs"))]
    if real:
        steps += [("real tabs", lambda: ten_tabs(real, "ten real pages")),
                  ("middle tabs", lambda: ten_tabs(real, "ten real pages, only sensitive sites apart", isolation=2)),
                  ("shared tabs", lambda: ten_tabs(real, "ten real pages, sites sharing processes", isolateSites=False))]
    steps += [("sandbox", sandbox)]
    if not args.phone:
        steps += [("killed", killed_page), ("steady", steady)]
    steps.append(("permissions", permissions_used))
    for name, step in steps:
        if args.only and name not in args.only.split(","):
            continue
        try:
            step()
        except Exception as error:
            check(f"{name}: finished", False, repr(error))
        if args.shots:
            with open(f"{args.shots}/{name.replace(' ', '-').replace(',', '')}.png", "wb") as f:
                f.write(subprocess.run(["adb", "-s", args.serial, "exec-out", "screencap", "-p"], capture_output=True).stdout)
    if args.phone:
        for port in (net.WEB, net.HTTP_PROXY, net.SOCKS_PROXY):
            adb("reverse", "--remove", f"tcp:{port}", check=False)
    shell(f"am force-stop {PACKAGE}")
    json.dump({"results": results, "facts": facts}, open(args.out, "w"), indent=1)
    print(json.dumps(facts, indent=1)[:9000])
    failed = [r[0] for r in results if not r[1]]
    print(f"\n{len(results) - len(failed)} of {len(results)} passed" + "".join("\nFAILED: " + f for f in failed))
    sys.exit(bool(failed))


if __name__ == "__main__":
    main()
