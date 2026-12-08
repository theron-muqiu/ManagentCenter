"""开发环境关联既有交易验证：手工记一笔 → 账单条目关联到它 → 不新增交易。"""
import json
import ssl

from import_e2e_support import review_items
import time
import urllib.error
import urllib.request
import uuid

BASE = "https://localhost:18443"
FIXTURE = "backend/src/test/resources/finance/import/alipay-synthetic-b.csv"
ctx = ssl.create_default_context()
ctx.check_hostname = False
ctx.verify_mode = ssl.CERT_NONE
values = {}
for line in open(".env", encoding="utf-8"):
    line = line.strip()
    if line and not line.startswith("#") and "=" in line:
        key, value = line.split("=", 1)
        values[key] = value


def call(path, method="GET", body=None, headers=None):
    request = urllib.request.Request(BASE + path, data=body, method=method)
    for key, value in (headers or {}).items():
        request.add_header(key, value)
    try:
        with urllib.request.urlopen(request, context=ctx, timeout=30) as response:
            return response.status, json.loads(response.read().decode())
    except urllib.error.HTTPError as failure:
        return failure.code, json.loads(failure.read().decode())


status, login = call("/api/auth/login", "POST",
                     json.dumps({"username": values["BOOTSTRAP_USERNAME"],
                                 "password": values["BOOTSTRAP_PASSWORD"]}).encode(),
                     {"Content-Type": "application/json"})
auth = {"Authorization": "Bearer " + login["data"]["token"], "Content-Type": "application/json"}

_, account = call("/api/finance/accounts", "POST", json.dumps({
    "name": "LINK-" + uuid.uuid4().hex[:8], "accountType": 0, "openingBalance": "0.00",
    "openingBalanceAt": "2023-12-01T00:00:00Z"}).encode(), auth)
account_id = account["data"]["id"]
_, categories = call("/api/finance/categories?type=1", headers=auth)
category_id = categories["data"][0]["id"]

# 先手工记一笔，作为关联目标。
status, manual = call("/api/finance/transactions", "POST", json.dumps({
    "requestId": "link-manual-" + uuid.uuid4().hex[:8], "type": 1, "amount": "55.00",
    "categoryId": category_id, "accountId": account_id,
    "occurredAt": "2024-01-15T04:00:00Z", "merchant": None, "remark": None}).encode(), auth)
assert status == 200 and manual["code"] == 0, manual
target_id, target_version = manual["data"]["id"], manual["data"]["version"]

suffix = uuid.uuid4().hex[:6].upper()
raw = open(FIXTURE, "rb").read().decode("gb18030")
raw = raw.replace("SYN-BLI", "SYN-" + suffix + "-").replace("SYN-BM", "SYN-M" + suffix + "-")
temp = "/tmp/import-link-" + suffix + ".csv"
open(temp, "wb").write(raw.encode("gb18030"))


def upload():
    boundary = "----link" + uuid.uuid4().hex
    payload = open(temp, "rb").read()
    parts = [b"--" + boundary.encode(),
             b'Content-Disposition: form-data; name="platform"', b"", b"2",
             b"--" + boundary.encode(),
             b'Content-Disposition: form-data; name="requestId"', b"", ("link-" + uuid.uuid4().hex[:10]).encode(),
             b"--" + boundary.encode(),
             b'Content-Disposition: form-data; name="file"; filename="synthetic.csv"',
             b"Content-Type: text/csv", b"", payload,
             b"--" + boundary.encode() + b"--", b""]
    headers = {"Authorization": auth["Authorization"],
               "Content-Type": "multipart/form-data; boundary=" + boundary}
    status, accepted = call("/api/finance/imports/batches", "POST", b"\r\n".join(parts), headers)
    assert status == 202, accepted
    return accepted["data"]["batchId"]


def wait_batch(batch_id):
    for _ in range(40):
        _, batch = call("/api/finance/imports/batches/" + batch_id, headers=auth)
        if batch["data"]["state"] != 1:
            return
        time.sleep(0.4)
    raise AssertionError("stuck")


batch_id = upload()
wait_batch(batch_id)
_, page = call(f"/api/finance/imports/batches/{batch_id}/items?page=1&size=50", headers=auth)
row = next(item for item in page["data"]["items"] if item["proposedType"] == 1 and item["validationState"] == 0)

status, patched = call(f"/api/finance/imports/batches/{batch_id}/items/{row['id']}", "PATCH",
                       json.dumps({"version": row["version"], "decision": 1,
                                   "targetTransactionId": target_id, "targetVersion": target_version,
                                   "linkReason": "同一笔：金额与时间一致"}).encode(),
                       auth)
assert status == 200 and patched["code"] == 0, patched
assert patched["data"]["decision"] == 1

_, before = call("/api/finance/transactions?page=1&size=1&month=2024-01", headers=auth)
before_total = before["data"]["total"]

reviewed_items = review_items(call, auth, batch_id, [{"itemId": row["id"], "version": patched["data"]["version"]}])
status, accepted = call(f"/api/finance/imports/batches/{batch_id}/confirm", "POST",
                        json.dumps({"requestId": "link-c-" + uuid.uuid4().hex[:8],
                                    "items": reviewed_items}).encode(), auth)
assert status == 202, accepted
operation_id = accepted["data"]["operationId"]
state = accepted["data"]["state"]
for _ in range(80):
    if state >= 2:
        break
    time.sleep(0.4)
    _, operation = call(f"/api/finance/imports/operations/{operation_id}", headers=auth)
    state = operation["data"]["state"]
assert state == 2, state

_, batch = call("/api/finance/imports/batches/" + batch_id, headers=auth)
assert batch["data"]["counts"]["linked"] == 1, batch["data"]["counts"]

_, txns = call("/api/finance/transactions?page=1&size=50&month=2024-01", headers=auth)
assert txns["data"]["total"] == before_total, (before_total, txns["data"]["total"])

second = upload()
wait_batch(second)
_, again = call(f"/api/finance/imports/batches/{second}/items?page=1&size=50", headers=auth)
assert any(item["validationState"] == 2 for item in again["data"]["items"])
print("LINK_OK", json.dumps({"linked": 1, "transactions": 1}))
