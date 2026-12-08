"""清列演练（T080/T081）：在专用 rbac_test_* 库上验证“门禁不满足必须失败、满足后才清列”。

只使用合成数据；不打印凭据。演练完删除演练库。
"""
import subprocess
import sys
import uuid

SCHEMA = 'rbac_test_clear_' + uuid.uuid4().hex[:12]
SCRIPT = 'backend/src/main/resources/db/manual/V19__privacy_clear_plaintext.sql'


def sql(statement, check=True):
    result = subprocess.run(
        ['docker', 'compose', 'exec', '-T', 'mysql', 'sh', '-c',
         'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql -uroot -N -B'],
        input=statement.encode(), check=False, capture_output=True)
    if check and result.returncode != 0:
        raise SystemExit('SQL 执行失败: ' + result.stderr.decode('utf-8', 'replace')[:400])
    return result


def values():
    out = {}
    with open('.env', encoding='utf-8') as handle:
        for line in handle:
            if '=' in line and not line.lstrip().startswith('#'):
                key, value = line.strip().split('=', 1)
                out[key] = value.strip('"').strip("'")
    return out


envs = values()
user = envs['MYSQL_USER']

print('创建演练库', SCHEMA, flush=True)
sql(f"CREATE DATABASE `{SCHEMA}`; GRANT ALL ON `{SCHEMA}`.* TO '{user}'@'%';")

# 用应用自身的迁移建到最新（V18），保证演练的是真实表结构。
import os
base = os.environ.copy()
base.update(JAVA_HOME='/usr/lib/jvm/java-21-openjdk-amd64', DB_USERNAME=user,
            DB_PASSWORD=envs['MYSQL_PASSWORD'],
            DB_URL=f"jdbc:mysql://127.0.0.1:{envs.get('MYSQL_PORT', '13316')}/{SCHEMA}?serverTimezone=UTC")
subprocess.run(['mvn', '-q', '-Dtest=ImportSchemaIntegrationTest', 'test'], cwd='backend', env=base,
               check=True)
# 迁移只跑到测试所需范围不够：直接再跑一次完整迁移（应用启动等价）。
subprocess.run(['mvn', '-q', '-Dtest=PrivacyMigrationGateTest', 'test'], cwd='backend', env=base, check=True)

with open(SCRIPT, encoding='utf-8') as handle:
    clear_sql = handle.read()


def run_clear():
    # 脚本里有 DELIMITER，mysql 客户端能识别；直接整份喂进去。
    return sql(f"USE `{SCHEMA}`;\n" + clear_sql, check=False)


def columns(table):
    rows = sql(f"SELECT COLUMN_NAME FROM information_schema.columns WHERE table_schema='{SCHEMA}' "
               f"AND table_name='{table}';").stdout.decode()
    return {line.strip() for line in rows.splitlines() if line.strip()}


def seed():
    sql(f"""USE `{SCHEMA}`;
INSERT INTO sys_user(id,username,display_name,password_hash,phone_cipher,email,created_at,updated_at)
VALUES (900001,'rehearsal','演练','test-only','x',NULL,NOW(3),NOW(3));
INSERT INTO finance_book(id,owner_user_id,name,created_at,updated_at)
VALUES (900001,900001,'演练账本',NOW(3),NOW(3));
INSERT INTO finance_account(id,book_id,name,account_type,opening_balance,opening_balance_at,remark_cipher,
                            created_at,updated_at)
VALUES (900001,900001,'现金',0,0.00,'2023-01-01','x',NOW(3),NOW(3));
INSERT INTO finance_transaction(id,book_id,transaction_no,transaction_type,amount,occurred_at,request_id,
                                merchant_cipher,remark_cipher,created_at,updated_at)
VALUES (900001,900001,'T-REH-1',1,9.00,'2024-01-01','rehearsal-req','x','x',NOW(3),NOW(3));
""", check=True)


def set_gate(state, expected, verified):
    sql(f"USE `{SCHEMA}`; UPDATE privacy_migration_gate SET state={state},expected_rows={expected},"
        f"verified_rows={verified} WHERE id=1;", check=True)


results = {}
seed()

# 场景 1：gate 未推进 → 必须失败且列仍在。
set_gate(1, 1, 1)
first = run_clear()
results['gate_not_ready'] = {
    'failed': first.returncode != 0,
    'message_matched': '未推进到阶段 4' in first.stderr.decode('utf-8', 'replace'),
    'merchant_still_there': 'merchant' in columns('finance_transaction'),
}
assert results['gate_not_ready']['failed'], 'gate 未就绪时脚本竟然成功'
assert results['gate_not_ready']['message_matched'], '失败原因不是门禁未就绪'
assert results['gate_not_ready']['merchant_still_there'], '失败时列被删除了'

# 场景 2：gate=4 但行数不一致 → 必须失败。
set_gate(4, 2, 1)
second = run_clear()
results['row_mismatch'] = {
    'failed': second.returncode != 0,
    'message_matched': '行数不一致' in second.stderr.decode('utf-8', 'replace'),
    'merchant_still_there': 'merchant' in columns('finance_transaction'),
}
assert results['row_mismatch']['failed'], '行数不一致时脚本竟然成功'
assert results['row_mismatch']['message_matched'], '失败原因不是行数不一致'

# 场景 3：仍有待回填明文 → 必须失败。
set_gate(4, 1, 1)
# 造出真正的“待回填行”：有明文、无密文。
sql(f"USE `{SCHEMA}`; UPDATE sys_user SET phone='13800138000', phone_cipher=NULL WHERE id=900001;", check=True)
third = run_clear()
results['pending_plaintext'] = {
    'failed': third.returncode != 0,
    'message_matched': '仍存在待回填明文' in third.stderr.decode('utf-8', 'replace'),
    'merchant_still_there': 'merchant' in columns('finance_transaction'),
}
assert results['pending_plaintext']['failed'], '存在待回填明文时脚本竟然成功'
assert results['pending_plaintext']['message_matched'], '失败原因不是仍有待回填明文'

# 场景 4：全部满足 → 清列成功且留审计。
sql(f"USE `{SCHEMA}`; UPDATE sys_user SET phone=NULL, phone_cipher='x' WHERE id=900001;", check=True)
fourth = run_clear()
finance_columns = columns('finance_transaction')
user_columns = columns('sys_user')
account_columns = columns('finance_account')
audit = sql(f"USE `{SCHEMA}`; SELECT COUNT(*) FROM sys_operation_log "
            f"WHERE feature='清除隐私明文列';").stdout.decode().strip()
results['clean'] = {
    'succeeded': fourth.returncode == 0,
    'merchant_dropped': 'merchant' not in finance_columns and 'remark' not in finance_columns,
    'phone_dropped': 'phone' not in user_columns and 'email' not in user_columns,
    'account_remark_dropped': 'remark' not in account_columns,
    'audit_rows': audit,
}
assert results['clean']['succeeded'], fourth.stderr.decode('utf-8', 'replace')[:400]
assert results['clean']['merchant_dropped'] and results['clean']['phone_dropped']
assert results['clean']['account_remark_dropped']
assert audit == '1', audit

sql(f"DROP DATABASE `{SCHEMA}`;", check=False)
print({'CLEAR_REHEARSAL_OK': results}, flush=True)
