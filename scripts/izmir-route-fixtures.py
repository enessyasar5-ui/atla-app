"""Izmir'in gercek guzergahlarinin Google Routes adimlarini test verisi olarak kaydeder.

Kullanim (proje kokunde):  python scripts/izmir-route-fixtures.py
Cikti: src/test/resources/izmir-routes.json  → RoadRulesFieldTest bunu okur ve
       target/izmir-rota-raporu.md raporunu uretir (her rotada nerede yolcu alinabilir).
Anahtar .env'deki APP_GOOGLE_MAPS_API_KEY'den okunur. ~25 Routes cagrisi yapar.
"""
import json
import pathlib
import urllib.request

ROOT = pathlib.Path(__file__).resolve().parent.parent
PLACES = {
    "Menemen": (38.6076, 27.0700), "Çiğli AOSB": (38.5000, 27.0300), "Çiğli": (38.4950, 27.0700),
    "Mavişehir": (38.4730, 27.0780), "Bostanlı": (38.4600, 27.0960), "Karşıyaka Çarşı": (38.4591, 27.1150),
    "Bayraklı": (38.4475, 27.1700), "Bornova Metro": (38.4620, 27.2165), "Ege Üni": (38.4560, 27.2280),
    "Otogar": (38.4380, 27.2490), "Kemalpaşa OSB": (38.4500, 27.3600), "Alsancak Gar": (38.4380, 27.1460),
    "Fuar": (38.4280, 27.1460), "Konak": (38.4189, 27.1287), "Hatay": (38.4050, 27.1050),
    "Karabağlar": (38.3800, 27.1300), "Buca Koop": (38.3870, 27.1750), "Balçova": (38.3890, 27.0500),
    "Narlıdere": (38.3930, 26.9950), "Güzelbahçe": (38.3700, 26.8900), "Gaziemir": (38.3240, 27.1500),
    "Havalimanı": (38.2920, 27.1560), "Torbalı": (38.1600, 27.3600),
}
PAIRS = [
    ("Menemen", "Bayraklı"), ("Çiğli", "Bornova Metro"), ("Mavişehir", "Alsancak Gar"), ("Bostanlı", "Bayraklı"),
    ("Karşıyaka Çarşı", "Konak"), ("Çiğli AOSB", "Karşıyaka Çarşı"), ("Bornova Metro", "Balçova"),
    ("Ege Üni", "Fuar"), ("Buca Koop", "Konak"), ("Buca Koop", "Bayraklı"), ("Karabağlar", "Alsancak Gar"),
    ("Hatay", "Bornova Metro"), ("Narlıdere", "Konak"), ("Güzelbahçe", "Bayraklı"), ("Gaziemir", "Konak"),
    ("Havalimanı", "Alsancak Gar"), ("Torbalı", "Bornova Metro"), ("Kemalpaşa OSB", "Bornova Metro"),
    ("Otogar", "Konak"), ("Balçova", "Bostanlı"), ("Menemen", "Çiğli AOSB"), ("Gaziemir", "Buca Koop"),
    ("Bayraklı", "Mavişehir"), ("Konak", "Karşıyaka Çarşı"), ("Fuar", "Ege Üni"),
]


def api_key():
    for line in (ROOT / ".env").read_text(encoding="utf-8").splitlines():
        if line.startswith("APP_GOOGLE_MAPS_API_KEY="):
            return line.split("=", 1)[1].strip().strip('"')
    raise SystemExit("APP_GOOGLE_MAPS_API_KEY .env'de yok")


def fetch(key, origin, destination):
    body = json.dumps({
        "origin": {"location": {"latLng": {"latitude": origin[0], "longitude": origin[1]}}},
        "destination": {"location": {"latLng": {"latitude": destination[0], "longitude": destination[1]}}},
        "travelMode": "DRIVE", "languageCode": "tr",
    }).encode()
    request = urllib.request.Request(
        "https://routes.googleapis.com/directions/v2:computeRoutes", data=body, method="POST",
        headers={"Content-Type": "application/json", "X-Goog-Api-Key": key,
                 "X-Goog-FieldMask": "routes.legs.steps.distanceMeters,routes.legs.steps.navigationInstruction,"
                                     "routes.legs.steps.startLocation"})
    with urllib.request.urlopen(request, timeout=30) as response:
        data = json.load(response)
    steps = []
    for step in data["routes"][0]["legs"][0]["steps"]:
        instruction = step.get("navigationInstruction", {})
        location = step["startLocation"]["latLng"]
        steps.append({"meters": step.get("distanceMeters", 0), "maneuver": instruction.get("maneuver"),
                      "instructions": instruction.get("instructions"),
                      "lat": round(location["latitude"], 5), "lng": round(location["longitude"], 5)})
    return steps


def main():
    import sys
    sys.stdout.reconfigure(encoding="utf-8")
    key = api_key()
    routes = []
    for origin, destination in PAIRS:
        routes.append({"name": f"{origin} → {destination}", "steps": fetch(key, PLACES[origin], PLACES[destination])})
        print("ok:", routes[-1]["name"], len(routes[-1]["steps"]), "adım")
    out = ROOT / "src/test/resources/izmir-routes.json"
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(json.dumps(routes, ensure_ascii=False, indent=1), encoding="utf-8")
    print("yazıldı:", out)


if __name__ == "__main__":
    main()
