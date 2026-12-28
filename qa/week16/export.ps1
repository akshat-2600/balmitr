param([Parameter(Mandatory)][string]$Destination)
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
if ($Destination -notmatch '^[A-Za-z]:[\\/]') { throw 'Use an absolute drive path.' }
$output = [IO.Path]::GetFullPath($Destination)
if ($output.StartsWith($root + '\', [StringComparison]::OrdinalIgnoreCase) -or (Test-Path -LiteralPath $output)) {
    throw 'Supply a new absolute output directory outside the repository.'
}
$folder = New-Item -ItemType Directory -Path $output
Push-Location (Join-Path $root 'backend')
try {
    docker build --build-context growth=../ml -f Dockerfile.growth -t balmitr-submission:1.0.0 .
    if ($LASTEXITCODE) { throw 'Backend build failed.' }
    docker run --rm --network none --mount "type=bind,source=$($folder.FullName),target=/out" balmitr-submission:1.0.0 python manage.py export_submission --settings=config.settings.test --output /out
    if ($LASTEXITCODE) { throw 'Schema or metadata export failed.' }
    Copy-Item -LiteralPath "$root\docs\submission\BalMitr.postman_collection.json" -Destination $output
    Get-ChildItem -LiteralPath $output -File | Get-FileHash -Algorithm SHA256
} finally {
    Pop-Location
}
