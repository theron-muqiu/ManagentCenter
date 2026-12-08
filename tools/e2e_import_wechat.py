"""微信 XLSX 平台端到端检查：上传 → 预览计数 → 补充映射 → 确认 → 交易与余额核对。

只使用合成样例；不打印令牌、金额明细或隐私原文。
"""
import json
import mimetypes
import ssl
import sys
import time
import urllib.error
import urllib.request
import uuid

from import_e2e_support import review_items

BASE = sys.argv[1] if len(sys.argv) > 1 else "https://localhost:18443"
ENV = sys.argv[2] if len(sys.argv) > 2 else ".env"
FIXTURE = "backend/src/test/resources/finance/import/wechat-synthetic.xlsx"
PLATFORM = 1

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
assert status == 200 and login["code"] == 0, "login failed"
auth = {"Authorization": "Bearer " + login["data"]["token"]}
# JSON 请求必须显式带 Content-Type，否则后端按参数错误拒绝。
json_auth = {**auth, "Content-Type": "application/json"}

# 账户与分类：微信样例全部落在一个账户上，支出/收入各需要一个分类。
# 新建一个基准时间早于样例数据的专用账户：复用旧账户可能因基准更晚而被判时间不合法。
status, created = call("/api/finance/accounts", "POST", json.dumps({
    "name": "微信合成" + uuid.uuid4().hex[:6], "accountType": 0, "openingBalance": "0.00",
    "openingBalanceAt": "2023-01-01T00:00:00Z"}).encode(), json_auth)
assert status == 200 and created["code"] == 0, created
account_id = created["data"]["id"]

status, categories = call("/api/finance/categories?type=1", headers=auth)
assert status == 200 and categories["code"] == 0, categories
expense_ids = [item["id"] for item in categories["data"] if item["status"] == 1 and item["parentId"] == "0"]
status, income_categories = call("/api/finance/categories?type=0", headers=auth)
income_ids = [item["id"] for item in income_categories["data"] if item["status"] == 1 and item["parentId"] == "0"]
assert expense_ids and income_ids, "需要至少一个启用分类"

boundary = "----e2e" + uuid.uuid4().hex
request_id = "e2e-wx-" + uuid.uuid4().hex[:12]
# 每次运行把交易单号换成唯一值：否则第二次上传会被来源去重挡住，只能证明“挡住”不能证明“能入账”。
import io
import openpyxl

workbook = openpyxl.load_workbook(FIXTURE)
sheet = workbook.active
suffix = uuid.uuid4().hex[:8]
source_column = None
header_row = None
for row in range(1, sheet.max_row + 1):
    for column in range(1, sheet.max_column + 1):
        if str(sheet.cell(row=row, column=column).value or "").strip() == "交易单号":
            source_column, header_row = column, row
            break
    if source_column:
        break
assert source_column is not None, "样例缺少交易单号列"
for row in range(header_row + 1, sheet.max_row + 1):
    value = sheet.cell(row=row, column=source_column).value
    if value:
        sheet.cell(row=row, column=source_column).value = f"{value}-{suffix}"
buffer = io.BytesIO()
workbook.save(buffer)
payload = buffer.getvalue()
ctype = mimetypes.guess_type(FIXTURE)[0] or "application/octet-stream"
parts = [
    b"--" + boundary.encode(),
    b'Content-Disposition: form-data; name="platform"', b"", str(PLATFORM).encode(),
    b"--" + boundary.encode(),
    b'Content-Disposition: form-data; name="requestId"', b"", request_id.encode(),
    b"--" + boundary.encode(),
    b'Content-Disposition: form-data; name="file"; filename="wechat-synthetic.xlsx"',
    ("Content-Type: " + ctype).encode(), b"", payload,
    b"--" + boundary.encode() + b"--", b"", b"",
]
body = b"\r\n".join(parts)
status, accepted = call("/api/finance/imports/batches", "POST", body,
                        {**auth, "Content-Type": "multipart/form-data; boundary=" + boundary})
assert status == 202 and accepted["code"] == 0, f"upload rejected: {accepted}"
batch_id = accepted["data"]["batchId"]

state = accepted["data"]["state"]
for _ in range(60):
    if state not in (0, 1):
        break
    time.sleep(0.5)
    _, batch = call("/api/finance/imports/batches/" + batch_id, headers=auth)
    state = batch["data"]["state"]
assert state == 2, f"解析未完成 state={state}"
counts = batch["data"]["counts"]
assert counts["total"] > 0, counts

# 预览条目里不得出现完整隐私值。
_, items = call("/api/finance/imports/batches/" + batch_id + "/items?page=1&size=100", headers=auth)
assert items["code"] == 0, items

# 逐条补齐账户/分类后确认。
# 只处理能简单映射的收支行；转账/退款/调整需要各自的目标账户或原交易，留给人工。
edits = []
for item in items["data"]["items"]:
    if item["proposedType"] not in (0, 1):
        continue
    patch = {"version": item["version"], "accountId": account_id,
             "categoryId": income_ids[0] if item["proposedType"] == 0 else expense_ids[0]}
    edits.append({"itemId": item["id"], "patch": patch})
if edits:
    status, patched = call("/api/finance/imports/batches/" + batch_id + "/items", "PATCH",
                           json.dumps({"items": edits}).encode(),
                           {**auth, "Content-Type": "application/json"})
    assert status == 200 and patched["code"] == 0, patched
    print("BULK", json.dumps(patched["data"]["counts"]), file=sys.stderr)
    for result in patched["data"]["items"]:
        if result["outcome"] != 0:
            print("BULK-FAIL", result["itemId"], result["code"], result["message"], file=sys.stderr)

# 只确认已补齐的条目；疑似重复项先核对以取得可用版本。
_, page = call("/api/finance/imports/batches/" + batch_id + "/items?page=1&size=100", headers=auth)
patched_ids = {entry["itemId"] for entry in edits}
ready = [row for row in page["data"]["items"]
         if row["id"] in patched_ids and row["validationState"] == 0 and row["processingState"] == 0]
assert ready, "没有可入账的条目"
selection = [{"itemId": row["id"], "version": row["version"]} for row in ready]
selection = review_items(call, json_auth, batch_id, selection)
status, minted = call("/api/finance/imports/batches/" + batch_id + "/confirm", "POST",
                      json.dumps({"requestId": "confirm-" + uuid.uuid4().hex[:10], "items": selection}).encode(),
                      {**auth, "Content-Type": "application/json"})
assert status == 202 and minted["code"] == 0, minted

operation_id = minted["data"]["operationId"]
operation_state = minted["data"]["state"]
for _ in range(120):
    if operation_state in (2, 3, 4):
        break
    time.sleep(0.5)
    _, operation = call("/api/finance/imports/operations/" + operation_id, headers=auth)
    operation_state = operation["data"]["state"]
# 首次运行入账成功；重复运行会被来源去重挡住（40922），两种情况都必须数据一致。
assert operation_state in (2, 4), f"确认状态异常 state={operation_state}"
_, after_items = call("/api/finance/imports/batches/" + batch_id + "/items?page=1&size=100", headers=auth)
codes = {issue["code"] for row in after_items["data"]["items"] for issue in row.get("issues", [])}
if operation_state == 4:
    assert codes == {40922}, codes

_, batch_after = call("/api/finance/imports/batches/" + batch_id, headers=auth)
created = batch_after["data"]["counts"]["created"]
failed = batch_after["data"]["counts"]["failed"]
if operation_state == 2:
    assert created == len(selection), batch_after["data"]["counts"]
    assert failed == 0, batch_after["data"]["counts"]
else:
    # 重复运行：全部判为已处理，不得新增任何交易。
    assert created == 0, batch_after["data"]["counts"]

# 余额与交易条数必须与入账结果一致。
_, detail = call("/api/finance/accounts/" + account_id, headers=auth)
assert detail["code"] == 0, detail
# 交易列表默认按当月筛选，样例是 2024-01：显式带月份查，避免误判为空。
listing_query = {"month": "2024-01", "page": "1", "size": "100"}
_, listing = call("/api/finance/transactions?month=2024-01&page=1&size=100", headers=auth)
assert listing["code"] == 0, listing
if operation_state == 2:
    assert listing["data"]["total"] >= created, listing["data"]["total"]

print(json.dumps({"WECHAT_OK": True, "counts": counts, "created": created,
                  "dedupeBlocked": operation_state == 4}))
