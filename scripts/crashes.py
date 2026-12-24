#!/usr/bin/env python3
"""Simülatör çökme raporlarını kısa biçimde yazar: neden + çöken iş parçacığı."""
import glob, json, os
for f in sorted(glob.glob(os.path.expanduser("~/Library/Logs/DiagnosticReports/CapyTV*.ips"))):
    try:
        d = json.loads(open(f, errors="replace").read().split("\n", 1)[1])
    except Exception as e:
        print("okunamadı", f, e); continue
    print("==", os.path.basename(f), "| açılış", d.get("procLaunch"), "| çökme", d.get("captureTime"))
    print("  ", json.dumps(d.get("exception")), json.dumps(d.get("termination"))[:300], json.dumps(d.get("asi"))[:600])
    im = d.get("usedImages", [])
    t = next((t for t in d.get("threads", []) if t.get("triggered")), {"frames": []})
    for name, fr in (("istisna", d.get("lastExceptionBacktrace") or []), ("iş parçacığı " + str(t.get("queue") or t.get("name")), t["frames"])):
        if fr: print("  --", name)
        for x in fr[:28]:
            print("    ", im[x["imageIndex"]].get("name", "?") if x["imageIndex"] < len(im) else "?", x.get("symbol", hex(x.get("imageOffset", 0)))[:170], x.get("sourceFile", ""), x.get("sourceLine", ""))
