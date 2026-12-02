param(
    [Parameter(Mandatory = $true)][string]$ClientJson,
    [ValidateSet('Local', 'Kubernetes')][string]$Target = 'Local',
    [switch]$Restart
)
$ErrorActionPreference = 'Stop'
$clientConfig = (Get-Content -LiteralPath $ClientJson -Raw | ConvertFrom-Json).web
$callback = 'https://api-ko-sync.io.vn/koc/api/v1/social-accounts/oauth/callback'
if (-not $clientConfig.client_id -or -not $clientConfig.client_secret -or $clientConfig.redirect_uris -notcontains $callback) {
    throw 'Expected a Google Web client with the registered KOCSync callback.'
}
if ($Target -eq 'Local') {
    $localPath = Join-Path (Split-Path $PSScriptRoot -Parent) 'application-local.properties'
    $existing = if (Test-Path -LiteralPath $localPath) {
        @(Get-Content -LiteralPath $localPath | Where-Object { $_ -notmatch '^social\.oauth\.youtube\.' })
    } else { @() }
    $lines = $existing + @(
        "social.oauth.youtube.client-id=$($clientConfig.client_id)",
        "social.oauth.youtube.client-secret=$($clientConfig.client_secret)",
        "social.oauth.youtube.redirect-uri=$callback"
    )
    [System.IO.File]::WriteAllLines($localPath, [string[]]$lines, (New-Object System.Text.UTF8Encoding $false))
    Write-Output 'YouTube credentials imported into ignored application-local.properties. Start with the local Spring profile.'
} else {
    $context = & kubectl config current-context 2>$null
    if ($LASTEXITCODE -ne 0 -or -not $context) { throw 'No Kubernetes context is configured. No Secret was changed.' }
    $patch = @{ stringData = @{
        YOUTUBE_CLIENT_ID = $clientConfig.client_id
        YOUTUBE_CLIENT_SECRET = $clientConfig.client_secret
        YOUTUBE_REDIRECT_URI = $callback
    }} | ConvertTo-Json -Compress
    # Pass sensitive data through stdin; preserve all other existing Secret keys.
    $result = $patch | & kubectl -n dev-koc-service patch secret koc-secrets --type merge --patch-file=- -o name 2>$null
    if ($LASTEXITCODE -ne 0) { throw 'Unable to patch koc-secrets. Check cluster access; credential values were not printed.' }
    Write-Output 'YouTube keys updated in dev-koc-service/koc-secrets.'
    if ($Restart) {
        & kubectl -n dev-koc-service rollout restart deployment/koc-service
        if ($LASTEXITCODE -ne 0) { throw 'Secret updated, but restart failed.' }
        & kubectl -n dev-koc-service rollout status deployment/koc-service --timeout=120s
        if ($LASTEXITCODE -ne 0) { throw 'Rollout has not completed.' }
    }
}
