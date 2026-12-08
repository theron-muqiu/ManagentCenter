"""Run targeted tests against newly created, isolated rbac_test_* MySQL schemas.

Two schemas are created because one test class verifies migration behaviour from an
older version: it must start from a schema where the later migrations were never
applied. Other integration tests need a fully migrated schema. Credentials are kept
in memory only and never printed.
"""
import os
import subprocess
import uuid

legacy_schema = 'rbac_test_import_' + uuid.uuid4().hex[:12]
current_schema = 'rbac_test_import_' + uuid.uuid4().hex[:12]


def sql(statement):
    subprocess.run(['docker', 'compose', 'exec', '-T', 'mysql', 'sh', '-c',
                    'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql -uroot'],
                   input=statement.encode(), check=True, stdout=subprocess.DEVNULL)


values = {}
with open('.env', encoding='utf-8') as handle:
    for line in handle:
        if '=' in line and not line.lstrip().startswith('#'):
            key, value = line.strip().split('=', 1)
            values[key] = value.strip('"').strip("'")
user = values['MYSQL_USER']
if not user.replace('_', '').isalnum():
    raise ValueError('Unexpected local database username')
sql(f"CREATE DATABASE `{legacy_schema}`; GRANT ALL ON `{legacy_schema}`.* TO '{user}'@'%';"
    f"CREATE DATABASE `{current_schema}`; GRANT ALL ON `{current_schema}`.* TO '{user}'@'%';")

base_env = os.environ.copy()
base_env.update(JAVA_HOME='/usr/lib/jvm/java-21-openjdk-amd64',
                DB_USERNAME=user, DB_PASSWORD=values['MYSQL_PASSWORD'])
port = values.get('MYSQL_PORT', '13316')

RUNS = [
    ('ImportPostingDatabaseTest', legacy_schema),
    ('ImportPreviewIntegrationTest,ImportRecoveryIntegrationTest,'
     'ImportPostingIntegrationTest,ImportPostingConsistencyTest,ImportDedupConcurrencyTest,'
     'ImportSourceTombstoneTest,ImportDirectionConstraintTest,PrivacyBackfillIntegrationTest,PrivacyMigrationGateTest,ImportSchemaIntegrationTest,ImportCleanupIntegrationTest,ImportConcurrencyIntegrationTest,FinancePostingIntegrationTest,FinancePostingConcurrencyTest,PrivacyBoundaryIntegrationTest,PrivacyGateAdvanceTest,FinanceLockOrderTest,UserContactMaskingTest,RecycleBinRegistryIntegrationTest,FingerprintRotationTest', current_schema),
]

exit_code = 0
try:
    for tests, schema in RUNS:
        env = base_env.copy()
        env['DB_URL'] = f"jdbc:mysql://127.0.0.1:{port}/{schema}?serverTimezone=UTC"
        result = subprocess.run(['mvn', '-q', f'-Dtest={tests}', 'test'], cwd='backend', env=env)
        print(f'{tests.split(",")[0]} exit:', result.returncode, flush=True)
        if result.returncode != 0:
            exit_code = result.returncode
finally:
    # Keep schemas for failure inspection; test-only names are safe to report.
    print('Synthetic migration-test schema:', legacy_schema, flush=True)
    print('Synthetic integration schema:', current_schema, flush=True)
raise SystemExit(exit_code)
