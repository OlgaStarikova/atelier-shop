# Smoke scenario for TZ step 2.6 (the same model in other fabrics). Dot-sourced by run.ps1.
# Ref column: AC of docs/specs/2.6-product-groups.md, or 'setup'.
# Not covered here: updated_at, query count (AC-17), concurrent requests (AC-18 to AC-20,
# AC-25 to AC-27), the foreign key (AC-21): integration tests.

$admin = $script:AdminToken
$user = $script:UserToken

function Get-FabricSlugs {
    param($Response)
    return @($Response.Json.otherFabrics | ForEach-Object { $_.slug }) -join ','
}

# --- setup: linen, silk and cotton dresses of one model, a coat and its silk version ---
$categoryId = (Test-Call -Ref 'setup' -Request 'POST /categories (ADMIN)' `
    -Why 'Creates the category of the products.' `
    -Method POST -Path '/categories' -Token $admin -Expect 201 `
    -Body @{ slug = 's26-dresses'; translations = @{ en = @{ name = 'Dresses' } } }).Json.id
$colorId = (Test-Call -Ref 'setup' -Request 'POST /colors (ADMIN)' `
    -Why 'Creates a color for the variants.' `
    -Method POST -Path '/colors' -Token $admin -Expect 201 `
    -Body @{ code = 's26-sand'; hex = '#D8C3A5'; translations = @{ en = @{ name = 'Sand' } } }).Json.id
$sizeId = @((Invoke-Api -Method GET -Path '/sizes').Json)[0].id
$ids = @{}
foreach ($p in @(
        @{ slug = 's26-linen'; fabric = '100% linen'; price = 89; stock = 1; publish = $true },
        @{ slug = 's26-silk'; fabric = '100% silk'; price = 149; stock = 0; publish = $true },
        @{ slug = 's26-cotton'; fabric = '100% cotton'; price = 79; stock = 1; publish = $false },
        @{ slug = 's26-coat'; fabric = 'Wool'; price = 199; stock = 1; publish = $true },
        @{ slug = 's26-coat-silk'; fabric = 'Silk'; price = 249; stock = 1; publish = $true })) {
    $id = (Test-Call -Ref 'setup' -Request "POST /products $($p.slug) (ADMIN)" `
        -Why "Creates a product: $($p.fabric), stock $($p.stock), published: $($p.publish)." `
        -Method POST -Path '/products' -Token $admin -Expect 201 -Body @{
            categoryId = $categoryId; slug = $p.slug; basePrice = $p.price
            translations = @{ en = @{ title = $p.slug; description = 'Loose fit'; fabric = $p.fabric } }
        }).Json.id
    $ids[$p.slug] = $id
    Invoke-Api -Method POST -Path "/products/$id/variants" -Token $admin `
        -Body @{ sizeId = $sizeId; colorId = $colorId; stock = $p.stock } | Out-Null
    Add-Photo $id
    if ($p.publish) { Invoke-Api -Method POST -Path "/products/$id/publish" -Token $admin | Out-Null }
}
$linen = $ids['s26-linen']; $silk = $ids['s26-silk']; $cotton = $ids['s26-cotton']
$coat = $ids['s26-coat']; $coatSilk = $ids['s26-coat-silk']

# --- access and wrong input ---
Test-Call -Ref 'AC-7' -Request 'POST /products/{id}/group without token' `
    -Why 'Linking needs a login.' `
    -Method POST -Path "/products/$linen/group" -Expect 401 -Body @{ productId = $silk } | Out-Null
Test-Call -Ref 'AC-7' -Request 'POST /products/{id}/group (USER)' `
    -Why 'A customer cannot link products.' `
    -Method POST -Path "/products/$linen/group" -Token $user -Expect 403 `
    -Body @{ productId = $silk } | Out-Null
Test-Call -Ref 'AC-5' -Request 'POST group without productId' `
    -Why 'The other product is required.' `
    -Method POST -Path "/products/$linen/group" -Token $admin -Expect 400 -Body @{} | Out-Null
Test-Call -Ref 'AC-5' -Request 'POST group with itself' `
    -Why 'A product is not another fabric of itself.' `
    -Method POST -Path "/products/$linen/group" -Token $admin -Expect 400 `
    -Body @{ productId = $linen } | Out-Null
Test-Call -Ref 'AC-6' -Request 'DELETE group of a product without one' `
    -Why 'There is nothing to leave.' `
    -Method DELETE -Path "/products/$linen/group" -Token $admin -Expect 404 | Out-Null

# --- linking ---
Test-Call -Ref 'AC-1' -Request 'POST linen + silk (ADMIN)' `
    -Why 'The first link makes a group.' `
    -Method POST -Path "/products/$linen/group" -Token $admin -Expect 200 -Note 'silk' `
    -Body @{ productId = $silk } -Check {
        param($r)
        $s = Get-FabricSlugs $r
        if ($s -ne 's26-silk') { $s }
    } | Out-Null
Test-Call -Ref 'AC-2' -Request 'POST cotton + silk (ADMIN)' `
    -Why 'Cotton is linked to silk only, but sees linen too.' `
    -Method POST -Path "/products/$cotton/group" -Token $admin -Expect 200 -Note 'silk, linen' `
    -Body @{ productId = $silk } -Check {
        param($r)
        $s = Get-FabricSlugs $r
        if ($s -ne 's26-silk,s26-linen') { $s }
    } | Out-Null
Test-Call -Ref 'setup' -Request 'POST coat + silk coat (ADMIN)' `
    -Why 'Makes a second group.' `
    -Method POST -Path "/products/$coat/group" -Token $admin -Expect 200 `
    -Body @{ productId = $coatSilk } | Out-Null
Test-Call -Ref 'AC-4' -Request 'POST linen dress + coat' `
    -Why 'Two groups are never merged by accident.' `
    -Method POST -Path "/products/$linen/group" -Token $admin -Expect 409 `
    -Body @{ productId = $coat } | Out-Null

# --- what is shown ---
$card = Test-Call -Ref 'AC-12, AC-13, AC-15' -Request 'GET /products/s26-linen' `
    -Why 'A visitor sees the silk dress as sold out; the cotton draft is hidden.' `
    -Method GET -Path '/products/s26-linen' -Expect 200 -Note 'silk only, available false' -Check {
        param($r)
        $s = Get-FabricSlugs $r
        if ($s -ne 's26-silk') { $s }
        $o = @($r.Json.otherFabrics)[0]
        if ($o.available -ne $false -or $o.price -ne 149 -or $o.fabric -ne '100% silk') {
            "$($o.available) $($o.price) $($o.fabric)"
        }
    }
Test-Call -Ref 'AC-13' -Request 'GET /products/{id}/admin linen (ADMIN)' `
    -Why 'Admin sees the draft too.' `
    -Method GET -Path "/products/$linen/admin" -Token $admin -Expect 200 `
    -Note 'cotton (draft), silk' -Check {
        param($r)
        $s = Get-FabricSlugs $r
        if ($s -ne 's26-cotton,s26-silk') { $s }
        if (@($r.Json.otherFabrics)[0].published -ne $false) { 'cotton is published' }
    } | Out-Null

# --- leaving ---
Test-Call -Ref 'AC-8' -Request 'DELETE group of silk (ADMIN)' `
    -Why 'Silk leaves; linen and cotton stay linked.' `
    -Method DELETE -Path "/products/$silk/group" -Token $admin -Expect 204 | Out-Null
Test-Call -Ref 'AC-8' -Request 'GET /products/{id}/admin linen after that' `
    -Why 'Linen still sees cotton.' `
    -Method GET -Path "/products/$linen/admin" -Token $admin -Expect 200 -Note 'cotton' -Check {
        param($r)
        $s = Get-FabricSlugs $r
        if ($s -ne 's26-cotton') { $s }
    } | Out-Null
Test-Call -Ref 'AC-10' -Request 'DELETE /products/{id} cotton (ADMIN)' `
    -Why 'A deleted product leaves its group.' `
    -Method DELETE -Path "/products/$cotton" -Token $admin -Expect 204 | Out-Null
Test-Call -Ref 'AC-9, AC-10' -Request 'DELETE group of linen, now alone' `
    -Why 'A group of one is no group: there is nothing to leave.' `
    -Method DELETE -Path "/products/$linen/group" -Token $admin -Expect 404 | Out-Null
Test-Call -Ref 'AC-16' -Request 'GET /products/s26-linen, alone' `
    -Why 'The block disappears from the page.' `
    -Method GET -Path '/products/s26-linen' -Expect 200 -Note 'empty otherFabrics' -Check {
        param($r)
        if ($r.Text -notmatch '"otherFabrics":\[\]') { 'not empty' }
    } | Out-Null

# for the human check (AC-24): the page with another fabric
[System.IO.File]::WriteAllText((Join-Path $script:WorkDir 'card-2.6.json'), $card.Text, $script:Utf8)
