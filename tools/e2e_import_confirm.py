"""开发环境确认入账检查：补充账户/分类 → 确认 → 余额与交易核对 → 重传判重。

只使用合成样例；不打印令牌、金额明细或隐私原文。
"""
import json
import ssl

from import_e2e_support import review_if_needed
import sys
import time
import urllib.error
import urllib.request
import uuid

BASE = sys.argv[1] if len(sys.argv) > 1 else "https://localhost:18443"
ENV = sys.argv[2] if len(sys.argv) > 2 else ".env"
FIXTURE = "backend/src/test/resources/finance/import/alipay-synthetic-b.csv"

ctx = ssl.create_default_context()
ctx.check_hostname = False
ctx.verify_mode = ssl.CERT_NONE


def env_values(path):
    values = {}
    for line in open(path, encoding="utf-8"):
        line = line.strip()
        if line and not line.startswith("#") and "=" in line:
            key, value = line.split("=", 1)
            values[key] = value
    return values


values = env_values(ENV)

# 每轮使用不同来源编号，避免上一轮已登记来源导致全部判重。
suffix = uuid.uuid4().hex[:6].upper()
raw = open(FIXTURE, "rb").read().decode("gb18030")
raw = raw.replace("SYN-BLI", "SYN-" + suffix + "-").replace("SYN-BM", "SYN-M" + suffix + "-")
TEMP_FIXTURE = "/tmp/import-confirm-" + suffix + ".csv"
open(TEMP_FIXTURE, "wb").write(raw.encode("gb18030"))


def call(path, method="GET", body=None, headers=None):
    request = urllib.request.Request(BASE + path, data=body, method=method)
    for key, value in (headers or {}).items():
        request.add_header(key, value)
    try:
        with urllib.request.urlopen(request, context=ctx, timeout=30) as response:
            return response.status, json.loads(response.read().decode("utf-8"))
    except urllib.error.HTTPError as failure:
        return failure.code, json.loads(failure.read().decode("utf-8"))


status, login = call("/api/auth/login", "POST",
                     json.dumps({"username": values["BOOTSTRAP_USERNAME"],
                                 "password": values["BOOTSTRAP_PASSWORD"]}).encode(),
                     {"Content-Type": "application/json"})
assert status == 200 and login["code"] == 0
auth = {"Authorization": "Bearer " + login["data"]["token"], "Content-Type": "application/json"}
json_auth = auth

# 账户：没有就创建一个基准时间早于样例交易的合成账户。
status, created = call("/api/finance/accounts", "POST", json.dumps({
    "name": "E2E账户-" + uuid.uuid4().hex[:8], "accountType": 0, "openingBalance": "0.00",
    "openingBalanceAt": "2023-12-01T00:00:00Z"}).encode(), auth)
assert status == 200 and created["code"] == 0, created
account_id = created["data"]["id"]

status, categories = call("/api/finance/categories?type=1", headers=auth)
assert status == 200 and categories["data"], categories
category_id = categories["data"][0]["id"]


def upload():
    boundary = "----cfm" + uuid.uuid4().hex
    payload = open(TEMP_FIXTURE, "rb").read()
    parts = [b"--" + boundary.encode(),
             b'Content-Disposition: form-data; name="platform"', b"", b"2",
             b"--" + boundary.encode(),
             b'Content-Disposition: form-data; name="requestId"', b"", ("cfm-" + uuid.uuid4().hex[:10]).encode(),
             b"--" + boundary.encode(),
             b'Content-Disposition: form-data; name="file"; filename="synthetic.csv"',
             b"Content-Type: text/csv", b"", payload,
             b"--" + boundary.encode() + b"--", b""]
    body = b"\r\n".join(parts)
    headers = {"Authorization": auth["Authorization"],
               "Content-Type": "multipart/form-data; boundary=" + boundary}
    status, accepted = call("/api/finance/imports/batches", "POST", body, headers)
    assert status == 202 and accepted["code"] == 0, accepted
    return accepted["data"]


def wait_preview(batch_id):
    for _ in range(40):
        _, batch = call("/api/finance/imports/batches/" + batch_id, headers=auth)
        if batch["data"]["state"] != 1:
            return batch["data"]
        time.sleep(0.4)
    raise AssertionError("stuck parsing")


first = upload()
wait_preview(first["batchId"])
_, page = call(f"/api/finance/imports/batches/{first['batchId']}/items?page=1&size=50", headers=auth)
candidates = [row for row in page["data"]["items"]
              if row["proposedType"] == 1 and row["validationState"] == 0
              and row["sourceStatus"] not in (3, 4)][:3]
# 合成样例只含两条可入账支出，第三条用于其它断言；这里要求至少两条。
assert len(candidates) >= 2, [(row["id"], row["proposedType"], row["validationState"], row["sourceStatus"])
                              for row in page["data"]["items"]]

# 平台关闭/失败行只能跳过：补全后强制入账必须被门禁拒绝。
skippable = next((row for row in page["data"]["items"] if row["sourceStatus"] in (3, 4)), None)
if skippable is not None:
    status, denied = call(f"/api/finance/imports/batches/{first['batchId']}/items", "PATCH",
                          json.dumps({"items": [{"itemId": skippable["id"],
                                                 "patch": {"version": skippable["version"],
                                                           "accountId": account_id,
                                                           "categoryId": category_id}}]}).encode(), auth)
    assert status == 200 and denied["data"]["counts"]["failed"] == 1, denied["data"]["counts"]
    assert denied["data"]["items"][0]["code"] == 42220, denied["data"]["items"][0]

status, bulk = call(f"/api/finance/imports/batches/{first['batchId']}/items", "PATCH",
                    json.dumps({"items": [{"itemId": row["id"],
                                           "patch": {"version": row["version"], "accountId": account_id,
                                                     "categoryId": category_id}} for row in candidates]
                                          + [{"itemId": candidates[0]["id"],
                                              "patch": {"version": "999999", "selected": True}}]}).encode(),
                    auth)
assert status == 200 and bulk["code"] == 0, bulk
expected_total = len(candidates) + 1
assert bulk["data"]["counts"] == {"total": expected_total, "succeeded": len(candidates), "failed": 1,
                                  "unprocessed": 0}, bulk["data"]["counts"]

_, page = call(f"/api/finance/imports/batches/{first['batchId']}/items?page=1&size=50", headers=auth)
chosen = [row for row in page["data"]["items"] if row["id"] in {c["id"] for c in candidates}]
assert all(row["validationState"] == 0 for row in chosen), chosen
# 补全后的映射必须回显，否则界面看不到已有账户/分类。
assert all(row["categoryId"] == category_id for row in chosen), chosen
assert all(row["fromAccountId"] == account_id for row in chosen), chosen

# 引用不存在的分类应在 PATCH 阶段被拒绝，而不是拖到确认。
other = next(row for row in page["data"]["items"] if row["id"] not in {c["id"] for c in chosen}
             and row["proposedType"] in (0, 1))
status, bad = call(f"/api/finance/imports/batches/{first['batchId']}/items", "PATCH",
                   json.dumps({"items": [{"itemId": other["id"],
                                          "patch": {"version": other["version"],
                                                    "categoryId": "999999999"}}]}).encode(), auth)
assert status == 200 and bad["data"]["counts"]["failed"] == 1, bad["data"]["counts"]
items = [{"itemId": row["id"], "version": review_if_needed(call, json_auth, first["batchId"], row)}
         for row in chosen]
status, accepted = call(f"/api/finance/imports/batches/{first['batchId']}/confirm", "POST",
                        json.dumps({"requestId": "confirm-" + uuid.uuid4().hex[:10], "items": items}).encode(), auth)
assert status == 202 and accepted["code"] == 0, accepted
operation_id = accepted["data"]["operationId"]
operation_state = accepted["data"]["state"]
for _ in range(80):
    if operation_state >= 2:
        break
    time.sleep(0.4)
    _, operation = call(f"/api/finance/imports/operations/{operation_id}", headers=auth)
    operation_state = operation["data"]["state"]
assert operation_state == 2, operation
_, batch = call(f"/api/finance/imports/batches/{first['batchId']}", headers=auth)
counts = batch["data"]["counts"]
assert counts["created"] == len(candidates), counts

_, opres = call(f"/api/finance/imports/operations/{operation_id}/results", headers=auth)
assert opres["data"]["total"] == len(candidates), opres["data"]["total"]
assert all(row["processingState"] == 1 for row in opres["data"]["items"])
assert "amount" not in opres["data"]["items"][0] and "merchantMasked" not in opres["data"]["items"][0]

_, txns = call("/api/finance/transactions?page=1&size=50&month=2024-01", headers=auth)
assert txns["data"]["total"] >= 3, txns["data"]["total"]

second = upload()
wait_preview(second["batchId"])
_, again = call(f"/api/finance/imports/batches/{second['batchId']}/items?page=1&size=50", headers=auth)
duplicates = sum(1 for row in again["data"]["items"] if row["validationState"] == 2)
assert duplicates >= len(candidates), duplicates

# 对已判重条目强行补全并确认：必须被来源占位唯一约束拒绝，且不新增交易。
dup = next(row for row in again["data"]["items"] if row["validationState"] == 2 and row["proposedType"] == 1)
status, patched = call(f"/api/finance/imports/batches/{second['batchId']}/items/{dup['id']}", "PATCH",
                       json.dumps({"version": dup["version"], "accountId": account_id,
                                   "categoryId": category_id}).encode(), auth)
assert status == 200 and patched["code"] == 0, patched
_, before = call("/api/finance/transactions?page=1&size=1&month=2024-01", headers=auth)
before_total = before["data"]["total"]
status, accepted = call(f"/api/finance/imports/batches/{second['batchId']}/confirm", "POST",
                        json.dumps({"requestId": "dup-c-" + uuid.uuid4().hex[:8],
                                    "items": [{"itemId": dup["id"],
                                               "version": review_if_needed(call, json_auth,
                                                                           second["batchId"],
                                                                           patched["data"])}]}).encode(), auth)
assert status == 202, accepted
op_id = accepted["data"]["operationId"]
state = accepted["data"]["state"]
for _ in range(80):
    if state >= 2:
        break
    time.sleep(0.4)
    _, op = call(f"/api/finance/imports/operations/{op_id}", headers=auth)
    state = op["data"]["state"]
assert state == 4, state
_, after = call("/api/finance/transactions?page=1&size=1&month=2024-01", headers=auth)
assert after["data"]["total"] == before_total, (before_total, after["data"]["total"])

print("CONFIRM_OK", json.dumps({"created": counts["created"], "duplicateOnReupload": duplicates}))
