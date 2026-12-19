$ErrorActionPreference = "Stop"

$envPath = Join-Path $PSScriptRoot ".env"
if (-not (Test-Path -LiteralPath $envPath)) {
    throw "Missing backend/.env. Copy backend/.env.example to backend/.env and add your GitHub OAuth credentials."
}

Get-Content -LiteralPath $envPath | ForEach-Object {
    $line = $_.Trim()
    if ($line -and -not $line.StartsWith("#") -and $line -match '^([^=]+)=(.*)$') {
        $name = $Matches[1].Trim()
        $value = $Matches[2].Trim().Trim('"').Trim("'")
        [Environment]::SetEnvironmentVariable($name, $value, "Process")
    }
}

if ([string]::IsNullOrWhiteSpace($env:GITHUB_CLIENT_ID) -or $env:GITHUB_CLIENT_ID.StartsWith("replace-")) {
    throw "Set GITHUB_CLIENT_ID in backend/.env to the client ID from your GitHub OAuth App."
}
if ([string]::IsNullOrWhiteSpace($env:GITHUB_CLIENT_SECRET) -or $env:GITHUB_CLIENT_SECRET.StartsWith("replace-")) {
    throw "Set GITHUB_CLIENT_SECRET in backend/.env to the client secret from your GitHub OAuth App."
}

if ([string]::IsNullOrWhiteSpace($env:SPRING_PROFILES_ACTIVE)) {
    $env:SPRING_PROFILES_ACTIVE = "github-auth"
}
if ([string]::IsNullOrWhiteSpace($env:FRONTEND_URL)) {
    $env:FRONTEND_URL = "http://localhost:3000"
}

Push-Location $PSScriptRoot
try {
    & .\mvnw.cmd spring-boot:run
    if ($LASTEXITCODE -ne 0) {
        throw "Backend stopped with exit code $LASTEXITCODE."
    }
}
finally {
    Pop-Location
}
