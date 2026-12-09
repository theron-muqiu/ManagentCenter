#!/usr/bin/env pwsh
# 校验公共枚举/异常清单与生成产物一致；规则见 tools/contracts/catalog/
$ErrorActionPreference = 'Stop'
$repoRoot = Split-Path -Parent $PSScriptRoot
$python = if ($env:DSH_PYTHON) { $env:DSH_PYTHON } else { 'python' }
Push-Location $repoRoot
try {
    & $python tools/generate_contracts.py --check
    if ($LASTEXITCODE -ne 0) {
        [Console]::Error.WriteLine('FAIL: contracts catalog and generated outputs differ; run tools/generate_contracts.py')
        exit 1
    }
    Write-Output 'OK: contracts catalog and generated outputs are in sync'
}
finally {
    Pop-Location
}
