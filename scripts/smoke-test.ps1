$ErrorActionPreference = "Stop"

$BaseUrl = "http://localhost:8080"
$TestEmail = "smoke@example.com"
$TestPassword = "password123"

function Assert-True {
    param(
        [bool]$Condition,
        [string]$Message
    )
    if (-not $Condition) {
        throw "ASSERTION FAILED: $Message"
    }
    Write-Host "[OK] $Message" -ForegroundColor Green
}

function Invoke-ExpectedErrorStatus {
    param(
        [string]$Method,
        [string]$Uri,
        [hashtable]$Headers = @{},
        [int]$ExpectedStatus
    )
    try {
        $response = Invoke-WebRequest -Method $Method -Uri $Uri -Headers $Headers -UseBasicParsing
        $actualStatus = [int]$response.StatusCode
    } catch {
        if ($null -eq $_.Exception.Response) {
            throw
        }
        $actualStatus = [int]$_.Exception.Response.StatusCode
    }
    Assert-True ($actualStatus -eq $ExpectedStatus) "$Method $Uri returned HTTP $ExpectedStatus (actual: $actualStatus)"
}

function Wait-ForHealth {
    param([int]$TimeoutSeconds = 60)
    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    while ((Get-Date) -lt $deadline) {
        try {
            $res = Invoke-RestMethod -Method Get -Uri "$BaseUrl/health" -TimeoutSec 3
            if ($res.status -eq "UP") {
                Write-Host "[OK] /health is UP" -ForegroundColor Green
                return
            }
        } catch {
            Start-Sleep -Seconds 2
        }
    }
    throw "Timed out waiting for $BaseUrl/health to become UP"
}

function Invoke-DockerCompose {
    param([string[]]$Arguments)
    & docker compose @Arguments
    if ($LASTEXITCODE -ne 0) {
        throw "docker compose $($Arguments -join ' ') failed with exit code $LASTEXITCODE"
    }
}

try {
    Write-Host "`n=== 1. Starting clean Docker Compose stack ===" -ForegroundColor Cyan
    Invoke-DockerCompose @("down", "-v")
    Invoke-DockerCompose @("up", "--build", "-d")

    Write-Host "`n=== 2. Waiting for /health and checking web pages ===" -ForegroundColor Cyan
    Wait-ForHealth -TimeoutSeconds 60
    $loginPage = Invoke-WebRequest -Uri "$BaseUrl/login" -UseBasicParsing
    Assert-True ($loginPage.StatusCode -eq 200) "GET /login returns HTTP 200"
    $indexPage = Invoke-WebRequest -Uri "$BaseUrl/" -UseBasicParsing
    Assert-True ($indexPage.StatusCode -eq 200) "GET / returns HTTP 200"

    Write-Host "`n=== 3. Checking unauthenticated protection (401) ===" -ForegroundColor Cyan
    Invoke-ExpectedErrorStatus -Method "Get" -Uri "$BaseUrl/api/products" -ExpectedStatus 401

    Write-Host "`n=== 4. Registering and signing in as USER ===" -ForegroundColor Cyan
    $registerBody = @{
        name     = "Smoke User"
        email    = $TestEmail
        password = $TestPassword
    } | ConvertTo-Json
    $registered = Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/auth/register" -ContentType "application/json" -Body $registerBody
    Assert-True ($registered.role -eq "USER") "Registered user starts with role USER"

    $loginBody = @{
        email    = $TestEmail
        password = $TestPassword
    } | ConvertTo-Json
    $userAuth = Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/auth/login" -ContentType "application/json" -Body $loginBody
    Assert-True (-not [string]::IsNullOrWhiteSpace($userAuth.token)) "USER received JWT token"
    $userHeaders = @{ Authorization = "Bearer $($userAuth.token)" }

    Write-Host "`n=== 5. Testing Product CRUD, pagination, filter, PUT and PATCH ===" -ForegroundColor Cyan
    $p1 = Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/products" -Headers $userHeaders -ContentType "application/json" `
        -Body (@{ name = "Smoke Keyboard"; description = "TKL"; price = 199.90 } | ConvertTo-Json)
    $p2 = Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/products" -Headers $userHeaders -ContentType "application/json" `
        -Body (@{ name = "Smoke Mouse"; description = "Wireless"; price = 49.95 } | ConvertTo-Json)
    Assert-True ($null -ne $p1.id -and $null -ne $p2.id) "Created 2 products via POST"

    $paged = Invoke-RestMethod -Method Get -Uri "$BaseUrl/api/products?page=0&size=1&sort=price,asc" -Headers $userHeaders
    Assert-True ($paged.totalElements -eq 2 -and $paged.totalPages -eq 2 -and $paged.content[0].name -eq "Smoke Mouse") "Pagination and price sort work"

    $filtered = Invoke-RestMethod -Method Get -Uri "$BaseUrl/api/products?name=mouse" -Headers $userHeaders
    Assert-True ($filtered.totalElements -eq 1 -and $filtered.content[0].id -eq $p2.id) "Name filter works"

    $putRes = Invoke-RestMethod -Method Put -Uri "$BaseUrl/api/products/$($p2.id)" -Headers $userHeaders -ContentType "application/json" `
        -Body (@{ name = "Smoke Pro Mouse"; description = "Low latency"; price = 54.50 } | ConvertTo-Json)
    Assert-True ($putRes.name -eq "Smoke Pro Mouse" -and [decimal]$putRes.price -eq 54.50) "PUT full update works"

    $patchRes = Invoke-RestMethod -Method Patch -Uri "$BaseUrl/api/products/$($p2.id)" -Headers $userHeaders -ContentType "application/json" `
        -Body (@{ price = 59.95 } | ConvertTo-Json)
    Assert-True ($patchRes.name -eq "Smoke Pro Mouse" -and [decimal]$patchRes.price -eq 59.95) "PATCH partial update preserves name and updates price"

    Write-Host "`n=== 6. Testing RBAC: USER cannot DELETE (403) ===" -ForegroundColor Cyan
    Invoke-ExpectedErrorStatus -Method "Delete" -Uri "$BaseUrl/api/products/$($p2.id)" -Headers $userHeaders -ExpectedStatus 403

    Write-Host "`n=== 7. Promoting user to ADMIN via psql and testing DELETE (204 -> 404) ===" -ForegroundColor Cyan
    Invoke-DockerCompose @("exec", "-T", "db", "psql", "-U", "appuser", "-d", "appdb", "-c", "UPDATE users SET role = 'ADMIN' WHERE email = '$TestEmail';")

    $adminAuth = Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/auth/login" -ContentType "application/json" -Body $loginBody
    Assert-True ($adminAuth.user.role -eq "ADMIN") "Re-login issued JWT with ADMIN role"
    $adminHeaders = @{ Authorization = "Bearer $($adminAuth.token)" }

    $delRes = Invoke-WebRequest -Method Delete -Uri "$BaseUrl/api/products/$($p2.id)" -Headers $adminHeaders -UseBasicParsing
    Assert-True ($delRes.StatusCode -eq 204) "ADMIN deleted product with HTTP 204"
    Invoke-ExpectedErrorStatus -Method "Get" -Uri "$BaseUrl/api/products/$($p2.id)" -Headers $adminHeaders -ExpectedStatus 404

    Write-Host "`n=== 8. Restarting app container to verify PostgreSQL volume persistence ===" -ForegroundColor Cyan
    Invoke-DockerCompose @("restart", "app")
    Wait-ForHealth -TimeoutSeconds 60

    $afterRestart = Invoke-RestMethod -Method Get -Uri "$BaseUrl/api/products" -Headers $adminHeaders
    Assert-True ($afterRestart.totalElements -eq 1 -and $afterRestart.content[0].id -eq $p1.id) "Data persisted in PostgreSQL after app container restart"

    Write-Host "`nALL E2E SMOKE TESTS PASSED!" -ForegroundColor Green
} finally {
    Write-Host "`n=== Cleaning up Docker Compose stack ===" -ForegroundColor Cyan
    docker compose down -v | Out-Null
}