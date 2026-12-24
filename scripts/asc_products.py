#!/usr/bin/env python3
"""Premium ürünlerini (abonelik grubu, aylık, yıllık, ömür boyu) metadata.json'a göre açar ya da tamamlar."""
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

P = META["products"]
SHOT = os.path.join(ROOT, "appstore", "premium.png")
TERR = [t["id"] for t in every("/v1/territories?limit=200")]
TERR = [t for t in TERR if t != "CHN"]
print("Ülke:", len(TERR))

def shot(kind, owner_rel, owner_type, pid, have):
    data = open(SHOT, "rb").read()
    if have:
        if have["attributes"].get("sourceFileChecksum") == hashlib.md5(data).hexdigest(): print("  inceleme görseli güncel"); return
        api("DELETE", f"/v1/{kind}/{have['id']}")
    st, res = api("POST", f"/v1/{kind}", {"data": {"type": kind, "attributes": {"fileName": "premium.png", "fileSize": len(data)}, "relationships": {owner_rel: rel(owner_type, pid)}}})
    if not must("  inceleme görseli ayrıldı", st, res): return
    s = res["data"]
    for op in s["attributes"]["uploadOperations"]:
        r = urllib.request.Request(op["url"], data=data[op["offset"]: op["offset"] + op["length"]], method=op["method"])
        for h in op.get("requestHeaders", []): r.add_header(h["name"], h["value"])
        urllib.request.urlopen(r).read()
    must("  inceleme görseli yüklendi", *api("PATCH", f"/v1/{kind}/{s['id']}", {"data": {"type": kind, "id": s["id"], "attributes": {"uploaded": True, "sourceFileChecksum": hashlib.md5(data).hexdigest()}}}))

def point(path, usd):
    pts = every(path)
    for u in usd:
        for p in pts:
            if abs(float(p["attributes"]["customerPrice"]) - float(u)) < 0.001: print("  ABD fiyatı", u); return p["id"]
    problems.append("Fiyat noktası yok: " + str(usd)); return None

# ---- Henüz gönderilmemiş taslaktaki ürünler kilitlidir: taslağı boşalt (asc_submit yeniden ekler) ----
for x in every(f"/v1/reviewSubmissions?filter[app]={APP_ID}&filter[platform]=IOS"):
    if x["attributes"]["state"] == "READY_FOR_REVIEW":
        for i in every(f"/v1/reviewSubmissions/{x['id']}/items"): must("Taslaktan çıkarıldı", *api("DELETE", f"/v1/reviewSubmissionItems/{i['id']}"))

# ---- Abonelik grubu ----
g = next((x for x in every(f"/v1/apps/{APP_ID}/subscriptionGroups?limit=50") if x["attributes"]["referenceName"] == P["group"]["ref"]), None)
if not g:
    st, res = api("POST", "/v1/subscriptionGroups", {"data": {"type": "subscriptionGroups", "attributes": {"referenceName": P["group"]["ref"]}, "relationships": {"app": rel("apps", APP_ID)}}})
    if not must("Abonelik grubu", st, res): sys.exit(1)
    g = res["data"]
have = {x["attributes"]["locale"] for x in every(f"/v1/subscriptionGroups/{g['id']}/subscriptionGroupLocalizations")}
for loc, n in P["group"]["name"].items():
    if loc not in have: must(f"Grup adı {loc}", *api("POST", "/v1/subscriptionGroupLocalizations", {"data": {"type": "subscriptionGroupLocalizations", "attributes": {"locale": loc, "name": n}, "relationships": {"subscriptionGroup": rel("subscriptionGroups", g["id"])}}}))

subs = {x["attributes"]["productId"]: x["id"] for x in every(f"/v1/subscriptionGroups/{g['id']}/subscriptions?limit=50")}
for it in [x for x in P["items"] if "period" in x]:
    print("==", it["id"])
    pid = subs.get(it["id"])
    if not pid:
        st, res = api("POST", "/v1/subscriptions", {"data": {"type": "subscriptions", "attributes": {"name": it["ref"], "productId": it["id"], "familySharable": False, "subscriptionPeriod": it["period"], "reviewNote": P["note"], "groupLevel": 1}, "relationships": {"group": rel("subscriptionGroups", g["id"])}}})
        if not must("  abonelik", st, res): continue
        pid = res["data"]["id"]
    have = {x["attributes"]["locale"] for x in every(f"/v1/subscriptions/{pid}/subscriptionLocalizations")}
    for loc, (n, d) in it["loc"].items():
        if loc not in have: must(f"  metin {loc}", *api("POST", "/v1/subscriptionLocalizations", {"data": {"type": "subscriptionLocalizations", "attributes": {"locale": loc, "name": n, "description": d}, "relationships": {"subscription": rel("subscriptions", pid)}}}))
    st, res = api("GET", f"/v1/subscriptions/{pid}/subscriptionAvailability")
    if st != 200 or not res.get("data"):
        must("  ülkeler", *api("POST", "/v1/subscriptionAvailabilities", {"data": {"type": "subscriptionAvailabilities", "attributes": {"availableInNewTerritories": True}, "relationships": {"subscription": rel("subscriptions", pid), "availableTerritories": {"data": [{"type": "territories", "id": t} for t in TERR]}}}}))
    n = len(every(f"/v1/subscriptions/{pid}/prices?limit=200"))
    if n < len(TERR) + 1:  # Çin'de satılmaz ama abonelik fiyatı her ülke için ister
        pp = point(f"/v1/subscriptions/{pid}/pricePoints?filter[territory]=USA&limit=8000", it["usd"])
        if pp:
            st1, r1 = api("GET", f"/v1/subscriptions/{pid}/prices?include=territory&limit=200")
            done = {x["relationships"]["territory"]["data"]["id"] for x in r1.get("data", []) if x["relationships"]["territory"].get("data")}
            ids = [("USA", pp)] + [(x["relationships"]["territory"]["data"]["id"], x["id"]) for x in every(f"/v1/subscriptionPricePoints/{pp}/equalizations?include=territory&limit=200")]
            ok = 0
            for terr, x in ids:
                if terr in done: continue
                st, res = api("POST", "/v1/subscriptionPrices", {"data": {"type": "subscriptionPrices", "attributes": {"preserveCurrentPrice": False}, "relationships": {"subscription": rel("subscriptions", pid), "subscriptionPricePoint": rel("subscriptionPricePoints", x)}}})
                if st in (200, 201): ok += 1
                else: print("  fiyat", terr, st, json.dumps(res)[:300]); time.sleep(1)
            print("  fiyat yazılan ülke:", ok, "önceden:", len(done))
    # Durum bazen eksik görünür kalır; yeniden kaydetmek tazeler
    must("  yeniden kaydedildi", *api("PATCH", f"/v1/subscriptions/{pid}", {"data": {"type": "subscriptions", "id": pid, "attributes": {"reviewNote": P["note"]}}}))
    st, res = api("GET", f"/v1/subscriptions/{pid}/appStoreReviewScreenshot")
    shot("subscriptionAppStoreReviewScreenshots", "subscription", "subscriptions", pid, st == 200 and res.get("data"))

for it in [x for x in P["items"] if "period" not in x]:
    print("==", it["id"])
    pid = next((x["id"] for x in every(f"/v1/apps/{APP_ID}/inAppPurchasesV2?limit=50") if x["attributes"]["productId"] == it["id"]), None)
    if not pid:
        st, res = api("POST", "/v2/inAppPurchases", {"data": {"type": "inAppPurchases", "attributes": {"name": it["ref"], "productId": it["id"], "inAppPurchaseType": "NON_CONSUMABLE", "reviewNote": P["note"], "familySharable": False}, "relationships": {"app": rel("apps", APP_ID)}}})
        if not must("  ürün", st, res): continue
        pid = res["data"]["id"]
    have = {x["attributes"]["locale"] for x in every(f"/v2/inAppPurchases/{pid}/inAppPurchaseLocalizations")}
    for loc, (n, d) in it["loc"].items():
        if loc not in have: must(f"  metin {loc}", *api("POST", "/v1/inAppPurchaseLocalizations", {"data": {"type": "inAppPurchaseLocalizations", "attributes": {"locale": loc, "name": n, "description": d}, "relationships": {"inAppPurchaseV2": rel("inAppPurchases", pid)}}}))
    st, res = api("GET", f"/v2/inAppPurchases/{pid}/inAppPurchaseAvailability")
    if st != 200 or not res.get("data"):
        must("  ülkeler", *api("POST", "/v1/inAppPurchaseAvailabilities", {"data": {"type": "inAppPurchaseAvailabilities", "attributes": {"availableInNewTerritories": True}, "relationships": {"inAppPurchase": rel("inAppPurchases", pid), "availableTerritories": {"data": [{"type": "territories", "id": t} for t in TERR]}}}}))
    st, res = api("GET", f"/v2/inAppPurchases/{pid}/iapPriceSchedule?include=manualPrices")
    if st != 200 or not res.get("included"):
        pp = point(f"/v2/inAppPurchases/{pid}/pricePoints?filter[territory]=USA&limit=8000", it["usd"])
        if pp: must("  fiyat", *api("POST", "/v1/inAppPurchasePriceSchedules", {"data": {"type": "inAppPurchasePriceSchedules", "relationships": {"inAppPurchase": rel("inAppPurchases", pid), "baseTerritory": rel("territories", "USA"), "manualPrices": {"data": [{"type": "inAppPurchasePrices", "id": "${p}"}]}}},
            "included": [{"type": "inAppPurchasePrices", "id": "${p}", "attributes": {"startDate": None}, "relationships": {"inAppPurchaseV2": rel("inAppPurchases", pid), "inAppPurchasePricePoint": rel("inAppPurchasePricePoints", pp)}}]}))
    must("  yeniden kaydedildi", *api("PATCH", f"/v2/inAppPurchases/{pid}", {"data": {"type": "inAppPurchases", "id": pid, "attributes": {"reviewNote": P["note"]}}}))
    st, res = api("GET", f"/v2/inAppPurchases/{pid}/appStoreReviewScreenshot")
    shot("inAppPurchaseAppStoreReviewScreenshots", "inAppPurchaseV2", "inAppPurchases", pid, st == 200 and res.get("data"))

time.sleep(10)
print("== Son durum")
for x in every(f"/v1/subscriptionGroups/{g['id']}/subscriptions"): print(x["attributes"]["productId"], x["attributes"]["state"], "fiyat:", len(every(f"/v1/subscriptions/{x['id']}/prices?limit=200")))
for x in every(f"/v1/apps/{APP_ID}/inAppPurchasesV2"): print(x["attributes"]["productId"], x["attributes"]["state"])
print("Sorunlar:" if problems else "Tümü tamam", *problems, sep="\n- ")
sys.exit(1 if problems else 0)
