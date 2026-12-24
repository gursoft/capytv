#!/usr/bin/env python3
"""Sürümü ve Premium ürünlerini denetler; SUBMIT=yes ise birlikte incelemeye gönderir."""
import hashlib, json, os, sys, time, urllib.error, urllib.request
import jwt

KEY_ID, ISSUER = os.environ["ASC_KEY_ID"], os.environ["ASC_ISSUER_ID"]
KEY = open(os.environ["ASC_KEY_PATH"]).read()
BUNDLE_ID = os.environ.get("BUNDLE_ID", "com.gursoft.capytv")
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
META = json.load(open(os.path.join(ROOT, "appstore", "metadata.json"), encoding="utf-8"))
SHOT_TYPE = "APP_IPHONE_67"
problems = []

def token():
    now = int(time.time())
    return jwt.encode({"iss": ISSUER, "iat": now, "exp": now + 1100, "aud": "appstoreconnect-v1"},
                      KEY, algorithm="ES256", headers={"kid": KEY_ID, "typ": "JWT"})

def api(method, path, body=None, ok=(200, 201, 204)):
    url = path if path.startswith("http") else "https://api.appstoreconnect.apple.com" + path
    req = urllib.request.Request(url, method=method, data=json.dumps(body).encode() if body is not None else None)
    req.add_header("Authorization", "Bearer " + token())
    req.add_header("Content-Type", "application/json")
    try:
        with urllib.request.urlopen(req) as r:
            raw = r.read()
            return r.status, (json.loads(raw) if raw else {})
    except urllib.error.HTTPError as e:
        raw = e.read()
        try: data = json.loads(raw)
        except Exception: data = {"raw": raw.decode(errors="replace")}
        return e.code, data

def must(label, st, res, ok=(200, 201, 204)):
    if st not in ok:
        msg = f"{label}: HTTP {st} {json.dumps(res, ensure_ascii=False)[:900]}"
        print("::warning::" + msg); problems.append(msg)
        return False
    print(f"✓ {label}")
    return True

st, res = api("GET", f"/v1/apps?filter[bundleId]={BUNDLE_ID}")
APP_ID = next(a for a in res["data"] if a["attributes"]["bundleId"] == BUNDLE_ID)["id"]

def every(path):
    out = []
    while path:
        st, res = api("GET", path)
        if st != 200: print("  okunamadı", path[:120], st, json.dumps(res)[:300]); break
        out += res.get("data", []); path = res.get("links", {}).get("next")
    return out
def rel(t, i): return {"data": {"type": t, "id": i}}

st, res = api("GET", f"/v1/apps/{APP_ID}/appStoreVersions?filter[platform]=IOS&limit=1&include=build")
V = res["data"][0]; VER = V["id"]
print("Sürüm", V["attributes"]["versionString"], V["attributes"]["appStoreState"], "yayın:", V["attributes"]["releaseType"], "derleme", [i["attributes"]["version"] for i in res.get("included", []) if i["type"] == "builds"])
for l in every(f"/v1/appStoreVersions/{VER}/appStoreVersionLocalizations"):
    _, s = api("GET", f"/v1/appStoreVersionLocalizations/{l['id']}/appScreenshotSets?include=appScreenshots")
    print("Görseller", l["attributes"]["locale"], [(i["attributes"]["fileName"], i["attributes"]["assetDeliveryState"]["state"]) for i in s.get("included", [])])
items = [("appStoreVersion", "appStoreVersions", VER)]
def latest(path, name, typ):
    v = every(path)
    print(name, [(x["id"], x["attributes"]) for x in v][:3])
    if v: items.append((name, typ, v[-1]["id"] if len(v) == 1 else max(v, key=lambda x: str(x["attributes"].get("version") or x["attributes"].get("createdDate") or ""))["id"]))
    else: problems.append("Sürümü yok: " + path)
for g in every(f"/v1/apps/{APP_ID}/subscriptionGroups"):
    print("Grup metinleri", [y["attributes"] for y in every(f"/v1/subscriptionGroups/{g['id']}/subscriptionGroupLocalizations")])
    latest(f"/v1/subscriptionGroups/{g['id']}/versions", "subscriptionGroupVersion", "subscriptionGroupVersions")
    for x in every(f"/v1/subscriptionGroups/{g['id']}/subscriptions"):
        print(x["attributes"]["productId"], x["attributes"]["state"], x["attributes"])
        for part in ("subscriptionLocalizations", "appStoreReviewScreenshot", "subscriptionAvailability"):
            a, r = api("GET", f"/v1/subscriptions/{x['id']}/{part}"); d = r.get("data"); print("  ", part, a, [y["attributes"] for y in d] if isinstance(d, list) else {k: v for k, v in (d or {}).get("attributes", {}).items() if k != "uploadOperations"} if d else str(r)[:200])
        latest(f"/v1/subscriptions/{x['id']}/versions", "subscriptionVersion", "subscriptionVersions")
for x in every(f"/v1/apps/{APP_ID}/inAppPurchasesV2"):
    print(x["attributes"]["productId"], x["attributes"]["state"]); latest(f"/v2/inAppPurchases/{x['id']}/versions", "inAppPurchaseVersion", "inAppPurchaseVersions")
subs = every(f"/v1/reviewSubmissions?filter[app]={APP_ID}&filter[platform]=IOS")
print("Gönderimler", [(s["attributes"]["state"], s["attributes"].get("submittedDate")) for s in subs])
if problems: print("Sorunlar:", *problems, sep="\n- ")
if os.environ.get("SUBMIT") != "yes": sys.exit(0)
if problems: sys.exit(1)
if any(s["attributes"]["state"] in ("WAITING_FOR_REVIEW", "IN_REVIEW") for s in subs): print("Zaten incelemede"); sys.exit(0)
sub = next((s for s in subs if s["attributes"]["state"] == "READY_FOR_REVIEW"), None)
if not sub:
    st, res = api("POST", "/v1/reviewSubmissions", {"data": {"type": "reviewSubmissions", "attributes": {"platform": "IOS"}, "relationships": {"app": rel("apps", APP_ID)}}})
    if not must("Gönderim oluştur", st, res): sys.exit(1)
    sub = res["data"]
SUB = sub["id"]
have = {d["id"] for i in every(f"/v1/reviewSubmissions/{SUB}/items?include=appStoreVersion,subscriptionVersion,subscriptionGroupVersion,inAppPurchaseVersion") for r in i.get("relationships", {}).values() for d in [r.get("data")] if isinstance(d, dict)}
for name, typ, i in items:
    if i in have: print("zaten ekli", name); continue
    must(f"Eklendi: {name}", *api("POST", "/v1/reviewSubmissionItems", {"data": {"type": "reviewSubmissionItems", "relationships": {"reviewSubmission": rel("reviewSubmissions", SUB), name: rel(typ, i)}}}))
if problems: print("Eksik var, gönderilmedi"); sys.exit(1)
ok = must("İncelemeye gönderildi", *api("PATCH", f"/v1/reviewSubmissions/{SUB}", {"data": {"type": "reviewSubmissions", "id": SUB, "attributes": {"submitted": True}}}))
time.sleep(5)
st, res = api("GET", f"/v1/reviewSubmissions/{SUB}"); print("Durum:", res["data"]["attributes"])
sys.exit(0 if ok else 1)
