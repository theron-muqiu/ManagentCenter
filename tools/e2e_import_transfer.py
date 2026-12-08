"""开发环境转账与账户调整确认：两条条目分别入账，核对余额与交易数。"""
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

accounts = {}
for name in ("TA", "TB"):
    _, created = call("/api/finance/accounts", "POST", json.dumps({
        "name": name + "-" + uuid.uuid4().hex[:6], "accountType": 0, "openingBalance": "0.00",
        "openingBalanceAt": "2023-12-01T00:00:00Z"}).encode(), auth)
    accounts[name] = created["data"]["id"]
_, categories = call("/api/finance/categories?type=1", headers=auth)
category_id = categories["data"][0]["id"]

suffix = uuid.uuid4().hex[:6].upper()
raw = open(FIXTURE, "rb").read().decode("gb18030")
raw = raw.replace("SYN-BLI", "SYN-" + suffix + "-").replace("SYN-BM", "SYN-M" + suffix + "-")
temp = "/tmp/import-ta-" + suffix + ".csv"
open(temp, "wb").write(raw.encode("gb18030"))


def upload():
    boundary = "----ta" + uuid.uuid4().hex
    payload = open(temp, "rb").read()
    parts = [b"--" + boundary.encode(),
             b'Content-Disposition: form-data; name="platform"', b"", b"2",
             b"--" + boundary.encode(),
             b'Content-Disposition: form-data; name="requestId"', b"", ("ta-" + uuid.uuid4().hex[:10]).encode(),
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
expenses = [row for row in page["data"]["items"] if row["proposedType"] == 1 and row["validationState"] == 0]
first, second = expenses[0], expenses[1]
transfer_amount = Decimal(first["amount"])
adjust_amount = Decimal(second["amount"])

status, patched = call(f"/api/finance/imports/batches/{batch_id}/items/{first['id']}", "PATCH",
                       json.dumps({"version": first["version"], "type": 2,
                                   "fromAccountId": accounts["TA"], "toAccountId": accounts["TB"]}).encode(), auth)
assert status == 200 and patched["code"] == 0, patched
# 方向字段：非法编码与缺失都必须拒绝，且不改变条目。
status, bad_direction = call(f"/api/finance/imports/batches/{batch_id}/items/{second['id']}", "PATCH",
                             json.dumps({"version": second["version"], "type": 4,
                                         "accountId": accounts["TA"], "adjustmentDirection": 2}).encode(), auth)
assert status == 400 and bad_direction["code"] == 40001, (status, bad_direction)
status, missing_direction = call(f"/api/finance/imports/batches/{batch_id}/items/{second['id']}", "PATCH",
                                 json.dumps({"version": second["version"], "type": 4,
                                             "accountId": accounts["TA"]}).encode(), auth)
assert status == 400 and missing_direction["code"] == 40001, (status, missing_direction)

status, adjusted = call(f"/api/finance/imports/batches/{batch_id}/items/{second['id']}", "PATCH",
                        json.dumps({"version": second["version"], "type": 4,
                                    "accountId": accounts["TA"], "adjustmentDirection": 0}).encode(), auth)
assert status == 200 and adjusted["code"] == 0, adjusted
# 方向必须持久化并可回显。
assert adjusted["data"]["adjustmentDirection"] == 0, adjusted["data"]

status, accepted = call(f"/api/finance/imports/batches/{batch_id}/confirm", "POST",
                        json.dumps({"requestId": "ta-c-" + uuid.uuid4().hex[:8], "items": [
                            {"itemId": first["id"], "version": patched["data"]["version"]},
                            {"itemId": second["id"], "version": adjusted["data"]["version"]}]}).encode(), auth)
assert status == 202, accepted
state = accepted["data"]["state"]
operation_id = accepted["data"]["operationId"]
for _ in range(80):
    if state >= 2:
        break
    time.sleep(0.4)
    _, operation = call(f"/api/finance/imports/operations/{operation_id}", headers=auth)
    state = operation["data"]["state"]
assert state == 2, state

_, batch = call("/api/finance/imports/batches/" + batch_id, headers=auth)
assert batch["data"]["counts"]["created"] == 2, batch["data"]["counts"]

_, detail_a = call("/api/finance/accounts/" + accounts["TA"], headers=auth)
_, detail_b = call("/api/finance/accounts/" + accounts["TB"], headers=auth)
assert Decimal(detail_a["data"]["currentBalance"]) == adjust_amount - transfer_amount, detail_a["data"]
assert Decimal(detail_b["data"]["currentBalance"]) == transfer_amount, detail_b["data"]
print("TRANSFER_OK", json.dumps({"transfer": str(transfer_amount), "adjust": str(adjust_amount)}))
