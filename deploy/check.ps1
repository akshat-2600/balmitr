# Local config validation only. No services started, secrets printed or real credentials needed.
$ErrorActionPreference = 'Stop'
$settings = @{
    STAGE_HOST = 'stage.example.org'
    FIREBASE_PROJECT_ID = 'balmitr-test'
    FIREBASE_CREDENTIALS_PATH = (Join-Path $PSScriptRoot 'README.md')
    RELEASE_TAG = 'local-check'
    DJANGO_SECRET_KEY = 'abcdef012345' * 6
    BALMITR_JWT_KEY = '987654fedcba' * 6
    ROOT_PASSWORD = '1' * 64
    APP_PASSWORD = '2' * 64
    DDL_PASSWORD = '3' * 64
    BACKUP_PASSWORD = '4' * 64
}
$initial = @{}
try {
    foreach ($key in $settings.Keys) {
        $initial[$key] = [Environment]::GetEnvironmentVariable($key, 'Process')
        [Environment]::SetEnvironmentVariable($key, $settings[$key], 'Process')
    }
    docker compose -f (Join-Path $PSScriptRoot 'compose.yaml') --profile ops config -q
    if ($LASTEXITCODE -ne 0) { throw 'Compose validation failed' }
    $baseFile = Join-Path $PSScriptRoot 'compose.yaml'
    $smallFile = Join-Path $PSScriptRoot 'compose.small.yaml'
    $config = docker compose -f $baseFile -f $smallFile --profile ops config --format json
    if ($LASTEXITCODE -ne 0) { throw 'Small staging Compose validation failed' }
    $services = ($config | ConvertFrom-Json).services
    if (($services.web.command -join ' ') -notmatch ' --workers 1 ' -or
        $services.db.command -notcontains '--innodb-buffer-pool-size=64M' -or
        $services.web.ports[0].host_ip -ne '127.0.0.1' -or
        $services.db.ports -or !$services.reports -or !$services.migrate) {
        throw 'Small staging worker, database or network settings differ from the intended configuration'
    }
    Write-Output 'Small staging Compose configuration checked.'
    docker run --rm --network none -e DJANGO_SECRET_KEY -e BALMITR_JWT_KEY -e DJANGO_ALLOWED_HOSTS=stage.example.org -e MYSQL_DATABASE=unused -e MYSQL_USER=unused -e MYSQL_PASSWORD=unused -e BALMITR_DATA_MODE=synthetic -e GROWTH_ASSESSMENT_ENABLED=true balmitr-week14-check python manage.py check --deploy --settings=config.settings.staging
    if ($LASTEXITCODE -ne 0) { throw 'Staging settings check failed' }
} finally {
    foreach ($key in $initial.Keys) {
        [Environment]::SetEnvironmentVariable($key, $initial[$key], 'Process')
    }
}
