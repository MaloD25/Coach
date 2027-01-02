"""Run via offline_catalog.py inside the disposable database's network namespace."""
from enum import Enum
import http.cookiejar
import json
import os
import secrets
import urllib.request

BASE = "http://127.0.0.1:8080/api/"
LONG_MAX = 2**63 - 1
INT_MAX = 2**31 - 1


class LocalOnly(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        # Even a same-origin redirect could bypass the route list.
        return None


class Route(Enum):
    REGISTER = "auth/register"
    LOGIN = "auth/login"
    CLUB = "clubs"
    SEASON = "clubs/me/calendar/season"
    PACK = "clubs/me/packs/1/open"
    ROUND = "clubs/me/calendar/seasons/{}/progress?competitionId={}&round={}"
    PLAY = "clubs/me/calendar/matches/{}/play"
    AWARD = "clubs/me/calendar/seasons/{}/report/ballon-or"
    NEXT = "clubs/me/calendar/season/next"


def positive_id(value, maximum=LONG_MAX):
    if type(value) is not int or not 1 <= value <= maximum:
        raise ValueError("Invalid positive integer in backend response")
    return int(value)


def post_url(route, ids):
    if not isinstance(route, Route):
        raise ValueError("Unknown offline route")
    limits = {Route.ROUND: (LONG_MAX, LONG_MAX, INT_MAX),
              Route.PLAY: (LONG_MAX,), Route.AWARD: (LONG_MAX,)}.get(route, ())
    if len(ids) != len(limits):
        raise ValueError("Wrong number of route identifiers")
    numbers = [positive_id(value, limit) for value, limit in zip(ids, limits)]
    return BASE + route.value.format(*numbers)


cookies = http.cookiejar.CookieJar()
client = urllib.request.build_opener(urllib.request.ProxyHandler({}), LocalOnly(),
                                     urllib.request.HTTPCookieProcessor(cookies))


def post(route, *ids, body=None):
    url = post_url(route, ids)
    with client.open(BASE + "auth/csrf", timeout=15):
        token = next(c.value for c in cookies if c.name == "XSRF-TOKEN")
    request = urllib.request.Request(url, method="POST",
                                     data=json.dumps(body).encode() if body else b"",
                                     headers={"Content-Type": "application/json", "X-XSRF-TOKEN": token})
    with client.open(request, timeout=90) as response:
        if route is not Route.PLAY:
            print(route.name, response.status, flush=True)
        return json.load(response)


if __name__ == "__main__":
    if os.getenv("COACH_DISPOSABLE_TEST") != "1":
        raise SystemExit("Use offline_catalog.py --verify")
    credentials = dict(email="offline@example.test", password=secrets.token_urlsafe(24))
    post(Route.REGISTER, body=dict(username="Offline", **credentials))
    post(Route.LOGIN, body=credentials)
    post(Route.CLUB, body=dict(name="Offline FC", stadiumName="Stade", city="Lille", country="France",
                       logoId="lion", homeKitId="classique", primaryColor="#112233",
                       secondaryColor="#445566", detailColor="#778899", europeanChoice="CHAMPIONS_LEAGUE"))
    season = positive_id(post(Route.SEASON)["seasonId"])
    post(Route.PACK)

    progress = f"{BASE}clubs/me/calendar/seasons/{season}/progress"
    played = 0
    for _ in range(65):
        with client.open(progress, timeout=30) as response:
            step = json.load(response)
        if step["state"] == "FINISHED":
            break
        if step["state"] == "NEUTRAL_ROUND_READY":
            post(Route.ROUND, season, step["competitionId"], step["round"])
        elif step["state"] == "PLAYER_MATCH_READY":
            post(Route.PLAY, step["matchId"])
            played += 1
        else:
            raise RuntimeError("Unknown progression state")
    else:
        raise RuntimeError("Season did not finish")
    print("Matches played:", played, flush=True)
    award = post(Route.AWARD, season)
    if award["status"] != "AVAILABLE":
        raise RuntimeError("Ballon d'Or unavailable")
    if positive_id(post(Route.NEXT)["seasonId"]) == season:
        raise RuntimeError("Season did not change")
