"""隐私回归：接口只返回脱敏值，且拒绝把脱敏值写回。"""
import json
import ssl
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
    "name": "PRIV-" + uuid.uuid4().hex[:6], "accountType": 0, "openingBalance": "1000.00",
    "openingBalanceAt": "2023-12-01T00:00:00Z"}).encode(), auth)
account_id = account["data"]["id"]
status, categories = call("/api/finance/categories?type=1", headers=auth)
category_id = categories["data"][0]["id"]

marker = "合成商户" + uuid.uuid4().hex[:4]
status, created = call("/api/finance/transactions", "POST", json.dumps({
    "requestId": "priv-" + uuid.uuid4().hex[:8], "type": 1, "amount": "12.34",
    "categoryId": category_id, "accountId": account_id, "occurredAt": "2024-01-05T02:00:00Z",
    "merchant": marker, "remark": "合成备注" + uuid.uuid4().hex[:4]}).encode(), auth)
assert status == 200 and created["code"] == 0, created
transaction_id = created["data"]["id"]
assert "*" in (created["data"]["merchant"] or ""), created
assert marker not in json.dumps(created, ensure_ascii=False)

# 列表与详情同样不得出现原文。
# 按刚建的账户过滤：库里可能已有大量同月历史/压测数据，分页前 50 条未必包含新交易。
status, page = call("/api/finance/transactions?page=1&size=50&month=2024-01&accountId=" + account_id,
                    headers=auth)
assert status == 200, page
row = next(item for item in page["data"]["items"] if item["id"] == transaction_id)
assert marker not in json.dumps(row, ensure_ascii=False), row
status, detail = call(f"/api/finance/transactions/{transaction_id}", headers=auth)
assert marker not in json.dumps(detail, ensure_ascii=False), detail

# 把脱敏值写回必须被拒绝。
status, rejected = call(f"/api/finance/transactions/{transaction_id}", "PUT", json.dumps({
    "version": row["version"], "type": 1, "amount": "12.34", "categoryId": category_id,
    "fromAccountId": account_id, "occurredAt": "2024-01-05T02:00:00Z",
    "merchant": row["merchant"], "remark": row["remark"]}).encode(), auth)
assert status == 400 and rejected["code"] == 40001, (status, rejected)

# 省略字段（缺省保留）应成功且不改变脱敏结果。
status, kept = call(f"/api/finance/transactions/{transaction_id}", "PUT", json.dumps({
    "version": row["version"], "type": 1, "amount": "12.34", "categoryId": category_id,
    "fromAccountId": account_id, "occurredAt": "2024-01-05T02:00:00Z"}).encode(), auth)
assert status == 200 and kept["code"] == 0, kept
assert marker not in json.dumps(kept, ensure_ascii=False), kept
print("PRIVACY_OK", json.dumps({"maskedInResponses": True, "maskedWriteback": 40001,
                                "omitKeepsValue": True}))
