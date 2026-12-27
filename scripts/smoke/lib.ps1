# Helpers for smoke scenarios: HTTP calls through curl.exe and the result table.
# Dot-sourced by run.ps1; scenario files in steps/ use Invoke-Api, Test-Call and Get-Field.
# Windows PowerShell 5.1 compatible. Keep this file ASCII: 5.1 reads BOM-less scripts as ANSI.

$script:Results = New-Object System.Collections.ArrayList
$script:Utf8 = New-Object System.Text.UTF8Encoding $false
$script:Ok = [string][char]0x2705
$script:Fail = [string][char]0x274C

# One HTTP call. Body: a hashtable/object (sent as JSON) or a raw JSON string.
# File: a path, sent as the "file" part of a form together with the Form fields.
# Path may be a full URL, e.g. of a photo in the storage.
# Returns @{ Status = 201; Text = '...'; Json = <object or $null> }.
function Invoke-Api {
    param(
        [Parameter(Mandatory)][string]$Method,
        [Parameter(Mandatory)][string]$Path,
        $Body,
        [string]$Token,
        [string]$File,
        [hashtable]$Form = @{}
    )
    $out = Join-Path $script:WorkDir 'response.tmp'
    $curlArgs = @('-s', '-o', $out, '-w', '%{http_code}', '-X', $Method,
        '-H', 'Accept: application/json')
    if ($Token) {
        $curlArgs += @('-H', "Authorization: Bearer $Token")
    }
    if ($File) {
        $curlArgs += @('-F', "file=@$File")
        foreach ($name in $Form.Keys) { $curlArgs += @('--form-string', "$name=$($Form[$name])") }
    }
    if ($null -ne $Body) {
        $json = if ($Body -is [string]) { $Body } else { $Body | ConvertTo-Json -Depth 10 }
        # a file, not an argument: 5.1 strips the quotes inside native command arguments
        $in = Join-Path $script:WorkDir 'request.tmp'
        [System.IO.File]::WriteAllText($in, $json, $script:Utf8)
        $curlArgs += @('-H', 'Content-Type: application/json', '--data-binary', "@$in")
    }
    if (Test-Path $out) { Remove-Item $out }
    $code = & curl.exe @curlArgs $(if ($Path -match '^http') { $Path } else { $script:BaseUrl + $Path })
    $text = if (Test-Path $out) { [System.IO.File]::ReadAllText($out, $script:Utf8) } else { '' }
    $parsed = $null
    if ($text) {
        try { $parsed = $text | ConvertFrom-Json } catch { $parsed = $null }
    }
    return @{ Status = [int]$code; Text = $text; Json = $parsed }
}

# A test file in the work folder: the signature of the format, then zeros up to the size.
function New-PhotoFile {
    param([string]$Name, [byte[]]$Signature, [int]$Size = 100)
    $bytes = New-Object byte[] $Size
    [Array]::Copy($Signature, $bytes, $Signature.Length)
    $path = Join-Path $script:WorkDir $Name
    [System.IO.File]::WriteAllBytes($path, $bytes)
    return $path
}

# Setup, no row in the table: a product needs a photo to be published.
function Add-Photo {
    param([Parameter(Mandatory)]$ProductId)
    $photo = New-PhotoFile -Name 'setup.jpg' -Signature 0xFF, 0xD8, 0xFF
    $r = Invoke-Api -Method POST -Path "/products/$ProductId/images" -Token $script:AdminToken -File $photo
    if ($r.Status -ne 201) { throw "Photo not added: $($r.Status) $($r.Text)" }
}

# A row of the table. Request: who and what, e.g. 'POST /products (USER)'.
# Why: what the call does and what it proves, in a sentence for the human reader.
# Ref: where the expectation comes from ('2.3.8', 'check', 'not in TZ').
# Check: optional scriptblock, gets the response, returns a problem text or nothing.
# Returns the response, so later rows can use ids from it.
function Test-Call {
    param(
        [Parameter(Mandatory)][string]$Ref,
        [Parameter(Mandatory)][string]$Request,
        [Parameter(Mandatory)][string]$Why,
        [Parameter(Mandatory)][string]$Method,
        [Parameter(Mandatory)][string]$Path,
        [Parameter(Mandatory)][int]$Expect,
        $Body,
        [string]$Token,
        [string]$File,
        [hashtable]$Form = @{},
        [string]$Note = '',
        [scriptblock]$Check
    )
    $r = Invoke-Api -Method $Method -Path $Path -Body $Body -Token $Token -File $File -Form $Form
    $problem = $null
    if ($r.Status -ne $Expect) {
        $problem = "status $($r.Status)"
    } elseif ($Check) {
        $problem = (& $Check $r | Out-String).Trim()
        if (-not $problem) { $problem = $null }
    }
    $expected = [string]$Expect
    if ($Note) { $expected += ", $Note" }
    $got = [string]$r.Status
    if ($problem -and $r.Status -eq $Expect) { $got += ": $problem" }
    [void]$script:Results.Add([pscustomobject]@{
        No       = $script:Results.Count + 1
        Ref      = $Ref
        Request  = $Request
        Why      = $Why
        Expected = $expected
        Got      = $got
        Passed   = ($null -eq $problem)
        Status   = $r.Status
        Text     = $r.Text
    })
    return $r
}

# Reads a dotted path such as 'customSize.priceFrom' from a parsed response.
function Get-Field {
    param($Object, [string]$Path)
    $value = $Object
    foreach ($part in $Path.Split('.')) {
        if ($null -eq $value) { return $null }
        $value = $value.$part
    }
    return $value
}

# The table, then the bodies of failed rows and of 4xx/5xx responses.
function Format-Report {
    param([string]$Title)
    $lines = New-Object System.Collections.ArrayList
    [void]$lines.Add("## $Title")
    [void]$lines.Add('')
    [void]$lines.Add('| # | ref | request | what and why | expected | got | |')
    [void]$lines.Add('|---|---|---|---|---|---|---|')
    foreach ($row in $script:Results) {
        $mark = if ($row.Passed) { $script:Ok } else { $script:Fail }
        $cells = @($row.No, $row.Ref, $row.Request, $row.Why, $row.Expected, $row.Got, $mark) |
            ForEach-Object { ([string]$_).Replace('|', '\|') }
        [void]$lines.Add('| ' + ($cells -join ' | ') + ' |')
    }
    $failed = @($script:Results | Where-Object { -not $_.Passed }).Count
    [void]$lines.Add('')
    [void]$lines.Add("Passed: $($script:Results.Count - $failed) of $($script:Results.Count)")
    $shown = @($script:Results | Where-Object { -not $_.Passed -or $_.Status -ge 400 })
    if ($shown.Count -gt 0) {
        [void]$lines.Add('')
        [void]$lines.Add('### Response bodies (failed rows and errors)')
        foreach ($row in $shown) {
            $text = $row.Text
            if ($text.Length -gt 800) { $text = $text.Substring(0, 800) + ' ...' }
            [void]$lines.Add('')
            [void]$lines.Add("**#$($row.No)** $($row.Request) -> $($row.Status)")
            [void]$lines.Add('```json')
            [void]$lines.Add($text)
            [void]$lines.Add('```')
        }
    }
    return ($lines -join [Environment]::NewLine)
}
