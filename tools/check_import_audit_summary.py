"""校验导入审计是否记录条目数（summary），且不含隐私值。"""
import subprocess
import sys

script = (
    'mysql -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DATABASE" -N <<\'SQL\'\n'
    "SELECT operation_type, JSON_EXTRACT(summary, '$.itemCount'), summary\n"
    "FROM sys_operation_log WHERE module='finance-import' ORDER BY id DESC LIMIT 6;\n"
    "SQL\n"
)
result = subprocess.run(["docker", "compose", "exec", "-T", "mysql", "sh", "-c", script],
                        cwd="/mnt/d/workspace/local/ManagetnmentControl", capture_output=True, text=True)
if result.returncode != 0:
    sys.exit("query failed: " + result.stderr[-300:])
rows = [line for line in result.stdout.splitlines() if line.strip()]
print("rows:", len(rows))
for row in rows:
    print(row)
