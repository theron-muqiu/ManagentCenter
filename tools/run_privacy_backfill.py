"""执行隐私回填维护入口（仅超管），验证明文清零与密文可解密。"""
import json
import ssl
import subprocess
import urllib.error
import urllib.request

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
assert status == 200, login
auth = {"Authorization": "Bearer " + login["data"]["token"], "Content-Type": "application/json"}

status, dry = call("/api/finance/transactions/maintenance/privacy-backfill", "POST",
                   json.dumps({"dryRun": True}).encode(), auth)
assert status == 200 and dry["code"] == 0, dry
print("dry-run:", json.dumps(dry["data"]))

status, applied = call("/api/finance/transactions/maintenance/privacy-backfill", "POST",
                       json.dumps({"dryRun": False}).encode(), auth)
assert status == 200 and applied["code"] == 0, applied
assert applied["data"]["remainingAfter"] == 0, applied["data"]
assert applied["data"]["decryptable"] is True, applied["data"]

# 幂等：再次执行不应迁移任何行。
status, again = call("/api/finance/transactions/maintenance/privacy-backfill", "POST",
                     json.dumps({"dryRun": False}).encode(), auth)
assert status == 200 and again["data"]["migrated"] == 0, again["data"]

subprocess.run(["python3", "tools/check_privacy_columns.py"], check=False)
print("BACKFILL_OK", json.dumps({"migrated": applied["data"]["migrated"],
                                "remainingAfter": applied["data"]["remainingAfter"]}))
