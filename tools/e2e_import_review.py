"""疑似重复显式核对：令牌可核对、编辑后失效、伪造令牌被拒。"""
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

status, account = call("/api/finance/accounts", "POST", json.dumps({
    "name": "REV-" + uuid.uuid4().hex[:6], "accountType": 0, "openingBalance": "0.00",
    "openingBalanceAt": "2023-12-01T00:00:00Z"}).encode(), auth)
account_id = account["data"]["id"]
status, categories = call("/api/finance/categories?type=1", headers=auth)
category_id = categories["data"][0]["id"]

raw = open("backend/src/test/resources/finance/import/alipay-synthetic-b.csv", "rb").read().decode("gb18030")
suffix = uuid.uuid4().hex[:6].upper()
raw = raw.replace("SYN-BLI", "SYN-" + suffix + "-").replace("SYN-BM", "SYN-M" + suffix + "-")
temp = "/tmp/rev-" + suffix + ".csv"
open(temp, "wb").write(raw.encode("gb18030"))

boundary = "----rev" + uuid.uuid4().hex
payload = open(temp, "rb").read()
parts = [b"--" + boundary.encode(),
         b'Content-Disposition: form-data; name="platform"', b"", b"2",
         b"--" + boundary.encode(),
         b'Content-Disposition: form-data; name="requestId"', b"", ("rev-" + uuid.uuid4().hex[:8]).encode(),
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
target = next(row for row in page["data"]["items"] if row["proposedType"] == 1 and row["amount"])

# 制造一个同额同时间的候选。
status, created = call("/api/finance/transactions", "POST", json.dumps({
    "requestId": "rev-manual-" + uuid.uuid4().hex[:8], "type": 1, "amount": target["amount"],
    "categoryId": category_id, "accountId": account_id,
    "occurredAt": target["occurredAt"], "merchant": None, "remark": None}).encode(), auth)
assert created["code"] == 0, created

status, page = call(f"/api/finance/imports/batches/{batch_id}/items?page=1&size=50", headers=auth)
row = next(item for item in page["data"]["items"] if item["id"] == target["id"])
assert row["similarCandidates"], row
assert row["candidateToken"], row
assert row["reviewResolution"] == 0

# 伪造令牌必须拒绝。
status, forged = call(f"/api/finance/imports/batches/{batch_id}/items/{row['id']}/review", "POST",
                      json.dumps({"version": row["version"], "candidateToken": "0" * 32}).encode(), auth)
assert status == 409 and forged["code"] == 40902, (status, forged)

# 正确令牌核对成功。
status, reviewed = call(f"/api/finance/imports/batches/{batch_id}/items/{row['id']}/review", "POST",
                        json.dumps({"version": row["version"],
                                    "candidateToken": row["candidateToken"]}).encode(), auth)
assert status == 200 and reviewed["data"]["reviewResolution"] == 1, reviewed
reviewed_version = reviewed["data"]["version"]

# 编辑映射后核对失效，需要重新核对。
status, patched = call(f"/api/finance/imports/batches/{batch_id}/items/{row['id']}", "PATCH",
                       json.dumps({"version": reviewed_version, "accountId": account_id,
                                   "categoryId": category_id}).encode(), auth)
assert status == 200 and patched["code"] == 0, patched
assert patched["data"]["reviewResolution"] == 0, patched["data"]
# 重新核对后，再新增同笔候选使集合变化，确认必须被拒绝（锁后重算）。
status, page = call(f"/api/finance/imports/batches/{batch_id}/items?page=1&size=50", headers=auth)
row = next(item for item in page["data"]["items"] if item["id"] == target["id"])
status, re_reviewed = call(f"/api/finance/imports/batches/{batch_id}/items/{row['id']}/review", "POST",
                           json.dumps({"version": row["version"],
                                       "candidateToken": row["candidateToken"]}).encode(), auth)
assert status == 200 and re_reviewed["data"]["reviewResolution"] == 1, re_reviewed
stale_version = re_reviewed["data"]["version"]

status, extra = call("/api/finance/transactions", "POST", json.dumps({
    "requestId": "rev-extra-" + uuid.uuid4().hex[:8], "type": 1, "amount": target["amount"],
    "categoryId": category_id, "accountId": account_id,
    "occurredAt": target["occurredAt"], "merchant": None, "remark": None}).encode(), auth)
assert extra["code"] == 0, extra

status, confirmed = call(f"/api/finance/imports/batches/{batch_id}/confirm", "POST",
                         json.dumps({"requestId": "rev-c-" + uuid.uuid4().hex[:8],
                                     "items": [{"itemId": row["id"], "version": stale_version}]}).encode(), auth)
assert status == 202, confirmed
operation_id = confirmed["data"]["operationId"]
state = confirmed["data"]["state"]
for _ in range(80):
    if state >= 2:
        break
    time.sleep(0.4)
    status, operation = call(f"/api/finance/imports/operations/{operation_id}", headers=auth)
    state = operation["data"]["state"]
assert state == 4, state
_, page = call(f"/api/finance/imports/batches/{batch_id}/items?page=1&size=50", headers=auth)
row = next(item for item in page["data"]["items"] if item["id"] == target["id"])
assert row["processingState"] == 4, row
# 留痕：核对版本、操作者与时间由服务端写入，接口不回传明文身份。
rows = call(f"/api/finance/imports/batches/{batch_id}/results?page=1&size=5", headers=auth)[1]
assert rows["code"] == 0
print("REVIEW_OK", json.dumps({"forged": 40902, "reviewed": 1, "invalidatedAfterEdit": True,
                               "staleReviewRejectedOnConfirm": True}))
