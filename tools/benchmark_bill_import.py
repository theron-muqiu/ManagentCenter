"""账单导入性能压测：合成 1000 / 10,000 行，测“用户提交（含上传排队）→ 可用预览”的耗时。

只使用合成数据；不打印令牌与隐私内容。每次运行使用唯一交易单号，避免被来源去重影响。
"""
import json
import ssl
import statistics
import sys
import time
import urllib.error
import urllib.request
import uuid

BASE = sys.argv[1] if len(sys.argv) > 1 else "https://localhost:18443"
ENV = sys.argv[2] if len(sys.argv) > 2 else ".env"
ROUNDS = int(sys.argv[3]) if len(sys.argv) > 3 else 3
SIZES = [1000, 10000]

HEADER = "交易时间,交易分类,交易对方,对方账号,收/支,金额,收/付款方式,交易状态,交易订单号,备注"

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
        with urllib.request.urlopen(request, context=ctx, timeout=120) as response:
            return response.status, json.loads(response.read().decode("utf-8"))
    except urllib.error.HTTPError as failure:
        return failure.code, json.loads(failure.read().decode("utf-8"))


def login():
    status, payload = call("/api/auth/login", "POST",
                           json.dumps({"username": values["BOOTSTRAP_USERNAME"],
                                       "password": values["BOOTSTRAP_PASSWORD"]}).encode(),
                           {"Content-Type": "application/json"})
    assert status == 200 and payload["code"] == 0, "登录失败"
    return {"Authorization": "Bearer " + payload["data"]["token"]}


def build_csv(rows, tag):
    lines = [HEADER]
    for index in range(rows):
        day = index % 28 + 1
        minutes = index % 60
        lines.append(f"2024-03-{day:02d} 0{index % 10}:{minutes:02d}:00,商户消费,合成商户{index % 500},"
                     f"acc***,支出,{(index % 900) + 1}.00,余额,交易成功,SYN-BENCH-{tag}-{index},合成备注")
    return ("\n".join(lines) + "\n").encode("gb18030")


def upload(auth, payload):
    boundary = "----bench" + uuid.uuid4().hex
    parts = [
        b"--" + boundary.encode(),
        b'Content-Disposition: form-data; name="platform"', b"", b"2",
        b"--" + boundary.encode(),
        b'Content-Disposition: form-data; name="requestId"', b"", ("bench-" + uuid.uuid4().hex[:12]).encode(),
        b"--" + boundary.encode(),
        b'Content-Disposition: form-data; name="file"; filename="bench.csv"',
        b"Content-Type: text/csv", b"", payload,
        b"--" + boundary.encode() + b"--", b"", b"",
    ]
    started = time.monotonic()
    status, accepted = call("/api/finance/imports/batches", "POST", b"\r\n".join(parts),
                            {**auth, "Content-Type": "multipart/form-data; boundary=" + boundary})
    if status != 202 or accepted["code"] != 0:
        return None, time.monotonic() - started, accepted
    batch_id = accepted["data"]["batchId"]
    state = accepted["data"]["state"]
    for _ in range(1200):
        if state not in (0, 1):
            break
        time.sleep(0.25)
        _, batch = call("/api/finance/imports/batches/" + batch_id, headers=auth)
        state = batch["data"]["state"]
    return state, time.monotonic() - started, {"batchId": batch_id, "state": state}


def main():
    auth = login()
    report = {"sizes": {}, "base": BASE, "rounds": ROUNDS}
    for rows in SIZES:
        timings = []
        rejected = 0
        for round_index in range(ROUNDS):
            tag = uuid.uuid4().hex[:8]
            payload = build_csv(rows, tag)
            state, elapsed, info = upload(auth, payload)
            if state is None:
                rejected += 1
                continue
            assert state == 2, f"{rows} 行解析未成功：{info}"
            timings.append(round(elapsed, 3))
            print(json.dumps({"rows": rows, "round": round_index + 1, "seconds": round(elapsed, 3)}),
                  file=sys.stderr)
        if timings:
            report["sizes"][str(rows)] = {
                "rounds": timings,
                "median": round(statistics.median(timings), 3),
                "max": max(timings),
            }
        else:
            report["sizes"][str(rows)] = {"rejected": rejected}

    # 超限整批拒绝：10,001 行必须被拒绝，而不是截断可用。
    over = build_csv(10001, uuid.uuid4().hex[:8])
    state, elapsed, info = upload(auth, over)
    report["overLimit"] = {"state": state, "code": info.get("code"), "seconds": round(elapsed, 3)}
    print(json.dumps({"BENCHMARK": report}, ensure_ascii=False))


main()
