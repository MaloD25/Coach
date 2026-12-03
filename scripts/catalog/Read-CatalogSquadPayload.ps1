function Read-CatalogSquadPayload([string]$Root, [int]$TeamId, [int]$Season) {
    if ($Season) {
        $path = Join-Path $Root "v1-players-squads-team=$TeamId-reference=$Season.json"
        $envelope = Get-Content -LiteralPath $path -Raw -Encoding UTF8 | ConvertFrom-Json
        if ($envelope.request -cne "players/squads?team=$TeamId" -or !$envelope.payload) {
            throw "Cache d'effectif invalide pour le club $TeamId et la saison $Season."
        }
        return $envelope.payload
    }
    $seasonFile = Get-ChildItem -LiteralPath $Root -File -Filter "v1-players-squads-team=$TeamId-reference=????.json" -ErrorAction SilentlyContinue |
        Sort-Object Name -Descending | Select-Object -First 1
    $path = if ($seasonFile) { $seasonFile.FullName } else { Join-Path $Root "v1-players-squads-team=$TeamId.json" }
    if (Test-Path -LiteralPath $path -PathType Leaf) {
        $envelope = Get-Content -LiteralPath $path -Raw -Encoding UTF8 | ConvertFrom-Json
        if ($envelope.request -cne "players/squads?team=$TeamId" -or !$envelope.payload) {
            throw "Cache d'effectif invalide pour le club $TeamId."
        }
        return $envelope.payload
    }
    $legacy = Join-Path $Root "squads/$TeamId.json"
    if (Test-Path -LiteralPath $legacy -PathType Leaf) {
        return Get-Content -LiteralPath $legacy -Raw -Encoding UTF8 | ConvertFrom-Json
    }
}
