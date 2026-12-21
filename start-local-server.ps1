# Local development only: keep the password out of source, command arguments and logs.
$ErrorActionPreference = 'Stop'
$previous = $env:INKFORGE_DB_PWD
Push-Location (Join-Path $PSScriptRoot 'inkforge-server')
try {
    if (-not $previous) {
        $entry = Get-Content -LiteralPath (Join-Path $PSScriptRoot '.env') |
            Where-Object { $_.StartsWith('INKFORGE_DB_PWD=') } | Select-Object -First 1
        if (-not $entry) { throw 'Set INKFORGE_DB_PWD or configure it in the project .env first.' }
        $env:INKFORGE_DB_PWD = $entry.Split('=', 2)[1].Trim().Trim('"').Trim("'")
    }
    # Existing local schema only. Do not initialise or migrate databases here.
    mvn -o -q spring-boot:run '-Dspring-boot.run.arguments=--server.address=127.0.0.1 --spring.flyway.enabled=false'
    if ($LASTEXITCODE) { throw "Backend exited with status $LASTEXITCODE" }
} finally {
    $env:INKFORGE_DB_PWD = $previous
    Pop-Location
}
