"""Run via offline_catalog.py inside the disposable database's network namespace."""
import http.cookiejar
import json
import os
import secrets
import urllib.request

BASE = "http://127.0.0.1:8080/api/"
cookies = http.cookiejar.CookieJar()
client = urllib.request.build_opener(urllib.request.ProxyHandler({}), urllib.request.HTTPCookieProcessor(cookies))


def post(path, body=None):
    with client.open(BASE + "auth/csrf", timeout=15):
        token = next(c.value for c in cookies if c.name == "XSRF-TOKEN")
    request = urllib.request.Request(BASE + path, method="POST",
                                     data=json.dumps(body).encode() if body else b"",
                                     headers={"Content-Type": "application/json", "X-XSRF-TOKEN": token})
    with client.open(request, timeout=90) as response:
        if "/matches/" not in path:
            print(path, response.status, flush=True)
        return json.load(response)


if __name__ == "__main__":
    if os.getenv("COACH_DISPOSABLE_TEST") != "1":
        raise SystemExit("Use offline_catalog.py --verify")
    credentials = dict(email="offline@example.test", password=secrets.token_urlsafe(24))
    post("auth/register", dict(username="Offline", **credentials))
    post("auth/login", credentials)
    post("clubs", dict(name="Offline FC", stadiumName="Stade", city="Lille", country="France",
                       logoId="lion", homeKitId="classique", primaryColor="#112233",
                       secondaryColor="#445566", detailColor="#778899", europeanChoice="CHAMPIONS_LEAGUE"))
    season = post("clubs/me/calendar/season")["seasonId"]
    post("clubs/me/packs/1/open")

    calendar = "clubs/me/calendar/"
    progress = f"{calendar}seasons/{season}/progress"
    played = 0
    for _ in range(65):
        with client.open(BASE + progress, timeout=30) as response:
            step = json.load(response)
        if step["state"] == "FINISHED":
            break
        if step["state"] == "NEUTRAL_ROUND_READY":
            post(progress + "?competitionId={competitionId}&round={round}".format(**step))
        elif step["state"] == "PLAYER_MATCH_READY":
            post(calendar + "matches/{matchId}/play".format(**step))
            played += 1
        else:
            raise RuntimeError("Unknown progression state")
    else:
        raise RuntimeError("Season did not finish")
    print("Matches played:", played, flush=True)
    award = post(f"{calendar}seasons/{season}/report/ballon-or")
    if award["status"] != "AVAILABLE":
        raise RuntimeError("Ballon d'Or unavailable")
    if post(calendar + "season/next")["seasonId"] == season:
        raise RuntimeError("Season did not change")
