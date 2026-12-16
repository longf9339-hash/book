# Run once in PowerShell with JDK 17 and GitHub CLI installed.
# A new private signing key cannot match old randomly generated debug APKs.
$ErrorActionPreference = "Stop"
$repo = "longf9339-hash/book"
$dir = Join-Path $env:LOCALAPPDATA "LeafBooks\Signing"
$store = Join-Path $dir "leafbooks.p12"
$pwFile = Join-Path $dir "password.txt"
if (!(Get-Command gh -ErrorAction SilentlyContinue)) { throw "Install GitHub CLI (gh) first." }
if (!(Get-Command keytool -ErrorAction SilentlyContinue)) { throw "Install JDK 17 and add keytool to PATH." }
gh auth status
if ($LASTEXITCODE -ne 0) { throw "Run gh auth login first." }
$existing = gh secret list -R $repo --json name --jq '.[].name'
if ($LASTEXITCODE -ne 0) { throw "Cannot inspect repository secrets." }
if ($existing -contains "LEAFBOOKS_KEYSTORE_BASE64") { throw "Signing secret already exists. Do not replace an existing key." }
New-Item -ItemType Directory -Force -Path $dir | Out-Null
if ((Test-Path $store) -ne (Test-Path $pwFile)) { throw "Incomplete local key backup; restore the missing file." }
if (!(Test-Path $store)) {
    $bytes = New-Object byte[] 32
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    $password = [Convert]::ToBase64String($bytes)
    $env:LEAFBOOKS_LOCAL_PASS = $password
    try {
        keytool -genkeypair -keystore $store -storetype PKCS12 -storepass:env LEAFBOOKS_LOCAL_PASS -keypass:env LEAFBOOKS_LOCAL_PASS -alias leafbooks -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=LeafBooks"
        if ($LASTEXITCODE -ne 0) { throw "Key generation failed." }
        [IO.File]::WriteAllText($pwFile,$password)
    } finally { Remove-Item Env:LEAFBOOKS_LOCAL_PASS -ErrorAction SilentlyContinue }
}
$password = [IO.File]::ReadAllText($pwFile)
function Set-Secret([string]$name,[string]$value) {
    $value | gh secret set $name -R $repo
    if ($LASTEXITCODE -ne 0) { throw "Failed to set $name" }
}
Set-Secret "LEAFBOOKS_STORE_PASSWORD" $password
Set-Secret "LEAFBOOKS_KEY_PASSWORD" $password
Set-Secret "LEAFBOOKS_KEY_ALIAS" "leafbooks"
Set-Secret "LEAFBOOKS_KEYSTORE_BASE64" ([Convert]::ToBase64String([IO.File]::ReadAllBytes($store)))
Write-Host "Signing configured. Back up $dir privately; never commit it."
gh workflow run android.yml --ref main -R $repo
if ($LASTEXITCODE -ne 0) { Write-Warning "Secrets saved. Start Build APK manually in GitHub Actions." }
Write-Host "Only APKs signed with this same key can upgrade one another."
