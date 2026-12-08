"""开发环境端到端检查：登录、上传合成账单、轮询、读取预览并断言脱敏。

仅用于本机开发验证，不打印令牌或明文隐私；凭据从 .env 读取。
"""
import json
import mimetypes
import ssl
import sys
import time
import urllib.request
import uuid

BASE = sys.argv[1] if len(sys.argv) > 1 else "https://localhost:18443"
FIXTURE = sys.argv[2]
ENV = sys.argv[3] if len(sys.argv) > 3 else ".env"
PLATFORM = int(sys.argv[4]) if len(sys.argv) > 4 else 2
EXPECTED = int(sys.argv[5]) if len(sys.argv) > 5 else 6


def env_values(path):
    values = {}
    with open(path, encoding="utf-8") as handle:
        for line in handle:
            line = line.strip()
            if line and not line.startswith("#") and "=" in line:
                key, value = line.split("=", 1)
                values[key] = value
    return values


ctx = ssl.create_default_context()
ctx.check_hostname = False
ctx.verify_mode = ssl.CERT_NONE
values = env_values(ENV)


def call(path, method="GET", body=None, headers=None):
    request = urllib.request.Request(BASE + path, data=body, method=method)
    for key, value in (headers or {}).items():
        request.add_header(key, value)
    with urllib.request.urlopen(request, context=ctx, timeout=30) as response:
        return response.status, json.loads(response.read().decode("utf-8"))


status, login = call("/api/auth/login", "POST",
                     json.dumps({"username": values["BOOTSTRAP_USERNAME"],
                                 "password": values["BOOTSTRAP_PASSWORD"]}).encode(),
                     {"Content-Type": "application/json"})
assert status == 200 and login["code"] == 0, "login failed"
token = login["data"]["token"]
auth = {"Authorization": "Bearer " + token}

boundary = "----e2e" + uuid.uuid4().hex
request_id = "e2e-" + uuid.uuid4().hex[:12]
with open(FIXTURE, "rb") as handle:
    payload = handle.read()
ctype = mimetypes.guess_type(FIXTURE)[0] or "application/octet-stream"
parts = [
    b"--" + boundary.encode(),
    b'Content-Disposition: form-data; name="platform"', b"", str(PLATFORM).encode(),
    b"--" + boundary.encode(),
    b'Content-Disposition: form-data; name="requestId"', b"", request_id.encode(),
    b"--" + boundary.encode(),
    b'Content-Disposition: form-data; name="file"; filename="synthetic.csv"',
    ("Content-Type: " + ctype).encode(), b"", payload,
    b"--" + boundary.encode() + b"--", b"",
]
body = b"\r\n".join(parts)
status, accepted = call("/api/finance/imports/batches", "POST", body,
                        {**auth, "Content-Type": "multipart/form-data; boundary=" + boundary})
assert status == 202 and accepted["code"] == 0, f"upload rejected: {accepted}"
batch_id = accepted["data"]["batchId"]

# 同文件二次上传：仍然受理，但要给出“相同文件”提示（只提示，不拦截）。
second_parts = []
for part in parts:
    if part == request_id.encode():
        second_parts.append((request_id + "-again").encode())
    else:
        second_parts.append(part)
status, duplicate = call("/api/finance/imports/batches", "POST", b"\r\n".join(second_parts),
                         {**auth, "Content-Type": "multipart/form-data; boundary=" + boundary})
assert status == 202 and duplicate["code"] == 0, duplicate
assert duplicate["data"]["sameFileAsBatchId"] == batch_id, duplicate["data"]

state = accepted["data"]["state"]
for _ in range(40):
    if state != 1:
        break
    time.sleep(0.5)
    _, batch = call("/api/finance/imports/batches/" + batch_id, headers=auth)
    state = batch["data"]["state"]

_, batch = call("/api/finance/imports/batches/" + batch_id, headers=auth)
counts = batch["data"]["counts"]
_, items = call(f"/api/finance/imports/batches/{batch_id}/items?page=1&size=50", headers=auth)
rows = items["data"]["items"]
print(json.dumps({"state": state, "counts": counts, "items": len(rows),
                  "first_masked": {"merchant": rows[0]["merchantMasked"],
                                   "sourceId": rows[0]["sourceIdMasked"],
                                   "amount": rows[0]["amount"],
                                   "proposedType": rows[0]["proposedType"]}}, ensure_ascii=False))
assert state == 2, "batch did not reach preview"
assert counts["total"] == EXPECTED, counts
assert rows[0]["merchantMasked"] and "样例商户A" not in rows[0]["merchantMasked"]
assert rows[0]["sourceIdMasked"] and ("SYN-ALI-0001" not in rows[0]["sourceIdMasked"] and "SYN-WX-0001" not in rows[0]["sourceIdMasked"])
print("E2E_OK")
