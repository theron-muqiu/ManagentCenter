"""开发环境失败重试验证：未补全确认失败 → 补充映射 → 仅重试该条成功。"""
import json
import ssl

from import_e2e_support import review_items

from import_e2e_support import review_if_needed
import sys
import time
import urllib.error
import urllib.request
import uuid

BASE = "https://localhost:18443"
ENV = ".env"
FIXTURE = "backend/src/test/resources/finance/import/alipay-synthetic-b.csv"
ctx = ssl.create_default_context()
ctx.check_hostname = False
ctx.verify_mode = ssl.CERT_NONE
values = {}
for line in open(ENV, encoding="utf-8"):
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
assert status == 200
auth = {"Authorization": "Bearer " + login["data"]["token"], "Content-Type": "application/json"}

status, account = call("/api/finance/accounts", "POST", json.dumps({
    "name": "RETRY-" + uuid.uuid4().hex[:8], "accountType": 0, "openingBalance": "0.00",
    "openingBalanceAt": "2023-12-01T00:00:00Z"}).encode(), auth)
assert status == 200
account_id = account["data"]["id"]
status, categories = call("/api/finance/categories?type=1", headers=auth)
category_id = categories["data"][0]["id"]

suffix = uuid.uuid4().hex[:6].upper()
raw = open(FIXTURE, "rb").read().decode("gb18030")
raw = raw.replace("SYN-BLI", "SYN-" + suffix + "-").replace("SYN-BM", "SYN-M" + suffix + "-")
temp = "/tmp/import-retry-" + suffix + ".csv"
open(temp, "wb").write(raw.encode("gb18030"))


def upload():
    boundary = "----retry" + uuid.uuid4().hex
    payload = open(temp, "rb").read()
    parts = [b"--" + boundary.encode(),
             b'Content-Disposition: form-data; name="platform"', b"", b"2",
             b"--" + boundary.encode(),
             b'Content-Disposition: form-data; name="requestId"', b"", ("retry-" + uuid.uuid4().hex[:10]).encode(),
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
            return batch["data"]
        time.sleep(0.4)
    raise AssertionError("stuck")


def confirm(batch_id, items):
    items = review_items(call, auth, batch_id, items)
    status, accepted = call(f"/api/finance/imports/batches/{batch_id}/confirm", "POST",
                            json.dumps({"requestId": "retry-c-" + uuid.uuid4().hex[:8], "items": items}).encode(),
                            auth)
    assert status == 202, accepted
    operation_id = accepted["data"]["operationId"]
    state = accepted["data"]["state"]
    last = accepted["data"]
    for _ in range(80):
        if state >= 2:
            return state, last
        time.sleep(0.4)
        _, operation = call(f"/api/finance/imports/operations/{operation_id}", headers=auth)
        last = operation["data"]
        state = last["state"]
    raise AssertionError("operation stuck")


batch_id = upload()
wait_batch(batch_id)
_, page = call(f"/api/finance/imports/batches/{batch_id}/items?page=1&size=50", headers=auth)
target = next(row for row in page["data"]["items"] if row["proposedType"] == 1)

# 未补全直接确认：应失败，条目进入失败态。
state, operation = confirm(batch_id, [{"itemId": target["id"], "version": target["version"]}])
assert state == 4, state
# 查询成功不得掩盖任务失败：operation 必须带公共失败码。
assert operation["issue"] is not None and operation["issue"]["code"] == 42220, operation
_, page = call(f"/api/finance/imports/batches/{batch_id}/items?page=1&size=50", headers=auth)
row = next(item for item in page["data"]["items"] if item["id"] == target["id"])
assert row["processingState"] == 4, row

# 补充账户与分类后仅重试该条。
status, patched = call(f"/api/finance/imports/batches/{batch_id}/items/{target['id']}", "PATCH",
                       json.dumps({"version": row["version"], "accountId": account_id,
                                   "categoryId": category_id}).encode(), auth)
assert status == 200 and patched["code"] == 0, patched
state, _ = confirm(batch_id, [{"itemId": target["id"], "version": patched["data"]["version"]}])
assert state == 2, state
_, batch = call("/api/finance/imports/batches/" + batch_id, headers=auth)
assert batch["data"]["counts"]["created"] == 1, batch["data"]["counts"]
print("RETRY_OK", json.dumps({"failedBefore": 1, "createdAfter": 1}))
