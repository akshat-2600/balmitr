param(
    [Parameter(Mandatory)][string]$Destination,
    [Parameter(Mandatory)][string]$ApkSigner,
    [Parameter(Mandatory)][string]$CertificateSha256
)
# Build only. The operator reviews and publishes the release independently.
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
if ($Destination -notmatch '^[A-Za-z]:[\\/]') { throw 'Use an absolute drive path.' }
$output = [IO.Path]::GetFullPath($Destination)
$expected = ($CertificateSha256 -replace '[: ]','').ToLowerInvariant()
if ($expected -notmatch '^[a-f0-9]{64}$' -or !(Test-Path -LiteralPath $ApkSigner -PathType Leaf)) {
    throw 'Supply apksigner.bat and the previously trusted release certificate SHA-256.'
}
if ($output.StartsWith($root + '\', [StringComparison]::OrdinalIgnoreCase) -or (Test-Path -LiteralPath $output)) {
    throw 'Supply a new absolute directory outside the checkout.'
}
Push-Location $root
try {
    $commit = git rev-parse --verify HEAD
    if ($LASTEXITCODE -or $commit -notmatch '^[0-9a-f]{40}$') { throw 'Cannot identify Git revision.' }
    $main = git rev-parse --verify origin/main
    if ($LASTEXITCODE -or $commit -ne $main) { throw 'Fetch and use the reviewed origin/main revision.' }
    $dirty = git status --porcelain
    if ($LASTEXITCODE -or $dirty) { throw 'Use a clean release worktree. Keep existing local edits intact.' }
    $folder = New-Item -ItemType Directory -Path $output
    Set-Location "$root\android"
    & .\gradlew.bat --no-daemon assembleStagingRelease lintStagingRelease testStagingReleaseUnitTest '-PbalmitrStagingHost=balmitr.duckdns.org'
    if ($LASTEXITCODE) { throw 'Android release checks failed.' }
    $source = 'app\build\outputs\apk\staging\release'
    $metadata = Get-Content -Raw -LiteralPath "$source\output-metadata.json" | ConvertFrom-Json
    $item = $metadata.elements[0]
    if ($metadata.applicationId -ne 'org.balmitr.app.staging' -or $metadata.elements.Count -ne 1 -or
        $item.versionName -ne '1.0.0' -or $item.versionCode -ne 2 -or $item.outputFile -ne 'app-staging-release.apk') {
        throw 'Unexpected APK identity or version.'
    }
    $apk = "$source\app-staging-release.apk"
    $verified = & $ApkSigner verify --verbose --print-certs $apk
    if ($LASTEXITCODE -or !($verified -match "^Signer #1 certificate SHA-256 digest: $expected$")) {
        throw 'APK verification or certificate comparison failed.'
    }
    Copy-Item -LiteralPath $apk -Destination "$output\BalMitr-1.0.0.apk"
    Set-Location $root
    $archive = "$output\server-$commit.tar.gz"
    git archive --format=tar.gz "--output=$archive" $commit -- backend deploy ml/balmitr_ml ml/pyproject.toml ml/.dockerignore
    if ($LASTEXITCODE) { throw 'Server archive creation failed.' }
    & "$PSScriptRoot\export.ps1" -Destination "$output\reference"
    Copy-Item -LiteralPath "$root\docs\submission" -Destination "$output\submission" -Recurse
    Copy-Item -LiteralPath "$root\android\README.md" -Destination "$output\submission\android-build.md"
    Copy-Item -LiteralPath "$root\docs\project\week15_validation.md" -Destination "$output\submission\week15-validation.md"
    @("commit=$commit", "server=balmitr.duckdns.org", "apkCertificate=$expected", 'version=1.0.0') |
        Set-Content -Encoding ascii -LiteralPath "$output\release.txt"
    $checksums = Get-ChildItem -LiteralPath $folder.FullName -File -Recurse | Sort-Object FullName | ForEach-Object {
        $relative = $_.FullName.Substring($folder.FullName.Length + 1).Replace('\','/')
        (Get-FileHash -LiteralPath $_.FullName -Algorithm SHA256).Hash.ToLowerInvariant() + '  ' + $relative
    }
    $checksums | Set-Content -Encoding ascii -LiteralPath "$output\SHA256SUMS"
    Write-Output "Review release files in $output before transport."
} finally {
    Pop-Location
}
