"""检查开发库中商户/备注的明密文分布（只读，不打印任何隐私值）。"""
import subprocess

values = {}
with open('.env', encoding='utf-8') as handle:
    for line in handle:
        line = line.strip()
        if line and not line.startswith('#') and '=' in line:
            key, value = line.split('=', 1)
            values[key] = value.strip('"').strip("'")

database = values['MYSQL_DATABASE']
statements = (
    "SELECT CONCAT('plaintext_rows=', COUNT(*)) FROM finance_transaction "
    "WHERE merchant IS NOT NULL OR remark IS NOT NULL; "
    "SELECT CONCAT('cipher_rows=', COUNT(*)) FROM finance_transaction "
    "WHERE merchant_cipher IS NOT NULL OR remark_cipher IS NOT NULL; "
    "SELECT CONCAT('id=', id, ' cipher=', merchant_cipher IS NOT NULL, ' plaintext=', merchant IS NOT NULL) "
    "FROM finance_transaction ORDER BY id DESC LIMIT 3; "
    "SELECT CONCAT('user_plaintext=', COUNT(*)) FROM sys_user WHERE phone IS NOT NULL OR email IS NOT NULL; "
    "SELECT CONCAT('user_cipher=', COUNT(*)) FROM sys_user WHERE phone_cipher IS NOT NULL OR email_cipher IS NOT NULL; "
    "SELECT CONCAT('account_name_plaintext=', COUNT(*)) FROM finance_account WHERE name IS NOT NULL AND name_cipher IS NULL; "
    "SELECT CONCAT('account_name_cipher=', COUNT(*)) FROM finance_account WHERE name_cipher IS NOT NULL;"
)
subprocess.run(['docker', 'compose', 'exec', '-T', 'mysql', 'sh', '-c',
                'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql -uroot -N -e "%s" %s'
                % (statements, database)], check=False)
