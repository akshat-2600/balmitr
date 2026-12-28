# Run from PowerShell with Docker Desktop running. No staging credentials needed.
$ErrorActionPreference = 'Stop'
function Invoke-BalMitrCheck {
    & docker.exe @args
    if ($LASTEXITCODE -ne 0) { throw "Week 15 Docker check failed ($LASTEXITCODE)." }
}

Push-Location (Join-Path $PSScriptRoot '..\..\backend')
try {
    Invoke-BalMitrCheck build --build-context growth=../ml -f Dockerfile.growth -t balmitr-week15-check .
    Invoke-BalMitrCheck build -t balmitr-week15-tests ../qa/week15
    $checks = @(
        'ruff check .',
        'python manage.py check',
        'python manage.py makemigrations --check --dry-run',
        'python -m coverage run --source=accounts,centres,children,foods --omit="*/migrations/*" manage.py test',
        'python -m coverage report --show-missing --precision=2 --fail-under=70'
    )
    Invoke-BalMitrCheck run --rm --network none balmitr-week15-tests sh -ec ($checks -join ' && ')
} finally {
    Pop-Location
}
