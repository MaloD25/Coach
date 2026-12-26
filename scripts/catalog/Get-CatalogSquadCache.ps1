param(
    [Parameter(Mandatory = $true)]
    [ValidateRange(1, 2147483647)]
    [int]$ApiTeamId,

    [switch]$Refresh,
    [scriptblock]$WebRequest = { param($Options) Microsoft.PowerShell.Utility\Invoke-WebRequest @Options }
)

$ErrorActionPreference = 'Stop'

$cacheRoot = Join-Path $env:LOCALAPPDATA 'Coach\catalog-cache'
$squadsDir = Join-Path $cacheRoot 'squads'
$cachePath = Join-Path $squadsDir "$ApiTeamId.json"

if (-not $Refresh -and (Test-Path -LiteralPath $cachePath -PathType Leaf)) {
    "Cache reutilise : $cachePath"
    return
}

if ([string]::IsNullOrWhiteSpace($env:API_FOOTBALL_KEY)) {
    throw 'API_FOOTBALL_KEY est absente. Aucun appel API effectue.'
}

$uri = "https://v3.football.api-sports.io/players/squads?team=$ApiTeamId"
$headers = @{ 'x-apisports-key' = $env:API_FOOTBALL_KEY }

try {
    $response = & $WebRequest @{
        Uri = $uri; Headers = $headers; UseBasicParsing = $true; TimeoutSec = 30
    }
    $body = [string]$response.Content
    $payload = ConvertFrom-Json -InputObject $body
} catch {
    throw "Impossible de recuperer un JSON pour le club $ApiTeamId. Cache inchange."
}

$apiErrors = $payload.errors
$noApiErrors = ($apiErrors -is [array] -and $apiErrors.Count -eq 0) -or
    ($apiErrors -is [pscustomobject] -and @($apiErrors.PSObject.Properties).Count -eq 0)

if (-not $noApiErrors) {
    throw "API-Football a renvoye une erreur pour le club $ApiTeamId. Cache inchange."
}

$squads = @($payload.response)
if ($squads.Count -ne 1 -or $squads[0].team.id -ne $ApiTeamId) {
    throw "La reponse ne contient pas l'effectif attendu pour le club $ApiTeamId."
}

$ids = @($squads[0].players | ForEach-Object { [string]$_.id })
if ($ids.Count -eq 0 -or
    @($ids | Where-Object { $_ -notmatch '^[1-9][0-9]*$' }).Count -gt 0 -or
    @($ids | Sort-Object -Unique).Count -ne $ids.Count) {
    throw 'Effectif vide, identifiant invalide ou joueur en double. Cache inchange.'
}

New-Item -ItemType Directory -Path $squadsDir -Force | Out-Null
$tempPath = Join-Path $squadsDir "$ApiTeamId-$([guid]::NewGuid().ToString('N')).tmp"

try {
    [System.IO.File]::WriteAllText($tempPath, $body, [System.Text.UTF8Encoding]::new($false))
    if (Test-Path -LiteralPath $cachePath -PathType Leaf) {
        [System.IO.File]::Replace($tempPath, $cachePath, [System.Management.Automation.Language.NullString]::Value)
    } else {
        [System.IO.File]::Move($tempPath, $cachePath)
    }
} finally {
    if (Test-Path -LiteralPath $tempPath) {
        Remove-Item -LiteralPath $tempPath
    }
}

"Cache enregistre : $cachePath"