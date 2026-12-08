"""端到端脚本共用的核对辅助：疑似重复条目在确认前必须先显式核对。"""
import json


def review_if_needed(call, auth, batch_id, row):
    """返回可用于确认的版本；有候选令牌时先核对并返回新版本。"""
    token = row.get("candidateToken")
    if not token:
        return row["version"]
    status, reviewed = call(f"/api/finance/imports/batches/{batch_id}/items/{row['id']}/review", "POST",
                            json.dumps({"version": row["version"], "candidateToken": token}).encode(), auth)
    assert status == 200 and reviewed["code"] == 0, reviewed
    return reviewed["data"]["version"]


def review_items(call, auth, batch_id, items):
    """按当前条目状态逐条核对，返回可用于确认的 items。"""
    status, page = call(f"/api/finance/imports/batches/{batch_id}/items?page=1&size=100", headers=auth)
    assert status == 200, page
    by_id = {row["id"]: row for row in page["data"]["items"]}
    prepared = []
    for item in items:
        row = by_id.get(item["itemId"])
        version = item["version"] if row is None else review_if_needed(call, auth, batch_id, row)
        prepared.append({"itemId": item["itemId"], "version": version})
    return prepared
