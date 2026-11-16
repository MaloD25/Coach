$ErrorActionPreference = 'Stop'

$cachePath = Join-Path ([System.IO.Path]::GetTempPath()) `
    "coach-squad-test-$([guid]::NewGuid().ToString('N')).json"

try {
    @'
{
  "errors": [],
  "response": [
    {
      "team": { "id": 541, "name": "Real Madrid" },
      "players": [
        { "id": 278 },
        { "id": 653 },
        { "id": 999999999 }
      ]
    }
  ]
}
'@ | Set-Content -LiteralPath $cachePath -Encoding ascii

    $compareScript = Join-Path $PSScriptRoot 'Compare-CatalogSquadCache.ps1'
    $result = & $compareScript -CachePath $cachePath `
        -ApiTeamId 541 -ClubSourceId 'Q8682'

    if ($result.CacheCount -ne 3 -or $result.CoachCount -ne 26 -or
        $result.CommonCount -ne 2) {
        throw 'Attendu : 3 joueurs en cache, 26 dans Coach et 2 en commun.'
    }

    if ($result.CacheOnlyIds.Count -ne 1 -or
        $result.CacheOnlyIds[0] -ne '999999999') {
        throw 'Seul le joueur fictif doit apparaitre uniquement dans le cache.'
    }

    if ($result.CoachOnlyIds.Count -ne 24 -or
        '10009' -notin $result.CoachOnlyIds) {
        throw 'Attendu : 24 joueurs uniquement dans Coach, dont Rodrygo.'
    }
    $previousLocalAppData = $env:LOCALAPPDATA
    $testRoot = Join-Path ([System.IO.Path]::GetTempPath()) `
        "coach-cache-lookup-$([guid]::NewGuid().ToString('N'))"

    try {
        $env:LOCALAPPDATA = $testRoot
        $squadsDir = Join-Path $testRoot 'Coach/catalog-cache/squads'
        $defaultCachePath = Join-Path $squadsDir '541.json'

        New-Item -ItemType Directory -Path $squadsDir -Force | Out-Null
        Copy-Item -LiteralPath $cachePath -Destination $defaultCachePath

        $automatic = & $compareScript -ApiTeamId 541 -ClubSourceId 'Q8682'

        if ($automatic.CacheCount -ne $result.CacheCount -or
            $automatic.CoachCount -ne $result.CoachCount -or
            $automatic.CommonCount -ne $result.CommonCount) {
            throw 'Le chemin automatique doit retrouver le meme effectif.'
        }
        'OK : cache trouve sans -CachePath.'

        Remove-Item -LiteralPath $defaultCachePath
        $missingCacheError = $null

        try {
            & $compareScript -ApiTeamId 541 -ClubSourceId 'Q8682' | Out-Null
        } catch {
            $missingCacheError = $_.Exception.Message
        }

        if ($missingCacheError -notlike 'Cache d*effectif introuvable*541.json*') {
            throw "Erreur de cache absent attendue. Recu : $missingCacheError"
        }
        'OK : cache absent signale clairement.'
    } finally {
        $env:LOCALAPPDATA = $previousLocalAppData
        if (Test-Path -LiteralPath $testRoot) {
            Remove-Item -LiteralPath $testRoot -Recurse
        }
    }
    'OK : le comparateur reconnait les deux types de cles et detecte les ecarts.'
} finally {
    if (Test-Path -LiteralPath $cachePath) {
        Remove-Item -LiteralPath $cachePath
    }
}