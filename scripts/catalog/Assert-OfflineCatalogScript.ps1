param([Parameter(Mandatory)][string]$Path)

# Contrôler le fichier avant toute exécution, y compris dans un processus enfant.
$parseErrors = $null
$ast = [System.Management.Automation.Language.Parser]::ParseFile($Path, [ref]$null, [ref]$parseErrors)
if ($parseErrors) { throw "Script PowerShell invalide : $Path" }
$network = $ast.Find({
    param($Node)
    $Node -is [System.Management.Automation.Language.CommandAst] -and
        ($Node.GetCommandName() -split '\\')[-1] -in @('Invoke-WebRequest', 'Invoke-RestMethod', 'iwr', 'irm', 'curl', 'wget')
}, $true)
if ($network) { throw "Commande réseau interdite dans le traitement hors ligne : $Path" }
