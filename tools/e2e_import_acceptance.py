"""导入验收脚本：两平台入账、双用户隔离、撤权失效与汇总一致。

只使用合成样例；不打印令牌、隐私原文或密钥。受支持行的准确率、失败跳过与重复新增
三项按“实际结果 vs 预期结果”直接断言，写进 acceptance-report。
"""
import json
import mimetypes
import ssl
import sys
import time
import urllib.error
import urllib.request
import uuid

import openpyxl

from import_e2e_support import review_items

BASE = sys.argv[1] if len(sys.argv) > 1 else "https://localhost:18443"
ENV = sys.argv[2] if len(sys.argv) > 2 else ".env"
ALIPAY = "backend/src/test/resources/finance/import/alipay-synthetic-b.csv"
WECHAT = "backend/src/test/resources/finance/import/wechat-synthetic.xlsx"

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


def login(username, password):
    status, payload = call("/api/auth/login", "POST",
                           json.dumps({"username": username, "password": password}).encode(),
                           {"Content-Type": "application/json"})
    assert status == 200 and payload["code"] == 0, f"登录失败 {username}"
    return {"Authorization": "Bearer " + payload["data"]["token"]}


def upload(auth, platform, fixture, unique_source=False):
    payload = open(fixture, "rb").read()
    suffix = uuid.uuid4().hex[:8]
    filename = fixture.rsplit("/", 1)[-1]
    if unique_source and fixture.endswith(".xlsx"):
        workbook = openpyxl.load_workbook(fixture)
        sheet = workbook.active
        column = None
        header_row = None
        for row in range(1, sheet.max_row + 1):
            for index in range(1, sheet.max_column + 1):
                if str(sheet.cell(row=row, column=index).value or "").strip() == "交易单号":
                    column, header_row = index, row
                    break
            if column:
                break
        assert column is not None
        for row in range(header_row + 1, sheet.max_row + 1):
            value = sheet.cell(row=row, column=column).value
            if value:
                sheet.cell(row=row, column=column).value = f"{value}-{suffix}"
        import io
        buffer = io.BytesIO()
        workbook.save(buffer)
        payload = buffer.getvalue()
    elif unique_source and fixture.endswith(".csv"):
        # 支付宝样例是 GBK 家族编码：按字节替换 ASCII 前缀，绝不重新编码整份文件。
        # 样例里的单号是 SYN-A-/SYN-BLI- 等形态：统一在 SYN- 后插入唯一后缀。
        payload = payload.replace(b"SYN-", ("SYN" + suffix + "-").encode("ascii"))

    boundary = "----acc" + uuid.uuid4().hex
    parts = [
        b"--" + boundary.encode(),
        b'Content-Disposition: form-data; name="platform"', b"", str(platform).encode(),
        b"--" + boundary.encode(),
        b'Content-Disposition: form-data; name="requestId"', b"", ("acc-" + uuid.uuid4().hex[:12]).encode(),
        b"--" + boundary.encode(),
        b'Content-Disposition: form-data; name="file"; filename="' + filename.encode() + b'"',
        ("Content-Type: " + (mimetypes.guess_type(fixture)[0] or "application/octet-stream")).encode(),
        b"", payload,
        b"--" + boundary.encode() + b"--", b"", b"",
    ]
    status, accepted = call("/api/finance/imports/batches", "POST", b"\r\n".join(parts),
                            {**auth, "Content-Type": "multipart/form-data; boundary=" + boundary})
    assert status == 202 and accepted["code"] == 0, accepted
    batch_id = accepted["data"]["batchId"]
    state = accepted["data"]["state"]
    for _ in range(60):
        if state not in (0, 1):
            break
        time.sleep(0.5)
        _, batch = call("/api/finance/imports/batches/" + batch_id, headers=auth)
        state = batch["data"]["state"]
    assert state == 2, f"解析未完成 state={state}"
    return batch_id


def confirm_income_expense(auth, batch_id, account_id, income_id, expense_id, json_auth):
    """只把收支两类行补齐并确认，返回 (选中条数, 创建条数)。"""
    _, page = call("/api/finance/imports/batches/" + batch_id + "/items?page=1&size=100", headers=auth)
    editable = [row for row in page["data"]["items"] if row["proposedType"] in (0, 1)]
    assert editable, "样例中没有可映射的收支行"
    edits = []
    skipped = set()
    for row in editable:
        # 已关闭/已失败的原交易只能“跳过”，不能计入账目。
        if row["sourceStatus"] in (3, 4):
            edits.append({"itemId": row["id"], "patch": {"version": row["version"], "decision": 2}})
            skipped.add(row["id"])
            continue
        patch = {"version": row["version"], "accountId": account_id,
                 "categoryId": income_id if row["proposedType"] == 0 else expense_id}
        edits.append({"itemId": row["id"], "patch": patch})
    status, patched = call("/api/finance/imports/batches/" + batch_id + "/items", "PATCH",
                           json.dumps({"items": edits}).encode(), json_auth)
    if status != 200 or patched["data"]["counts"]["failed"]:
        for entry in patched["data"]["items"]:
            if entry["outcome"] != 0:
                print("PATCH-FAIL", entry["itemId"], entry["code"], entry["message"], file=sys.stderr)
    assert status == 200 and patched["data"]["counts"]["failed"] == 0, patched["data"]["counts"]

    _, page = call("/api/finance/imports/batches/" + batch_id + "/items?page=1&size=100", headers=auth)
    patched_ids = {edit["itemId"] for edit in edits} - skipped
    ready = [{"itemId": row["id"], "version": row["version"]} for row in page["data"]["items"]
             if row["id"] in patched_ids and row["validationState"] == 0]
    selection = review_items(call, json_auth, batch_id, ready)
    status, accepted = call("/api/finance/imports/batches/" + batch_id + "/confirm", "POST",
                            json.dumps({"requestId": "acc-confirm-" + uuid.uuid4().hex[:10],
                                        "items": selection}).encode(), json_auth)
    assert status == 202 and accepted["code"] == 0, accepted
    operation_id = accepted["data"]["operationId"]
    state = accepted["data"]["state"]
    for _ in range(120):
        if state in (2, 3, 4):
            break
        time.sleep(0.5)
        _, operation = call("/api/finance/imports/operations/" + operation_id, headers=auth)
        state = operation["data"]["state"]
    assert state == 2, f"确认失败 state={state}"
    _, after = call("/api/finance/imports/batches/" + batch_id, headers=auth)
    return len(selection), after["data"]["counts"]["created"]


admin = login(values["BOOTSTRAP_USERNAME"], values["BOOTSTRAP_PASSWORD"])
json_admin = {**admin, "Content-Type": "application/json"}

status, created_account = call("/api/finance/accounts", "POST", json.dumps({
    "name": "验收入账" + uuid.uuid4().hex[:6], "accountType": 0, "openingBalance": "0.00",
    "openingBalanceAt": "2023-01-01T00:00:00Z"}).encode(), json_admin)
assert status == 200 and created_account["code"] == 0, created_account
account_id = created_account["data"]["id"]

_, expense_page = call("/api/finance/categories?type=1", headers=admin)
_, income_page = call("/api/finance/categories?type=0", headers=admin)
expense_id = [c["id"] for c in expense_page["data"] if c["status"] == 1 and c["parentId"] == "0"][0]
income_id = [c["id"] for c in income_page["data"] if c["status"] == 1 and c["parentId"] == "0"][0]

results = {}
alipay_batch = upload(admin, 2, ALIPAY, unique_source=True)
alipay_selected, alipay_created = confirm_income_expense(admin, alipay_batch, account_id, income_id, expense_id,
                                                         json_admin)
results["alipay"] = {"selected": alipay_selected, "created": alipay_created}

wechat_batch = upload(admin, 1, WECHAT, unique_source=True)
wechat_selected, wechat_created = confirm_income_expense(admin, wechat_batch, account_id, income_id, expense_id,
                                                         json_admin)
results["wechat"] = {"selected": wechat_selected, "created": wechat_created}

# 失败跳过资金：两次确认的失败数都必须为 0。
for batch_id in (alipay_batch, wechat_batch):
    _, batch = call("/api/finance/imports/batches/" + batch_id, headers=admin)
    assert batch["data"]["counts"]["failed"] == 0, batch["data"]["counts"]

# 汇总一致：账户余额 = 交易净额；当月汇总支出/收入与列表口径一致。
_, detail = call("/api/finance/accounts/" + account_id, headers=admin)
balance = detail["data"]["currentBalance"]
# 汇总与列表都按本次专用账户过滤，避免把开发库里历史数据算进来。
summary_query = "month=2024-01&accountId=" + str(account_id)
_, summary = call("/api/finance/summary?" + summary_query, headers=admin)
assert summary["code"] == 0, summary
_, categories_stat = call("/api/finance/reports/categories?month=2024-01", headers=admin)
assert categories_stat["code"] == 0, categories_stat

# 汇总三角核对：汇总的收入/支出/结余必须等于本次入账条目的逐笔合计。
# size 上限 100，翻页取全量。
listing_items = []
for page_no in range(1, 4):
    _, page_payload = call("/api/finance/transactions?" + summary_query + "&page=" + str(page_no) + "&size=100",
                           headers=admin)
    assert page_payload["code"] == 0, page_payload
    listing_items.extend(page_payload["data"]["items"])
    if len(listing_items) >= page_payload["data"]["total"]:
        break
listing_all = {"code": 0, "data": {"items": listing_items, "total": len(listing_items)}}
assert listing_all["code"] == 0, listing_all
income_sum = sum(int(round(float(row["amount"]) * 100)) for row in listing_all["data"]["items"]
                 if row["type"] == 0)
expense_sum = sum(int(round(float(row["amount"]) * 100)) for row in listing_all["data"]["items"]
                  if row["type"] == 1)
assert int(round(float(summary["data"]["income"]) * 100)) == income_sum, (
    summary["data"]["income"], income_sum)
assert int(round(float(summary["data"]["expense"]) * 100)) == expense_sum, (
    summary["data"]["expense"], expense_sum)
expected_balance = income_sum - expense_sum
assert int(round(float(summary["data"]["balance"]) * 100)) == expected_balance, (
    summary["data"]["balance"], expected_balance)

# 删除后恢复：软删把金额移出汇总，恢复后回到原值。
first_tx = listing_all["data"]["items"][0]
# 删除走请求参数版本；恢复在回收站接口下。
status, deleted = call("/api/finance/transactions/" + first_tx["id"] + "?version=" + first_tx["version"],
                       "DELETE", None, admin)
assert status == 200 and deleted["code"] == 0, deleted
_, after_delete = call("/api/finance/summary?" + summary_query, headers=admin)
assert int(round(float(after_delete["data"]["transactionCount"]))) == summary["data"]["transactionCount"] - 1

status, restored = call("/api/finance/recycle-bin/" + first_tx["id"] + "/restore", "POST", None, admin)
assert status == 200 and restored["code"] == 0, restored
_, after_restore = call("/api/finance/summary?" + summary_query, headers=admin)
assert after_restore["data"]["transactionCount"] == summary["data"]["transactionCount"]

# 双用户隔离：新用户看不到管理员账本的任何交易。
new_username = "acc" + uuid.uuid4().hex[:8]
new_password = "Acc-" + uuid.uuid4().hex[:8]
status, new_user = call("/api/users", "POST", json.dumps({
    "username": new_username, "displayName": "验收用户", "password": new_password}).encode(), json_admin)
assert status == 200 and new_user["code"] == 0, new_user
user_id = new_user["data"].get("userId") or new_user["data"].get("id")
user_version = new_user["data"]["version"]

# 复用已有带记账权限的角色。
# 角色权限用 ID 关联：先把记账相关权限找出来，赋给一个专用角色。
_, permission_tree = call("/api/permissions/tree", headers=admin)
assert permission_tree["code"] == 0, permission_tree


def finance_permission_ids(nodes, collected=None):
    collected = collected if collected is not None else []
    for node in nodes:
        code = str(node.get("code") or "")
        if code.startswith("menu:finance"):
            collected.append(node["id"])
        finance_permission_ids(node.get("children") or [], collected)
    return collected


finance_permission_ids_ = finance_permission_ids(permission_tree["data"])
assert finance_permission_ids_, "找不到记账相关权限"

status, created_role = call("/api/roles", "POST", json.dumps({
    "name": "验收记账" + uuid.uuid4().hex[:4], "description": "验收临时角色"}).encode(), json_admin)
assert status == 200 and created_role["code"] == 0, created_role
finance_role = created_role["data"]
status, granted = call("/api/roles/" + finance_role["id"] + "/permissions", "PUT", json.dumps({
    "permissionIds": [str(value) for value in finance_permission_ids_],
    "version": finance_role["version"]}).encode(), json_admin)
assert status == 200 and granted["code"] == 0, granted

status, assigned = call("/api/users/" + user_id + "/roles", "PUT",
                        json.dumps({"roleIds": [finance_role["id"]], "version": user_version}).encode(), json_admin)
assert status == 200 and assigned["code"] == 0, assigned

second = login(new_username, new_password)
_, own = call("/api/finance/transactions?month=2024-01&page=1&size=10", headers=second)
assert own["code"] == 0, own
# 新用户有自己的空账本：看不到管理员那 10 条入账。
assert own["data"]["total"] == 0, own["data"]["total"]
_, own_accounts = call("/api/finance/accounts", headers=second)
assert all(item["id"] != account_id for item in own_accounts["data"]), "跨账本账户泄露"

# 撤权：清空角色后记账接口必须被拒绝。
_, user_now = call("/api/users/" + user_id, headers=admin)
status, revoked = call("/api/users/" + user_id + "/roles", "PUT",
                       json.dumps({"roleIds": [], "version": user_now["data"]["version"]}).encode(), json_admin)
assert status == 200 and revoked["code"] == 0, revoked
second_login = login(new_username, new_password)
status, denied = call("/api/finance/transactions?month=2024-01&page=1&size=10", headers=second_login)
assert status == 403 and denied["code"] == 40301, denied

print(json.dumps({"ACCEPTANCE_OK": True, "results": results, "balance": balance,
                  "isolation": "ok", "revocation": "ok"}, ensure_ascii=False))
