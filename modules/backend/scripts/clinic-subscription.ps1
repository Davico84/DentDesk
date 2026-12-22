<#
.SYNOPSIS
    Administra la suscripción de las clínicas a Dentdesk como PLATFORM_ADMIN: cobrar, dar días, anular y fijar precios.

.DESCRIPTION
    Acciones (add-subscriptions D10):
      List      clínicas con su estado, de la que vence antes a la que vence después
      Show      estado y periodos de una clínica (de aquí sale el -PeriodId para anular)
      Payment   registrar una transferencia ya recibida
      Courtesy  otorgar días sin cobro
      Annul     anular el último periodo vigente
      Price     fijar el precio mensual de lista de un plan
    Las que escriben muestran antes la situación actual y piden confirmación. La contraseña se pide por teclado (no queda
    en el historial) y el token no se guarda en ningún lado.

    Si no llega respuesta, el script ofrece reintentar con el MISMO identificador de solicitud: el servidor devuelve el
    periodo ya registrado en vez de crear otro. El identificador se imprime, para pasarlo en -RequestId si hubo que
    cerrar la ventana.

    Procedimiento completo: docs/deployment.md §11.3.

.EXAMPLE
    .\scripts\clinic-subscription.ps1 -Action List -PlatformEmail admin@dentdesk.local

.EXAMPLE
    .\scripts\clinic-subscription.ps1 -Action Payment -PlatformEmail ... -OrganizationId 7 `
      -Amount 120.00 -Months 1 -TransferredOn 2026-12-18 -OperationNumber 00123456

.EXAMPLE
    .\scripts\clinic-subscription.ps1 -Action Courtesy -PlatformEmail ... -OrganizationId 7 -Days 15 -Reason "Extensión de la prueba"

.EXAMPLE
    .\scripts\clinic-subscription.ps1 -Action Annul -PlatformEmail ... -OrganizationId 7 -PeriodId 31 -Reason "Era de otra clínica"

.EXAMPLE
    .\scripts\clinic-subscription.ps1 -Action Price -PlatformEmail ... -PlanCode BASIC -Price 120.00
#>
[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)] [ValidateSet("List", "Show", "Payment", "Courtesy", "Annul", "Price")] [string] $Action,
    [string] $BaseUrl = "http://localhost:8080/api",
    [Parameter(Mandatory = $true)] [string] $PlatformEmail,
    [long] $OrganizationId,
    [string] $PlanCode = "BASIC",
    [decimal] $Amount,
    [int] $Months,
    [ValidatePattern('^\d{4}-\d{2}-\d{2}$')] [string] $TransferredOn,
    [string] $OperationNumber,
    [int] $Days,
    [string] $Reason,
    [long] $PeriodId,
    [decimal] $Price,
    [guid] $RequestId = [guid]::NewGuid()
)

$ErrorActionPreference = "Stop"
$BaseUrl = $BaseUrl.TrimEnd("/")

# Lo que cada acción necesita. Se comprueba antes de pedir la contraseña.
$required = @{
    List     = @()
    Show     = @("OrganizationId")
    Payment  = @("OrganizationId", "Amount", "Months", "TransferredOn", "OperationNumber")
    Courtesy = @("OrganizationId", "Days", "Reason")
    Annul    = @("OrganizationId", "PeriodId", "Reason")
    Price    = @("Price")
}
$missing = @($required[$Action] | Where-Object { -not $PSBoundParameters.ContainsKey($_) })
if ($missing.Count -gt 0) {
    Write-Host "Para $Action falta: $(($missing | ForEach-Object { "-$_" }) -join ', ')" -ForegroundColor Red
    exit 1
}

# Windows PowerShell 5.1 negocia TLS 1.0 por defecto; Render/Vercel exigen 1.2.
[Net.ServicePointManager]::SecurityProtocol = [Net.ServicePointManager]::SecurityProtocol -bor [Net.SecurityProtocolType]::Tls12

<#
  Petición JSON en UTF-8 y respuesta leída como UTF-8 (mismo motivo que en new-clinic.ps1: PowerShell 5.1 rompe las
  tildes). Lanza un error con el estado y el detalle RFC 9457. Data["Retryable"] dice si la respuesta pudo perderse: sin
  respuesta o 5xx, la operación pudo quedar hecha.
#>
function Invoke-Dentdesk([string] $Method, [string] $Path, [hashtable] $Body, [string] $Token) {
    $request = @{ Method = $Method; Uri = "$BaseUrl$Path"; Headers = @{}; UseBasicParsing = $true }
    if ($Token) { $request.Headers["Authorization"] = "Bearer $Token" }
    if ($Body) {
        $request.ContentType = "application/json; charset=utf-8"
        $request.Body = [Text.Encoding]::UTF8.GetBytes(($Body | ConvertTo-Json -Compress))
    }
    try {
        $response = Invoke-WebRequest @request
        $reader = New-Object IO.StreamReader($response.RawContentStream, [Text.Encoding]::UTF8)
        return $reader.ReadToEnd() | ConvertFrom-Json
    } catch [Net.WebException] {
        $status = $null
        $detail = $_.Exception.Message
        if ($_.Exception.Response) {
            $status = [int] $_.Exception.Response.StatusCode
            $reader = New-Object IO.StreamReader($_.Exception.Response.GetResponseStream(), [Text.Encoding]::UTF8)
            $raw = $reader.ReadToEnd()
            try {
                $problem = $raw | ConvertFrom-Json
                $detail = $problem.detail
                foreach ($e in $problem.errors) { $detail += " [$($e.field): $($e.message)]" }
            } catch { $detail = $raw }
        }
        $failure = New-Object Exception("$Method $Path -> $status. $detail")
        $failure.Data["Retryable"] = ($null -eq $status) -or ($status -ge 500)
        throw $failure
    }
}

$stateNames = @{ TRIAL = "En prueba"; ACTIVE = "Al día"; GRACE = "En gracia"; READ_ONLY = "Solo lectura" }
$kindNames = @{ PAYMENT = "Pago"; COURTESY = "Cortesía" }

function Format-Pen($Value) {
    if ($null -eq $Value) { return "-" }
    return "S/ " + ([decimal] $Value).ToString("N2", [Globalization.CultureInfo]::InvariantCulture)
}

function Show-Clinic($Clinic) {
    $status = $Clinic.status
    $plan = if ($status.planName) { $status.planName } else { "(sin plan)" }
    Write-Host ""
    Write-Host "$($Clinic.name)  (id $($Clinic.organizationId), $($Clinic.slug))" -ForegroundColor Cyan
    Write-Host "  Estado:              $($stateNames[$status.state])"
    Write-Host "  Plan:                $plan"
    Write-Host "  Fin de la prueba:    $($status.trialEndsOn)"
    Write-Host "  Cubierta hasta:      $($status.coveredUntil)"
    Write-Host "  Solo lectura desde:  $($status.readOnlyFrom)"
    Write-Host ""
}

function Show-Period($Period) {
    Write-Host "  Periodo:   $($Period.id) ($($kindNames[$Period.kind]))"
    Write-Host "  Cubre:     del $($Period.coversFrom) al $($Period.coversUntil)"
    if ($Period.kind -eq "PAYMENT") {
        Write-Host "  Pago:      $(Format-Pen $Period.amount), plan $($Period.planName), operación $($Period.operationNumber)"
    } else {
        Write-Host "  Motivo:    $($Period.reason)"
    }
    if ($Period.annulment) { Write-Host "  Anulado:   $($Period.annulment.reason)" }
}

function Confirm-Action([string] $Question) {
    if ((Read-Host "$Question (s/N)") -notmatch '^(s|si|sí)$') {
        Write-Host "Cancelado. No se cambió nada."
        exit 0
    }
}

# Reintenta la misma escritura, con el mismo cuerpo, mientras quien opera lo pida. Un rechazo (4xx) no se reintenta.
function Invoke-Write([string] $Method, [string] $Path, [hashtable] $Body) {
    while ($true) {
        try {
            return Invoke-Dentdesk $Method $Path $Body $token
        } catch {
            Write-Host "No se completó: $($_.Exception.Message)" -ForegroundColor Red
            if (-not $_.Exception.Data["Retryable"]) { exit 1 }
            if ($Body.ContainsKey("requestId")) {
                Write-Host "Puede haberse registrado igual. Reintentar es seguro: usa el mismo identificador ($($Body.requestId))."
            } else {
                Write-Host "Puede haberse aplicado igual. Si al reintentar dice que ya estaba hecho, es que sí se aplicó."
            }
            if ((Read-Host "¿Reintentar? (s/N)") -notmatch '^(s|si|sí)$') { exit 1 }
        }
    }
}

$secure = Read-Host "Contraseña de $PlatformEmail" -AsSecureString
$bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
try {
    $password = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($bstr)
    $token = (Invoke-Dentdesk "Post" "/platform/auth/login" @{ email = $PlatformEmail; password = $password }).accessToken
} catch {
    Write-Host "No se pudo iniciar sesión: $($_.Exception.Message)" -ForegroundColor Red
    Write-Host "401: correo/clave incorrectos, la identidad no es PLATFORM_ADMIN o está bloqueada 15 min por intentos fallidos."
    exit 1
} finally {
    [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr)
    Remove-Variable password -ErrorAction SilentlyContinue
}

try {
    switch ($Action) {
        "List" {
            $clinics = Invoke-Dentdesk "Get" "/platform/organizations" $null $token
            $clinics | ForEach-Object {
                [pscustomobject] @{
                    Id             = $_.organizationId
                    Clínica        = $_.name
                    Estado         = $stateNames[$_.status.state]
                    Plan           = $_.status.planName
                    "Cubierta hasta" = $_.status.coveredUntil
                    "Días"         = $_.status.daysLeft
                }
            } | Format-Table -AutoSize | Out-Host
            exit 0
        }
        "Price" {
            $plans = Invoke-Dentdesk "Get" "/platform/plans" $null $token
            $plan = $plans | Where-Object { $_.code -eq $PlanCode }
            if (-not $plan) {
                Write-Host "No existe el plan $PlanCode. Planes: $(($plans | ForEach-Object { $_.code }) -join ', ')" -ForegroundColor Red
                exit 1
            }
            $current = if ($null -eq $plan.listPrice) { "sin precio" } else { Format-Pen $plan.listPrice }
            Write-Host ""
            Write-Host "Plan $($plan.name) ($($plan.code)): hoy $current, pasará a $(Format-Pen $Price) al mes." -ForegroundColor Cyan
            Write-Host "Todas las clínicas verán el precio nuevo. Los pagos ya registrados no cambian."
            Confirm-Action "¿Fijar el precio?"
            $plan = Invoke-Write "Put" "/platform/plans/$PlanCode/list-price" @{ listPrice = $Price }
            Write-Host "Precio de lista de $($plan.name): $(Format-Pen $plan.listPrice) al mes." -ForegroundColor Green
            exit 0
        }
    }

    $path = "/platform/organizations/$OrganizationId/subscription"
    $clinic = Invoke-Dentdesk "Get" $path $null $token
    Show-Clinic $clinic

    switch ($Action) {
        "Show" {
            if (-not $clinic.periods) { Write-Host "Sin periodos registrados." }
            foreach ($p in $clinic.periods) { Show-Period $p; Write-Host "" }
            exit 0
        }
        "Payment" {
            Write-Host "Pago de $(Format-Pen $Amount) por $Months mes(es) del plan $PlanCode, transferido el $TransferredOn, operación $OperationNumber."
            Write-Host "Identificador de la solicitud: $RequestId"
            Confirm-Action "¿Registrar el pago de $($clinic.name)?"
            $period = Invoke-Write "Post" "$path/payments" @{
                planCode = $PlanCode; amount = $Amount; months = $Months; transferredOn = $TransferredOn
                operationNumber = $OperationNumber; requestId = "$RequestId"
            }
        }
        "Courtesy" {
            Write-Host "Cortesía de $Days día(s). Motivo: $Reason"
            Write-Host "Identificador de la solicitud: $RequestId"
            Confirm-Action "¿Otorgar los días a $($clinic.name)?"
            $period = Invoke-Write "Post" "$path/courtesies" @{ days = $Days; reason = $Reason; requestId = "$RequestId" }
        }
        "Annul" {
            $target = $clinic.periods | Where-Object { $_.id -eq $PeriodId }
            if (-not $target) {
                Write-Host "La clínica no tiene el periodo $PeriodId. Míralos con -Action Show." -ForegroundColor Red
                exit 1
            }
            Show-Period $target
            Write-Host "Motivo de la anulación: $Reason"
            Write-Host "Deja de cubrir de inmediato: la clínica puede pasar a solo lectura. No se puede deshacer." -ForegroundColor Yellow
            Confirm-Action "¿Anular el periodo $PeriodId de $($clinic.name)?"
            $period = Invoke-Write "Post" "$path/periods/$PeriodId/annulment" @{ reason = $Reason }
        }
    }

    Write-Host ""
    Write-Host "Hecho." -ForegroundColor Green
    Show-Period $period
    Show-Clinic (Invoke-Dentdesk "Get" $path $null $token)
} catch {
    Write-Host "No se completó: $($_.Exception.Message)" -ForegroundColor Red
    exit 1
}
