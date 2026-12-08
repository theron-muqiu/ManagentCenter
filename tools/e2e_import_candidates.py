"""疑似候选：补全后接口返回同额同方向的候选，且不自动合并。"""
import json
import ssl
import time
import urllib.error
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

status, accounts = call("/api/finance/accounts", "POST", json.dumps({
    "name": "CAND-" + uuid.uuid4().hex[:6], "accountType": 0, "openingBalance": "0.00",
    "openingBalanceAt": "2023-12-01T00:00:00Z"}).encode(), auth)
account_id = accounts["data"]["id"]
status, categories = call("/api/finance/categories?type=1", headers=auth)
category_id = categories["data"][0]["id"]

raw = open("backend/src/test/resources/finance/import/alipay-synthetic-b.csv", "rb").read().decode("gb18030")
suffix = uuid.uuid4().hex[:6].upper()
raw = raw.replace("SYN-BLI", "SYN-" + suffix + "-").replace("SYN-BM", "SYN-M" + suffix + "-")
path = "/tmp/cand-" + suffix + ".csv"
open(path, "wb").write(raw.encode("gb18030"))

boundary = "----cand" + uuid.uuid4().hex
payload = open(path, "rb").read()
parts = [b"--" + boundary.encode(),
         b'Content-Disposition: form-data; name="platform"', b"", b"2",
         b"--" + boundary.encode(),
         b'Content-Disposition: form-data; name="requestId"', b"", ("cand-" + uuid.uuid4().hex[:8]).encode(),
         b"--" + boundary.encode(),
         b'Content-Disposition: form-data; name="file"; filename="s.csv"',
         b"Content-Type: text/csv", b"", payload,
         b"--" + boundary.encode() + b"--", b""]
status, accepted = call("/api/finance/imports/batches", "POST", b"\r\n".join(parts),
                        {"Authorization": auth["Authorization"],
                         "Content-Type": "multipart/form-data; boundary=" + boundary})
batch_id = accepted["data"]["batchId"]
for _ in range(40):
    status, batch = call("/api/finance/imports/batches/" + batch_id, headers=auth)
    if batch["data"]["state"] != 1:
        break
    time.sleep(0.4)

status, page = call(f"/api/finance/imports/batches/{batch_id}/items?page=1&size=50", headers=auth)
target = next(row for row in page["data"]["items"]
              if row["proposedType"] == 1 and row["amount"] and row["occurredAt"])
# 先手工记一笔同额同时间，作为候选来源。
status, created = call("/api/finance/transactions", "POST", json.dumps({
    "requestId": "cand-manual-" + uuid.uuid4().hex[:8], "type": 1, "amount": target["amount"],
    "categoryId": category_id, "accountId": account_id,
    "occurredAt": target["occurredAt"], "merchant": None, "remark": None}).encode(), auth)
assert status == 200 and created["code"] == 0, created
manual_id = created["data"]["id"]

status, page = call(f"/api/finance/imports/batches/{batch_id}/items?page=1&size=50", headers=auth)
row = next(item for item in page["data"]["items"] if item["id"] == target["id"])
candidates = row["similarCandidates"]
print(json.dumps({"candidates": len(candidates), "containsManual": any(
    candidate["transactionId"] == manual_id for candidate in candidates),
    "first": candidates[0] if candidates else None}, ensure_ascii=False))
# 同额同时间的历史记录会并列，10 条上限下不保证特定 ID 入选；断言可核验的语义。
assert candidates, "应至少一个疑似候选"
assert all(candidate["amount"] == target["amount"] and candidate["type"] == 1 for candidate in candidates)
assert len(candidates) <= 10
# 时间差并列时按较新记录优先，新建的同笔记录应能进入候选。
assert any(candidate["transactionId"] == manual_id for candidate in candidates), candidates
# 候选只提示：条目本身仍是待补充，没有被自动关联。
assert row["decision"] == 0 and row["targetTransactionId"] is None
print("CANDIDATE_OK")
