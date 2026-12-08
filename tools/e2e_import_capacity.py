"""容量边界联调：经 HTTPS 代理上传 20,971,520 与 20,971,521 字节合成文件。

只验证大小门禁，不涉及真实账单；文件内容为合成占位字节。
"""
import json
import os
import ssl
import sys
import urllib.error
import urllib.request
import uuid

BASE = "https://localhost:18443"
ENV = ".env"
LIMIT = 20_971_520
ctx = ssl.create_default_context()
ctx.check_hostname = False
ctx.verify_mode = ssl.CERT_NONE

values = {}
for line in open(ENV, encoding="utf-8"):
    line = line.strip()
    if line and not line.startswith("#") and "=" in line:
        key, value = line.split("=", 1)
        values[key] = value.strip('"\'')


def call(path, method="GET", body=None, headers=None):
    request = urllib.request.Request(BASE + path, data=body, method=method)
    for key, value in (headers or {}).items():
        request.add_header(key, value)
    try:
        with urllib.request.urlopen(request, context=ctx, timeout=120) as response:
            return response.status, json.loads(response.read().decode("utf-8"))
    except urllib.error.HTTPError as failure:
        raw = failure.read().decode("utf-8", "replace")
        try:
            return failure.code, json.loads(raw)
        except json.JSONDecodeError:
            return failure.code, {"raw": raw[:200]}


status, login = call("/api/auth/login", "POST",
                     json.dumps({"username": values["BOOTSTRAP_USERNAME"],
                                 "password": values["BOOTSTRAP_PASSWORD"]}).encode(),
                     {"Content-Type": "application/json"})
assert status == 200 and login["code"] == 0, login
auth = {"Authorization": "Bearer " + login["data"]["token"]}


def upload(size):
    boundary = "----cap" + uuid.uuid4().hex
    payload = b"x" * size
    parts = [b"--" + boundary.encode(),
             b'Content-Disposition: form-data; name="platform"', b"", b"2",
             b"--" + boundary.encode(),
             b'Content-Disposition: form-data; name="requestId"', b"", ("cap-" + uuid.uuid4().hex[:10]).encode(),
             b"--" + boundary.encode(),
             b'Content-Disposition: form-data; name="file"; filename="synthetic.csv"',
             b"Content-Type: text/csv", b"", payload,
             b"--" + boundary.encode() + b"--", b""]
    body = b"\r\n".join(parts)
    headers = {"Authorization": auth["Authorization"],
               "Content-Type": "multipart/form-data; boundary=" + boundary}
    return call("/api/finance/imports/batches", "POST", body, headers)


status, at_limit = upload(LIMIT)
status_over, over_limit = upload(LIMIT + 1)
print(json.dumps({
    "at_limit": {"http": status, "code": at_limit.get("code")},
    "over_limit": {"http": status_over, "code": over_limit.get("code")},
}, ensure_ascii=False))
# 恰好上限：通过大小门禁（内容不是合法账单，故应为格式类错误而非41320/413）
assert status in (202, 400) and at_limit.get("code") != 41320, at_limit
# 超一字节：必须被大小门禁拒绝，且不产生批次
assert status_over == 413 and over_limit.get("code") == 41320, over_limit
print("CAPACITY_OK")
