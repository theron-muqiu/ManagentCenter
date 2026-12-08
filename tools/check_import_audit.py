"""校验导入操作已写入审计表（仅统计，不输出隐私字段）。"""
import subprocess
import sys

# 用 heredoc 传递 SQL，避免多层引号转义。
script = (
    'mysql -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DATABASE" -N <<\'SQL\'\n'
    "SELECT module, feature, operation_type, target_type, result\n"
    "FROM sys_operation_log WHERE module='finance-import' ORDER BY id DESC LIMIT 8;\n"
    "SQL\n"
)
result = subprocess.run(["docker", "compose", "exec", "-T", "mysql", "sh", "-c", script],
                        cwd="/mnt/d/workspace/local/ManagetnmentControl", capture_output=True, text=True)
if result.returncode != 0:
    sys.exit("query failed: " + result.stderr[-300:])
rows = [line for line in result.stdout.splitlines() if line.strip()]
print("finance-import audit rows:", len(rows))
for row in rows:
    print(row)
