"""开发环境生命周期检查：预览取消立即失效、读取时过期、操作类型真实值。

只使用合成样例；不打印令牌或隐私明文。
"""
import json
import subprocess
import sys
import time
import urllib.error
import urllib.request

BASE = sys.argv[1] if len(sys.argv) > 1 else "https://localhost:18443"
ENV = sys.argv[2] if len(sys.argv) > 2 else ".env"


def env_values(path):
    values = {}
    with open(path, encoding="utf-8") as handle:
        for line in handle:
            line = line.strip()
            if line and not line.startswith("#") and "=" in line:
                key, value = line.split("=", 1)
                values[key] = value
    return values


import ssl

ctx = ssl.create_default_context()
ctx.check_hostname = False
ctx.verify_mode = ssl.CERT_NONE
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


def login():
    status, body = call("/api/auth/login", "POST",
                        json.dumps({"username": values["BOOTSTRAP_USERNAME"],
                                    "password": values["BOOTSTRAP_PASSWORD"]}).encode(),
                        {"Content-Type": "application/json"})
    assert status == 200 and body["code"] == 0
    return {"Authorization": "Bearer " + body["data"]["token"]}


def upload(auth, request_id, fixture="backend/src/test/resources/finance/import/alipay-synthetic.csv"):
    import uuid
    boundary = "----life" + uuid.uuid4().hex
    payload = open(fixture, "rb").read()
    parts = [b"--" + boundary.encode(),
             b'Content-Disposition: form-data; name="platform"', b"", b"2",
             b"--" + boundary.encode(),
             b'Content-Disposition: form-data; name="requestId"', b"", request_id.encode(),
             b"--" + boundary.encode(),
             b'Content-Disposition: form-data; name="file"; filename="synthetic.csv"',
             b"Content-Type: text/csv", b"", payload,
             b"--" + boundary.encode() + b"--", b""]
    status, body = call("/api/finance/imports/batches", "POST", b"\r\n".join(parts),
                        {**auth, "Content-Type": "multipart/form-data; boundary=" + boundary})
    assert status == 202 and body["code"] == 0, body
    return body["data"]


def wait_preview(auth, batch_id):
    for _ in range(40):
        _, body = call("/api/finance/imports/batches/" + batch_id, headers=auth)
        if body["data"]["state"] != 1:
            return body["data"]
        time.sleep(0.4)
    raise AssertionError("batch stuck in parsing")


auth = login()
json_auth = {**auth, "Content-Type": "application/json"}

first = upload(auth, "life-" + str(int(time.time())))
wait_preview(auth, first["batchId"])
status, cancelled = call(f"/api/finance/imports/batches/{first['batchId']}/cancel", "POST", b"", auth)
assert status == 200 and cancelled["data"]["state"] == 7, cancelled
status, denied = call(f"/api/finance/imports/batches/{first['batchId']}/items", headers=auth)
assert status == 410 and denied["code"] == 41021, (status, denied)

# 取消后编辑/确认同样必须 410，而不是只拒绝预览。
status, patch_denied = call(f"/api/finance/imports/batches/{first['batchId']}/items/1", "PATCH",
                             json.dumps({"version": "0"}).encode(), json_auth)
assert status == 410 and patch_denied["code"] == 41021, (status, patch_denied)
status, confirm_denied = call(f"/api/finance/imports/batches/{first['batchId']}/confirm", "POST",
                              json.dumps({"requestId": "lc-cancel", "items": [{"itemId": "1",
                                                                             "version": "0"}]}).encode(), json_auth)
assert status == 410 and confirm_denied["code"] == 41021, (status, confirm_denied)

# 批次列表/详情/operation 仍必须 200，历史可查。
status, listing = call("/api/finance/imports/batches?page=1&size=20", headers=auth)
assert status == 200, status
status, detail = call(f"/api/finance/imports/batches/{first['batchId']}", headers=auth)
assert status == 200 and detail["data"]["state"] == 7, (status, detail)
status, operation = call(f"/api/finance/imports/operations/{first['operationId']}", headers=auth)
assert status == 200 and operation["data"]["state"] >= 2, (status, operation)

# 核对接口同样必须 410，不能绕过生命周期门禁。
status, review_denied = call(f"/api/finance/imports/batches/{first['batchId']}/items/1/review", "POST",
                             json.dumps({"version": "0", "candidateToken": "0" * 32}).encode(), json_auth)
assert status == 410 and review_denied["code"] == 41021, (status, review_denied)

status, history = call(f"/api/finance/imports/batches/{first['batchId']}/results", headers=auth)
assert status == 200 and history["data"]["total"] == 6, history
allowed = {"id", "rowNo", "processingState", "issues", "resultTransactionId"}
for row in history["data"]["items"]:
    assert set(row) == allowed, row
    assert "amount" not in row and "merchantMasked" not in row and "sourceIdMasked" not in row

status, operation = call(f"/api/finance/imports/operations/{first['operationId']}", headers=auth)
assert status == 200 and operation["data"]["kind"] == 0, operation

second = upload(auth, "life-" + str(int(time.time())) + "-2")
wait_preview(auth, second["batchId"])
sql = ("UPDATE finance_import_batch SET expires_at = UTC_TIMESTAMP(3) - INTERVAL 1 MINUTE "
       f"WHERE id = {int(second['batchId'])};")
subprocess.run(["docker", "compose", "exec", "-T", "mysql", "sh", "-lc",
                'mysql -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DATABASE" -e ' + json.dumps(sql)],
               cwd="/mnt/d/workspace/local/ManagetnmentControl", check=True,
               stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
_, expired = call(f"/api/finance/imports/batches/{second['batchId']}", headers=auth)
assert expired["data"]["state"] == 8, expired
status, gone = call(f"/api/finance/imports/batches/{second['batchId']}/items", headers=auth)
assert status == 410 and gone["code"] == 41020, (status, gone)
status, patch_expired = call(f"/api/finance/imports/batches/{second['batchId']}/items/1", "PATCH",
                             json.dumps({"version": "0"}).encode(), json_auth)
assert status == 410 and patch_expired["code"] == 41020, (status, patch_expired)
status, confirm_expired = call(f"/api/finance/imports/batches/{second['batchId']}/confirm", "POST",
                               json.dumps({"requestId": "lc-expired", "items": [{"itemId": "1",
                                                                                "version": "0"}]}).encode(), json_auth)
assert status == 410 and confirm_expired["code"] == 41020, (status, confirm_expired)
status, kept = call(f"/api/finance/imports/batches/{second['batchId']}/results", headers=auth)
assert status == 200 and kept["data"]["total"] == 6, kept
print("LIFECYCLE_OK", json.dumps({"cancel": 41021, "expired": 41020, "kind": 0}))
