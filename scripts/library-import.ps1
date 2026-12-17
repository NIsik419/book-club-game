# 정보나루 데이터를 받아 DB 에 넣는다 (한국 PC 에서, 주 1회). 설명: docs/deploy.md "정보나루 데이터 채우기"
# 접속 정보와 키는 backend\.env.import 에서 읽는다 (git 에 안 올라감). 값은 출력하지 않는다.
$backend = Join-Path (Split-Path -Parent $PSScriptRoot) 'backend'
$envFile = Join-Path $backend '.env.import'
if (-not (Test-Path $envFile)) {
    Write-Host "backend\.env.import 가 없어요. docs\deploy.md 를 보고 만들어 주세요."
    exit 2
}

$required = 'DB_URL', 'DB_USERNAME', 'DB_PASSWORD', 'LIBRARY_API_KEY'
$values = @{}
foreach ($line in Get-Content $envFile -Encoding UTF8) {
    if ($line -match '^\s*([A-Z_][A-Z0-9_]*)\s*=(.*)$') {
        $name = $Matches[1]
        $value = $Matches[2].Trim()
        if ($value -match '^"(.*)"$' -or $value -match "^'(.*)'$") { $value = $Matches[1] }
        if ($required -contains $name) { $values[$name] = $value }
    }
}
$missing = @($required | Where-Object { -not $values[$_] })
if ($missing.Count -gt 0) {
    Write-Host ("backend\.env.import 에 값이 없어요: " + ($missing -join ', '))
    exit 2
}
foreach ($name in $required) { Set-Item -Path "Env:$name" -Value $values[$name] }

# 스케줄러로 돌면 화면이 없어서 마지막 실행 출력을 파일로도 남긴다
New-Item -ItemType Directory -Force (Join-Path $backend 'build') | Out-Null
$log = Join-Path $backend 'build\library-import.log'
Set-Location $backend
& .\gradlew.bat bootRun '--args=--library.import=true' | Tee-Object -FilePath $log
exit $LASTEXITCODE
