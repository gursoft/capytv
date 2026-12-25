#!/usr/bin/env python3
"""İçerik hakkı, yaş derecelendirmesi ve satış ülkeleri."""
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

must("İçerik hakkı beyanı", *api("PATCH", f"/v1/apps/{APP_ID}", {"data": {"type": "apps", "id": APP_ID, "attributes": {"contentRightsDeclaration": META["contentRights"]}}}))
INFO = next(i for i in every(f"/v1/apps/{APP_ID}/appInfos") if i["attributes"].get("appStoreState") != "READY_FOR_SALE")["id"]
st, res = api("GET", f"/v1/appInfos/{INFO}/ageRatingDeclaration")
A = res["data"]; have = A["attributes"]; print("Sorular:", have)
no = ["alcoholTobaccoOrDrugUseOrReferences", "contests", "gamblingSimulated", "gunsOrOtherWeapons", "medicalOrTreatmentInformation", "profanityOrCrudeHumor", "sexualContentGraphicAndNudity", "sexualContentOrNudity", "horrorOrFearThemes", "matureOrSuggestiveThemes", "violenceCartoonOrFantasy", "violenceRealisticProlongedGraphicOrSadistic", "violenceRealistic"]
val = {k: "NONE" for k in no}
val.update({k: False for k in ("advertising", "gambling", "healthOrWellnessTopics", "lootBox", "messagingAndChat", "ageAssurance", "unrestrictedWebAccess", "userGeneratedContent", "socialMedia", "sharedLocation", "datingAndRelationships")})
val["parentalControls"] = True   # PIN, çocuk profili ve günlük süre
# Örnek filmler (Sintel, Tears of Steel) çizgi/fantastik dövüş sahneleri içerir
val["violenceCartoonOrFantasy"] = "INFREQUENT_OR_MILD"
must("Yaş derecelendirmesi", *api("PATCH", f"/v1/ageRatingDeclarations/{A['id']}", {"data": {"type": "ageRatingDeclarations", "id": A["id"], "attributes": val}}))
st, res = api("GET", f"/v1/appInfos/{INFO}"); print("Yaş:", res["data"]["attributes"].get("appStoreAgeRating"))
st, res = api("GET", f"/v1/apps/{APP_ID}/appAvailabilityV2")
if st != 200:
    ids = [t["id"] for t in every("/v1/territories?limit=200")]
    must(f"Satış ülkeleri: {len(ids)}", *api("POST", "/v2/appAvailabilities", {"data": {"type": "appAvailabilities", "attributes": {"availableInNewTerritories": True},
        "relationships": {"app": rel("apps", APP_ID), "territoryAvailabilities": {"data": [{"type": "territoryAvailabilities", "id": "${%s}" % i} for i in ids]}}},
        "included": [{"type": "territoryAvailabilities", "id": "${%s}" % i, "attributes": {"available": i != "CHN"}, "relationships": {"territory": rel("territories", i)}} for i in ids]}))
else: print("Satış ülkeleri önceden seçilmiş")
print("Sorunlar:" if problems else "Tümü tamam", *problems, sep="\n- "); sys.exit(1 if problems else 0)
