# Smoke scenario for TZ step 2.4 (color and size dictionaries). Dot-sourced by run.ps1.
# Ref column: AC of docs/specs/2.4-colors-sizes.md, or 'setup'.
# Not covered here: demo colors (AC-3, the smoke run always uses the "test" Liquibase context),
# concurrent duplicates (AC-18, unit test), query count (AC-23, integration tests).

$admin = $script:AdminToken
$user = $script:UserToken

function New-Color {
    param([string]$Code, [string]$Hex = '#046307', [int]$Sort = 0, [hashtable]$Translations)
    if (-not $Translations) {
        $Translations = @{ en = @{ name = 'Emerald' }; ru = @{ name = 'Izumrudny' } }
    }
    return @{ code = $Code; hex = $Hex; sortOrder = $Sort; translations = $Translations }
}

Test-Call -Ref 'AC-13' -Request 'GET /sizes, no token' `
    -Why 'A visitor reads the sizes: the standard ones, in wearing order.' `
    -Method GET -Path '/sizes' -Expect 200 `
    -Note 'S, M, L, XL, ONE_SIZE' -Check {
        param($r)
        $codes = @($r.Json | ForEach-Object { $_.code }) -join ','
        if ($codes -ne 'S,M,L,XL,ONE_SIZE') { "codes: $codes" }
    } | Out-Null
Test-Call -Ref 'AC-1' -Request 'GET /colors, no token' `
    -Why 'A visitor reads the colors of a new shop: no demo colors in it.' `
    -Method GET -Path '/colors' -Expect 200 `
    -Note 'empty list' -Check {
        param($r)
        if ($r.Text -ne '[]') { $r.Text }
    } | Out-Null
Test-Call -Ref 'AC-22' -Request 'POST /colors without token' `
    -Why 'A valid color with no login: writing must require one.' `
    -Method POST -Path '/colors' -Expect 401 `
    -Body (New-Color 's24-emerald') | Out-Null
Test-Call -Ref 'AC-22' -Request 'POST /colors (USER)' `
    -Why 'The same body from a customer: only ADMIN edits the dictionary.' `
    -Method POST -Path '/colors' -Expect 403 -Token $user `
    -Body (New-Color 's24-emerald') | Out-Null
$color = Test-Call -Ref 'AC-7, AC-8' -Request 'POST /colors with lower-case hex (ADMIN)' `
    -Why 'Admin adds a color; its hex must come back in upper case.' `
    -Method POST -Path '/colors' -Expect 201 -Token $admin `
    -Note 'hex #D8C3A5' `
    -Body (New-Color 's24-sand' '#d8c3a5' 5) -Check {
        param($r)
        if ($r.Json.hex -cne '#D8C3A5') { "hex: $($r.Json.hex)" }
    }
$colorId = $color.Json.id
Test-Call -Ref 'AC-5' -Request 'GET /colors?lang=ru' `
    -Why 'A visitor reads the colors in Russian.' `
    -Method GET -Path '/colors?lang=ru' -Expect 200 `
    -Note 'ru name' -Check {
        param($r)
        if (@($r.Json)[0].name -ne 'Izumrudny') { "name: $(@($r.Json)[0].name)" }
    } | Out-Null
Test-Call -Ref 'AC-7' -Request 'GET /colors/{id}/admin (ADMIN)' `
    -Why 'Admin opens the color for editing: both languages and the order.' `
    -Method GET -Path "/colors/$colorId/admin" -Expect 200 -Token $admin `
    -Note 'en and ru, sortOrder 5' -Check {
        param($r)
        if ((Get-Field $r.Json 'translations.en.name') -ne 'Emerald') { 'no en name' }
        if ((Get-Field $r.Json 'translations.ru.name') -ne 'Izumrudny') { 'no ru name' }
        if ($r.Json.sortOrder -ne 5) { "sortOrder: $($r.Json.sortOrder)" }
    } | Out-Null
Test-Call -Ref 'AC-22' -Request 'GET /colors/{id}/admin (USER)' `
    -Why 'A customer opens the admin view.' `
    -Method GET -Path "/colors/$colorId/admin" -Expect 403 -Token $user | Out-Null
Test-Call -Ref 'AC-17' -Request 'POST /colors duplicate code' `
    -Why 'A second color with the same code.' `
    -Method POST -Path '/colors' -Expect 409 -Token $admin `
    -Body (New-Color 's24-sand') | Out-Null
Test-Call -Ref 'AC-11' -Request 'POST /colors with bad code and hex' `
    -Why 'Upper case in the code and a short hex: both fields are named with readable texts.' `
    -Method POST -Path '/colors' -Expect 400 -Token $admin `
    -Note 'errors: code, hex' `
    -Body (New-Color 'Emerald' '#FFF') -Check {
        param($r)
        $f = @($r.Json.errors | ForEach-Object { $_.field } | Sort-Object) -join ','
        if ($f -ne 'code,hex') { "fields: $f" }
    } | Out-Null
Test-Call -Ref 'AC-11' -Request 'POST /colors without English name' `
    -Why 'The default language is required.' `
    -Method POST -Path '/colors' -Expect 400 -Token $admin `
    -Body (New-Color 's24-ru' '#000000' 0 @{ ru = @{ name = 'Net' } }) | Out-Null
Test-Call -Ref 'AC-19' -Request 'PUT /colors/{id} with another code' `
    -Why 'Admin tries to rename the code: filter links rely on it.' `
    -Method PUT -Path "/colors/$colorId" -Expect 409 -Token $admin `
    -Body (New-Color 's24-other') | Out-Null
Test-Call -Ref 'AC-10' -Request 'PUT /colors/{id} without ru (ADMIN)' `
    -Why 'Admin replaces the color with English only: the Russian name is removed.' `
    -Method PUT -Path "/colors/$colorId" -Expect 200 -Token $admin `
    -Note 'en only' `
    -Body (New-Color 's24-sand' '#D8C3A5' 0 @{ en = @{ name = 'Sand' } }) -Check {
        param($r)
        if ((Get-Field $r.Json 'translations.en.name') -ne 'Sand') { 'en is not Sand' }
        if ($null -ne $r.Json.translations.ru) { 'ru is still there' }
    } | Out-Null
Test-Call -Ref 'AC-21' -Request 'PUT /colors/999999 (ADMIN)' `
    -Why 'A valid body to an id that does not exist.' `
    -Method PUT -Path '/colors/999999' -Expect 404 -Token $admin `
    -Body (New-Color 's24-none') | Out-Null
Test-Call -Ref 'AC-20' -Request 'DELETE /colors/{id} (ADMIN)' `
    -Why 'Admin deletes the color.' `
    -Method DELETE -Path "/colors/$colorId" -Expect 204 -Token $admin | Out-Null
Test-Call -Ref 'AC-20' -Request 'DELETE /colors/{id} again' `
    -Why 'It is already gone.' `
    -Method DELETE -Path "/colors/$colorId" -Expect 404 -Token $admin | Out-Null
Test-Call -Ref 'AC-20' -Request 'GET /colors after the delete' `
    -Why 'A visitor no longer sees it.' `
    -Method GET -Path '/colors' -Expect 200 `
    -Note 'empty list' -Check {
        param($r)
        if ($r.Text -ne '[]') { $r.Text }
    } | Out-Null
Test-Call -Ref 'AC-20' -Request 'POST /colors with the freed code' `
    -Why 'The code of a deleted color can be used again, as a new record.' `
    -Method POST -Path '/colors' -Expect 201 -Token $admin `
    -Note 'new id' `
    -Body (New-Color 's24-sand') -Check {
        param($r)
        if ($r.Json.id -eq $colorId) { 'the same id' }
    } | Out-Null
$xs = Test-Call -Ref 'AC-14' -Request 'POST /sizes XS, sortOrder 5 (ADMIN)' `
    -Why 'Admin adds a size smaller than S.' `
    -Method POST -Path '/sizes' -Expect 201 -Token $admin `
    -Body @{ code = 'XS'; sortOrder = 5 }
$xsId = $xs.Json.id
Test-Call -Ref 'AC-14' -Request 'GET /sizes with XS' `
    -Why 'XS takes its place by sortOrder.' `
    -Method GET -Path '/sizes' -Expect 200 `
    -Note 'XS first' -Check {
        param($r)
        if (@($r.Json)[0].code -ne 'XS') { "first: $(@($r.Json)[0].code)" }
    } | Out-Null
Test-Call -Ref 'AC-22' -Request 'POST /sizes (USER)' `
    -Why 'A customer cannot add sizes.' `
    -Method POST -Path '/sizes' -Expect 403 -Token $user `
    -Body @{ code = 'XXL'; sortOrder = 45 } | Out-Null
Test-Call -Ref 'AC-16' -Request 'POST /sizes xl without sortOrder' `
    -Why 'Lower case and no order: both fields are named.' `
    -Method POST -Path '/sizes' -Expect 400 -Token $admin `
    -Note 'errors: code, sortOrder' `
    -Body @{ code = 'xl' } -Check {
        param($r)
        $f = @($r.Json.errors | ForEach-Object { $_.field } | Sort-Object) -join ','
        if ($f -ne 'code,sortOrder') { "fields: $f" }
    } | Out-Null
Test-Call -Ref 'AC-17' -Request 'POST /sizes duplicate M' `
    -Why 'A second M.' `
    -Method POST -Path '/sizes' -Expect 409 -Token $admin `
    -Body @{ code = 'M'; sortOrder = 25 } | Out-Null
Test-Call -Ref 'AC-19' -Request 'PUT /sizes/{id} XS to XXS' `
    -Why 'A size code cannot be changed either.' `
    -Method PUT -Path "/sizes/$xsId" -Expect 409 -Token $admin `
    -Body @{ code = 'XXS'; sortOrder = 5 } | Out-Null
Test-Call -Ref 'AC-15' -Request 'PUT /sizes/{id} XS, sortOrder 60 (ADMIN)' `
    -Why 'Admin moves XS to the end.' `
    -Method PUT -Path "/sizes/$xsId" -Expect 200 -Token $admin `
    -Note 'sortOrder 60' `
    -Body @{ code = 'XS'; sortOrder = 60 } -Check {
        param($r)
        if ($r.Json.sortOrder -ne 60) { "sortOrder: $($r.Json.sortOrder)" }
    } | Out-Null
Test-Call -Ref 'AC-15' -Request 'GET /sizes after the move' `
    -Why 'XS is now the last one.' `
    -Method GET -Path '/sizes' -Expect 200 `
    -Note 'XS last' -Check {
        param($r)
        if (@($r.Json)[-1].code -ne 'XS') { "last: $(@($r.Json)[-1].code)" }
    } | Out-Null
Test-Call -Ref 'AC-15' -Request 'DELETE /sizes/{id} (ADMIN)' `
    -Why 'Admin deletes XS.' `
    -Method DELETE -Path "/sizes/$xsId" -Expect 204 -Token $admin | Out-Null
Test-Call -Ref 'AC-20' -Request 'GET /sizes/{id}/admin, deleted' `
    -Why 'The deleted size cannot be opened.' `
    -Method GET -Path "/sizes/$xsId/admin" -Expect 404 -Token $admin | Out-Null
