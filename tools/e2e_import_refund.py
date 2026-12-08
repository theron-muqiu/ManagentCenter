"""开发环境退款验证：关联原支出成功，累计超限被拒。"""
import json
import ssl
import time
import urllib.error
import urllib.request
import uuid
from decimal import Decimal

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

created_accounts = {}
for name in ("RA", "RB"):
    _, created = call("/api/finance/accounts", "POST", json.dumps({
        "name": name + "-" + uuid.uuid4().hex[:6], "accountType": 0, "openingBalance": "0.00",
        "openingBalanceAt": "2023-12-01T00:00:00Z"}).encode(), auth)
    created_accounts[name] = created["data"]["id"]
_, categories = call("/api/finance/categories?type=1", headers=auth)
category_id = categories["data"][0]["id"]

# 原支出：100 元，时间早于账单条目。
_, original = call("/api/finance/transactions", "POST", json.dumps({
    "requestId": "refund-original-" + uuid.uuid4().hex[:8], "type": 1, "amount": "100.00",
    "categoryId": category_id, "accountId": created_accounts["RA"],
    "occurredAt": "2024-01-01T00:00:00Z", "merchant": None, "remark": None}).encode(), auth)
assert original["code"] == 0, original
original_id = original["data"]["id"]

suffix = uuid.uuid4().hex[:6].upper()
raw = open(FIXTURE, "rb").read().decode("gb18030")
raw = raw.replace("SYN-BLI", "SYN-" + suffix + "-").replace("SYN-BM", "SYN-M" + suffix + "-")
temp = "/tmp/import-refund-" + suffix + ".csv"
open(temp, "wb").write(raw.encode("gb18030"))


def upload():
    boundary = "----rf" + uuid.uuid4().hex
    payload = open(temp, "rb").read()
    parts = [b"--" + boundary.encode(),
             b'Content-Disposition: form-data; name="platform"', b"", b"2",
             b"--" + boundary.encode(),
             b'Content-Disposition: form-data; name="requestId"', b"", ("rf-" + uuid.uuid4().hex[:10]).encode(),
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


def confirm(batch_id, items):
    status, accepted = call(f"/api/finance/imports/batches/{batch_id}/confirm", "POST",
                            json.dumps({"requestId": "rf-c-" + uuid.uuid4().hex[:8], "items": items}).encode(), auth)
    assert status == 202, accepted
    operation_id = accepted["data"]["operationId"]
    state = accepted["data"]["state"]
    for _ in range(80):
        if state >= 2:
            return state
        time.sleep(0.4)
        _, operation = call(f"/api/finance/imports/operations/{operation_id}", headers=auth)
        state = operation["data"]["state"]
    raise AssertionError("operation stuck")


batch_id = upload()
wait_batch(batch_id)
_, page = call(f"/api/finance/imports/batches/{batch_id}/items?page=1&size=50", headers=auth)
expenses = [row for row in page["data"]["items"] if row["proposedType"] == 1 and row["validationState"] == 0]
first, second = expenses[0], expenses[1]
refund_amount = Decimal(first["amount"])

status, patched = call(f"/api/finance/imports/batches/{batch_id}/items/{first['id']}", "PATCH",
                       json.dumps({"version": first["version"], "type": 3, "originalTransactionId": original_id,
                                   "toAccountId": created_accounts["RB"]}).encode(), auth)
assert status == 200 and patched["code"] == 0, patched
assert confirm(batch_id, [{"itemId": first["id"], "version": patched["data"]["version"]}]) == 2

_, detail_b = call("/api/finance/accounts/" + created_accounts["RB"], headers=auth)
assert Decimal(detail_b["data"]["currentBalance"]) == refund_amount, detail_b["data"]

# 超过剩余可退（100 - 12）应收敛为失败，不产生交易。
status, over = call(f"/api/finance/imports/batches/{batch_id}/items/{second['id']}", "PATCH",
                    json.dumps({"version": second["version"], "type": 3, "originalTransactionId": original_id,
                                "toAccountId": created_accounts["RB"], "amount": "100.00"}).encode(), auth)
assert status == 200 and over["code"] == 0, over
assert confirm(batch_id, [{"itemId": second["id"], "version": over["data"]["version"]}]) in (3, 4)
_, detail_b2 = call("/api/finance/accounts/" + created_accounts["RB"], headers=auth)
assert Decimal(detail_b2["data"]["currentBalance"]) == refund_amount, detail_b2["data"]
print("REFUND_OK", json.dumps({"refunded": str(refund_amount), "overLimitRejected": True}))
