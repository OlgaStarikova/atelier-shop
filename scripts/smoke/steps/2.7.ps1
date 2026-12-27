# Smoke scenario for TZ step 2.7 (new arrivals, "you may also like"). Dot-sourced by run.ps1.
# Ref column: AC of docs/specs/2.7-new-and-recommended.md, or 'setup'.
# Not covered here: products older than new-days (AC-1, AC-5), query count (AC-23), concurrent
# requests (AC-20 to AC-22, AC-28), DB constraints (AC-24), Swagger (AC-25): automated tests.
# Saved as UTF-8 with BOM: Russian texts.

$admin = $script:AdminToken
$user = $script:UserToken

function Get-Slugs {
    param($Items)
    return @($Items | ForEach-Object { $_.slug }) -join ','
}

# --- setup: women > dresses, belts; women > outerwear > coats ---
$cat = @{}
foreach ($c in @(
        @{ slug = 's27-women'; parent = $null }, @{ slug = 's27-dresses'; parent = 's27-women' },
        @{ slug = 's27-belts'; parent = 's27-women' }, @{ slug = 's27-outerwear'; parent = 's27-women' },
        @{ slug = 's27-coats'; parent = 's27-outerwear' }, @{ slug = 's27-home'; parent = $null })) {
    $body = @{ slug = $c.slug; translations = @{ en = @{ name = $c.slug } } }
    if ($c.parent) { $body.parentId = $cat[$c.parent] }
    $cat[$c.slug] = (Test-Call -Ref 'setup' -Request "POST /categories $($c.slug) (ADMIN)" `
        -Why "Creates a category, parent: $($c.parent)." `
        -Method POST -Path '/categories' -Token $admin -Expect 201 -Body $body).Json.id
}
$colorId = (Test-Call -Ref 'setup' -Request 'POST /colors (ADMIN)' `
    -Why 'Creates a color for the variants.' `
    -Method POST -Path '/colors' -Token $admin -Expect 201 `
    -Body @{ code = 's27-sand'; hex = '#D8C3A5'; translations = @{ en = @{ name = 'Sand' } } }).Json.id
$sizeId = @((Invoke-Api -Method GET -Path '/sizes').Json)[0].id
$ids = @{}
foreach ($p in @(
        @{ slug = 's27-dress'; ru = 'Платье'; cat = 's27-dresses'; stock = 1; publish = $true },
        @{ slug = 's27-dress-silk'; ru = 'Платье'; cat = 's27-dresses'; stock = 1; publish = $true },
        @{ slug = 's27-dress-old'; ru = 'Платье 1'; cat = 's27-dresses'; stock = 1; publish = $true },
        @{ slug = 's27-dress-new'; ru = 'Платье 2'; cat = 's27-dresses'; stock = 1; publish = $true },
        @{ slug = 's27-dress-sold'; ru = 'Платье 3'; cat = 's27-dresses'; stock = 0; publish = $true },
        @{ slug = 's27-belt'; ru = 'Пояс'; cat = 's27-belts'; stock = 1; publish = $true },
        @{ slug = 's27-coat'; ru = 'Пальто'; cat = 's27-coats'; stock = 1; publish = $true },
        @{ slug = 's27-napkin'; ru = 'Салфетка'; cat = 's27-home'; stock = 1; publish = $true },
        @{ slug = 's27-bag'; ru = 'Сумка'; cat = 's27-home'; stock = 1; publish = $false })) {
    $id = (Test-Call -Ref 'setup' -Request "POST /products $($p.slug) (ADMIN)" `
        -Why "Creates a product in $($p.cat), stock $($p.stock), published: $($p.publish)." `
        -Method POST -Path '/products' -Token $admin -Expect 201 -Body @{
            categoryId = $cat[$p.cat]; slug = $p.slug; basePrice = 89
            translations = @{
                en = @{ title = $p.slug; description = 'Text'; fabric = 'Linen' }
                ru = @{ title = $p.ru; description = 'Текст'; fabric = 'Лён' }
            }
        }).Json.id
    $ids[$p.slug] = $id
    Invoke-Api -Method POST -Path "/products/$id/variants" -Token $admin `
        -Body @{ sizeId = $sizeId; colorId = $colorId; stock = $p.stock } | Out-Null
    Add-Photo $id
    if ($p.publish) { Invoke-Api -Method POST -Path "/products/$id/publish" -Token $admin | Out-Null }
}
$dress = $ids['s27-dress']
Test-Call -Ref 'setup' -Request 'POST dress + silk dress (ADMIN)' `
    -Why 'The same model in two fabrics.' `
    -Method POST -Path "/products/$dress/group" -Token $admin -Expect 200 `
    -Body @{ productId = $ids['s27-dress-silk'] } | Out-Null

# --- new arrivals ---
Test-Call -Ref 'AC-3, AC-4' -Request 'GET /products/new?limit=7' `
    -Why 'Newest first; the draft bag is hidden, the two fabrics of the dress are one card.' `
    -Method GET -Path '/products/new?limit=7' -Expect 200 -Note 'silk dress last' -Check {
        param($r)
        $s = Get-Slugs $r.Json
        if ($s -ne 's27-napkin,s27-coat,s27-belt,s27-dress-sold,s27-dress-new,s27-dress-old,s27-dress-silk') { $s }
    } | Out-Null
Test-Call -Ref 'AC-2, AC-3' -Request 'GET /products/new?limit=4' `
    -Why 'Everything has just been published; the sold out dress stays, marked.' `
    -Method GET -Path '/products/new?limit=4' -Expect 200 -Note 'all new, 4th not available' -Check {
        param($r)
        $new = @($r.Json | ForEach-Object { $_.isNew }) -join ','
        $available = @($r.Json | ForEach-Object { $_.available }) -join ','
        if ($new -ne 'True,True,True,True') { $new }
        if ($available -ne 'True,True,True,False') { $available }
    } | Out-Null
Test-Call -Ref 'AC-2' -Request 'GET /products/s27-dress' `
    -Why 'The product page has the mark too.' `
    -Method GET -Path '/products/s27-dress' -Expect 200 -Note 'isNew true' -Check {
        param($r)
        if ($r.Json.isNew -ne $true) { "$($r.Json.isNew)" }
    } | Out-Null
foreach ($limit in 0, 25) {
    Test-Call -Ref 'AC-6' -Request "GET /products/new?limit=$limit" -Why 'The limit is 1 to 24.' `
        -Method GET -Path "/products/new?limit=$limit" -Expect 400 | Out-Null
    Test-Call -Ref 'AC-6' -Request "GET recommendations?limit=$limit" -Why 'The same limit.' `
        -Method GET -Path "/products/s27-dress/recommendations?limit=$limit" -Expect 400 | Out-Null
}
foreach ($lang in 'en', 'ru') {
    Test-Call -Ref 'AC-7' -Request "POST /products slug new, lang=$lang (ADMIN)" `
        -Why 'The address /products/new is taken by the list.' `
        -Method POST -Path "/products?lang=$lang" -Token $admin -Expect 400 -Note 'field slug' -Body @{
            categoryId = $cat['s27-home']; slug = 'new'; basePrice = 10
            translations = @{ en = @{ title = 'New'; description = 'Text'; fabric = 'Linen' } }
        } -Check {
            param($r)
            if ($r.Json.errors[0].field -ne 'slug') { 'other field' }
        } | Out-Null
}

# --- the block without a list ---
Test-Call -Ref 'AC-8, AC-10' -Request 'GET recommendations of the dress, no list' `
    -Why 'Other dresses, then belts and coats; no silk version, sold out dress or home goods.' `
    -Method GET -Path '/products/s27-dress/recommendations' -Expect 200 `
    -Note 'new, old, coat, belt' -Check {
        param($r)
        $s = Get-Slugs $r.Json
        if ($s -ne 's27-dress-new,s27-dress-old,s27-coat,s27-belt') { $s }
    } | Out-Null
Test-Call -Ref 'AC-9, AC-13' -Request 'GET recommendations of the napkin' `
    -Why 'A root category has no siblings and nothing else in it.' `
    -Method GET -Path '/products/s27-napkin/recommendations' -Expect 200 -Note 'empty' -Check {
        param($r)
        if ($r.Text -ne '[]') { $r.Text }
    } | Out-Null
Test-Call -Ref 'AC-13' -Request 'GET recommendations of a draft' `
    -Why 'A draft has no page.' `
    -Method GET -Path '/products/s27-bag/recommendations' -Expect 404 | Out-Null

# --- saving the list ---
$path = "/products/$dress/recommendations"
Test-Call -Ref 'AC-17' -Request 'PUT recommendations without token' -Why 'Saving needs a login.' `
    -Method PUT -Path $path -Expect 401 -Body @{ productIds = @() } | Out-Null
Test-Call -Ref 'AC-17' -Request 'PUT recommendations (USER)' -Why 'A customer cannot pick products.' `
    -Method PUT -Path $path -Token $user -Expect 403 -Body @{ productIds = @() } | Out-Null
Test-Call -Ref 'AC-17' -Request 'PUT recommendations of an unknown product' -Why 'Wrong path.' `
    -Method PUT -Path '/products/999999/recommendations' -Token $admin -Expect 404 `
    -Body @{ productIds = @() } | Out-Null
$saved = Test-Call -Ref 'AC-15' -Request 'PUT napkin, bag (draft), belt (ADMIN)' `
    -Why 'The designer picks what goes with the dress; a draft can be picked in advance.' `
    -Method PUT -Path $path -Token $admin -Expect 200 -Note 'the same order' `
    -Body @{ productIds = @($ids['s27-napkin'], $ids['s27-bag'], $ids['s27-belt']) } -Check {
        param($r)
        $s = Get-Slugs $r.Json.recommendations
        if ($s -ne 's27-napkin,s27-bag,s27-belt') { $s }
    }
$tooMany = 1..25
foreach ($case in @(
        @{ name = 'no productIds'; body = @{} }, @{ name = '25 products'; body = @{ productIds = $tooMany } },
        @{ name = 'the dress itself'; body = @{ productIds = @($dress) } },
        @{ name = 'belt twice'; body = @{ productIds = @($ids['s27-belt'], $ids['s27-belt']) } },
        @{ name = 'unknown product'; body = @{ productIds = @(999999) } })) {
    Test-Call -Ref 'AC-16' -Request "PUT $($case.name), lang=ru (ADMIN)" `
        -Why 'A wrong list is rejected with a Russian text.' `
        -Method PUT -Path "${path}?lang=ru" -Token $admin -Expect 400 -Body $case.body | Out-Null
}
$block = Test-Call -Ref 'AC-8, AC-14, AC-16, AC-18' -Request 'GET recommendations?lang=ru, with the list' `
    -Why 'The errors changed nothing: picked first, without the draft, then the category; Russian.' `
    -Method GET -Path '/products/s27-dress/recommendations?lang=ru' -Expect 200 `
    -Note 'napkin, belt, new, old, coat' -Check {
        param($r)
        $s = Get-Slugs $r.Json
        if ($s -ne 's27-napkin,s27-belt,s27-dress-new,s27-dress-old,s27-coat') { $s }
        if (@($r.Json)[0].title -ne 'Салфетка') { @($r.Json)[0].title }
    }
Invoke-Api -Method POST -Path "/products/$($ids['s27-bag'])/publish" -Token $admin | Out-Null
Test-Call -Ref 'AC-18, AC-9' -Request 'GET recommendations?limit=2 after publishing the bag' `
    -Why 'The bag takes its place; the limit cuts the rest.' `
    -Method GET -Path '/products/s27-dress/recommendations?limit=2' -Expect 200 -Note 'napkin, bag' -Check {
        param($r)
        $s = Get-Slugs $r.Json
        if ($s -ne 's27-napkin,s27-bag') { $s }
    } | Out-Null
Test-Call -Ref 'AC-12' -Request 'GET /products/{id}/admin silk dress (ADMIN)' `
    -Why 'The list is not shared with other fabrics.' `
    -Method GET -Path "/products/$($ids['s27-dress-silk'])/admin" -Token $admin -Expect 200 `
    -Note 'empty recommendations' -Check {
        param($r)
        if ($r.Text -notmatch '"recommendations":\[\]') { 'not empty' }
    } | Out-Null
Test-Call -Ref 'AC-19' -Request 'DELETE /products/{id} belt (ADMIN)' `
    -Why 'A deleted product leaves the lists.' `
    -Method DELETE -Path "/products/$($ids['s27-belt'])" -Token $admin -Expect 204 | Out-Null
Test-Call -Ref 'AC-19' -Request 'GET /products/{id}/admin dress after that' `
    -Why 'The belt is gone, the rest keeps its order.' `
    -Method GET -Path "/products/$dress/admin" -Token $admin -Expect 200 -Note 'napkin, bag' -Check {
        param($r)
        $s = Get-Slugs $r.Json.recommendations
        if ($s -ne 's27-napkin,s27-bag') { $s }
    } | Out-Null
Test-Call -Ref 'AC-15' -Request 'PUT empty list (ADMIN)' -Why 'Removes all picked products.' `
    -Method PUT -Path $path -Token $admin -Expect 200 -Note 'empty recommendations' `
    -Body '{"productIds": []}' -Check {
        param($r)
        if ($r.Text -notmatch '"recommendations":\[\]') { 'not empty' }
    } | Out-Null

# for the human check (AC-27): the block with a list, and the admin's response
[System.IO.File]::WriteAllText((Join-Path $script:WorkDir 'block-2.7.json'), $block.Text, $script:Utf8)
[System.IO.File]::WriteAllText((Join-Path $script:WorkDir 'admin-2.7.json'), $saved.Text, $script:Utf8)
