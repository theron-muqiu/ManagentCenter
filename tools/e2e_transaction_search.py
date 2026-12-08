"""显式检索：关键字走 POST 请求体，服务端解密匹配后精确分页；GET 关键字拒绝。"""
import json
import ssl
import urllib.error
import urllib.parse
import urllib.request
import uuid

BASE = "https://localhost:18443"
ctx = ssl.create_default_context()
ctx.check_hostname = False
ctx.verify_mode = ssl.CERT_NONE
values = {}
for line in open(".env", encoding="utf-8"):
    line = line.strip()
    if line and not line.startswith("#") and "=" in line:
        key, value = line.split("=", 1)
        values[key] = value.strip('"\'')


def call(path, method="GET", body=None, headers=None):
    request = urllib.request.Request(BASE + path, data=body, method=method)
    for key, value in (headers or {}).items():
        request.add_header(key, value)
    try:
        with urllib.request.urlopen(request, context=ctx, timeout=60) as response:
            return response.status, json.loads(response.read().decode())
    except urllib.error.HTTPError as failure:
        return failure.code, json.loads(failure.read().decode())


status, login = call("/api/auth/login", "POST",
                     json.dumps({"username": values["BOOTSTRAP_USERNAME"],
                                 "password": values["BOOTSTRAP_PASSWORD"]}).encode(),
                     {"Content-Type": "application/json"})
auth = {"Authorization": "Bearer " + login["data"]["token"], "Content-Type": "application/json"}

status, account = call("/api/finance/accounts", "POST", json.dumps({
    "name": "SEARCH-" + uuid.uuid4().hex[:6], "accountType": 0, "openingBalance": "1000.00",
    "openingBalanceAt": "2023-12-01T00:00:00Z"}).encode(), auth)
account_id = account["data"]["id"]
status, categories = call("/api/finance/categories?type=1", headers=auth)
category_id = categories["data"][0]["id"]

marker = "检索词" + uuid.uuid4().hex[:4]
other = "其他" + uuid.uuid4().hex[:4]
for name in (marker, other):
    status, created = call("/api/finance/transactions", "POST", json.dumps({
        "requestId": "search-" + uuid.uuid4().hex[:8], "type": 1, "amount": "11.11",
        "categoryId": category_id, "accountId": account_id, "occurredAt": "2024-02-06T02:00:00Z",
        "merchant": name, "remark": None}).encode(), auth)
    assert status == 200 and created["code"] == 0, created

# 旧 GET 关键字必须被拒绝（明文列已不再写入）。
status, rejected = call("/api/finance/transactions?month=2024-02&keyword="
                        + urllib.parse.quote(marker), headers=auth)
assert status == 400 and rejected["code"] == 40001, (status, rejected)

# 显式检索命中且计数精确为 1。
status, found = call("/api/finance/transactions/query", "POST", json.dumps({
    "month": "2024-02", "keyword": marker, "page": 1, "size": 20}).encode(), auth)
assert status == 200 and found["code"] == 0, found
assert found["data"]["total"] == 1, found["data"]
assert len(found["data"]["items"]) == 1, found["data"]
row = found["data"]["items"][0]
assert marker not in json.dumps(row, ensure_ascii=False), row
assert "*" in (row["merchant"] or ""), row

# 无关键字检索仍返回该月全部（≥2 条）。
status, all_rows = call("/api/finance/transactions/query", "POST", json.dumps({
    "month": "2024-02", "keyword": None, "page": 1, "size": 20}).encode(), auth)
assert status == 200 and all_rows["data"]["total"] >= 2, all_rows["data"]
print("SEARCH_OK", json.dumps({"getRejected": 40001, "matched": found["data"]["total"],
                               "masked": True}))
