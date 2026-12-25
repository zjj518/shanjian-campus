"""Real HTTP smoke/concurrency checks against a running LOCAL demo instance.

Uses only Python's standard library. Creates one synthetic student account and
soft-withdraws its test reviews. It refuses non-loopback or non-demo targets.
"""
import argparse
import concurrent.futures
import http.cookiejar
import json
import math
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid
from datetime import datetime
from pathlib import Path


class Client:
    def __init__(self, base):
        self.base = base
        self.cookies = http.cookiejar.CookieJar()
        self.opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(self.cookies))
        self.csrf = self.request("/auth/csrf")[1]

    def request(self, path, method="GET", body=None, key=None, form=False):
        headers = {}
        data = None
        if method != "GET":
            headers[self.csrf["headerName"]] = self.csrf["token"]
        if body is not None:
            if form:
                data = urllib.parse.urlencode(body).encode()
                headers["Content-Type"] = "application/x-www-form-urlencoded"
            else:
                data = json.dumps(body, ensure_ascii=False).encode()
                headers["Content-Type"] = "application/json"
        if key:
            headers["Idempotency-Key"] = key
        request = urllib.request.Request(self.base + "/api" + path, data, headers, method=method)
        try:
            response = self.opener.open(request, timeout=15)
        except urllib.error.HTTPError as error:
            response = error
        with response:
            raw = response.read().decode("utf-8-sig")
            return response.status, json.loads(raw) if "json" in response.headers.get("Content-Type", "") else raw

    def login(self, username, password):
        status, _ = self.request("/auth/login", "POST", {"username": username, "password": password}, form=True)
        assert status == 200, "login failed"
        self.csrf = self.request("/auth/csrf")[1]


def run(base):
    assert urllib.parse.urlparse(base).hostname in {"127.0.0.1", "localhost", "::1"}, "loopback only"
    client = Client(base)
    assert client.request("/config")[1]["demo"] is True, "demo mode required"
    results = []

    def checked(name, condition, detail):
        results.append({"name": name, "passed": bool(condition), "detail": detail})
        assert condition, name + ": " + str(detail)

    username = str(int(time.time() * 1000))
    password = "Smoke-" + uuid.uuid4().hex[:20]
    status, _ = client.request("/auth/register", "POST", {"username": username, "password": password, "nickname": "HTTP实测同学"})
    checked("student_registration", status == 201, {"status": status})
    client.login(username, password)
    body = {"dishId": 1, "score": 4, "content": "HTTP并发实测：这道菜的口味和分量都符合预期。", "mealPeriod": "午餐"}
    key = str(uuid.uuid4())
    with concurrent.futures.ThreadPoolExecutor(max_workers=8) as pool:
        replies = list(pool.map(lambda _: client.request("/reviews", "POST", body, key), range(8)))
    statuses = [x[0] for x in replies]
    ids = {x[1].get("id") for x in replies}
    checked("eight_same_key_requests", statuses.count(201) == 1 and statuses.count(200) == 7 and len(ids) == 1,
            {"statuses": statuses, "unique_review_ids": len(ids)})
    review_id = replies[0][1]["id"]
    public = client.request("/dishes/1")[1]
    checked("pending_is_private", all(x["id"] != review_id for x in public["reviews"]), {"review_id": review_id})

    other = {**body, "dishId": 2}
    with concurrent.futures.ThreadPoolExecutor(max_workers=8) as pool:
        attempts = list(pool.map(lambda _: client.request("/reviews", "POST", other, str(uuid.uuid4())), range(8)))
    codes = [x[0] for x in attempts]
    checked("eight_distinct_keys_daily_limit", codes.count(201) == 1 and codes.count(400) == 7, {"statuses": codes})
    other_id = next(x[1]["id"] for x in attempts if x[0] == 201)

    admin = Client(base)
    admin.login("admin", "Admin123!")
    code, _ = admin.request(f"/admin/reviews/{review_id}/audit", "POST", {"verdict": "PUBLISHED", "reason": "HTTP实测：人工审核通过"})
    checked("admin_publish", code == 200, {"status": code})
    merchant = Client(base)
    merchant.login("merchant", "Merchant123!")
    code, _ = merchant.request(f"/merchant/reviews/{review_id}/reply", "POST", {"content": "感谢同学反馈，这是一条HTTP流程实测回复。"})
    checked("merchant_reply", code == 200, {"status": code})
    published = next(x for x in client.request("/dishes/1")[1]["reviews"] if x["id"] == review_id)
    checked("public_review_and_reply", len(published["replies"]) == 1 and "user_id" not in published,
            {"reply_count": len(published["replies"]), "anonymous": "user_id" not in published})
    code, _ = client.request("/admin/reviews")
    checked("student_admin_isolation", code == 403, {"status": code})
    export_code, csv = merchant.request("/stats/export")
    checked("scoped_csv_export", export_code == 200 and "宫保鸡丁" in csv and "黑椒鸡腿" not in csv,
            {"status": export_code, "other_stall_excluded": "黑椒鸡腿" not in csv})
    for rid in (review_id, other_id):
        code, _ = client.request(f"/reviews/{rid}", "DELETE")
        assert code == 200
    checked("withdrawal_removes_public_review", all(x["id"] != review_id for x in client.request("/dishes/1")[1]["reviews"]), {"reviews_soft_withdrawn": 2})

    timings = []
    for i in range(30):
        start = time.perf_counter()
        code, _ = client.request("/dishes" if i % 2 == 0 else "/rankings")
        assert code == 200
        timings.append((time.perf_counter() - start) * 1000)
    return {"executed_at": datetime.now().astimezone().isoformat(), "base_url": base,
            "tests": results, "summary": {"total": len(results), "passed": sum(x["passed"] for x in results)},
            "latency_observation": {"scope": "30 serial loopback read requests, not a load test", "samples": 30,
                "p95_ms": round(sorted(timings)[math.ceil(.95 * len(timings)) - 1], 2), "max_ms": round(max(timings), 2)},
            "cleanup": "Two test reviews soft-withdrawn; synthetic student and audit history retained."}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base", default="http://127.0.0.1:8080")
    parser.add_argument("--output", default="docs/http-smoke-results.json")
    args = parser.parse_args()
    result = run(args.base.rstrip("/"))
    path = Path(args.output)
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(result, ensure_ascii=False, indent=2))
