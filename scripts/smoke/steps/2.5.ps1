# Smoke scenario for TZ step 2.5 (product variants). Dot-sourced by run.ps1.
# Ref column: AC of docs/specs/2.5-product-variants.md, or 'setup'.
# Not covered here: DB constraints (AC-1), old products without variants (AC-8), query count
# (AC-9), concurrent requests (AC-16, AC-23 to AC-25, AC-29): integration and unit tests.

$admin = $script:AdminToken
$user = $script:UserToken

function New-Variant {
    param($SizeId, $ColorId, [int]$Stock, [string]$Sku)
    $body = @{ sizeId = $SizeId; colorId = $ColorId; stock = $Stock }
    if ($Sku) { $body.sku = $Sku }
    return $body
}

# --- setup ---
$allSizes = @((Invoke-Api -Method GET -Path '/sizes').Json)
$smallId = ($allSizes | Where-Object { $_.code -eq 'S' }).id
$mediumId = ($allSizes | Where-Object { $_.code -eq 'M' }).id
$largeId = ($allSizes | Where-Object { $_.code -eq 'L' }).id
$sand = (Test-Call -Ref 'setup' -Request 'POST /colors s25-sand (ADMIN)' `
    -Why 'Creates the first color of the product.' `
    -Method POST -Path '/colors' -Token $admin -Expect 201 -Body @{
        code = 's25-sand'; hex = '#D8C3A5'; sortOrder = 10
        translations = @{ en = @{ name = 'Sand' }; ru = @{ name = 'Pesochny' } } }).Json.id
$black = (Test-Call -Ref 'setup' -Request 'POST /colors s25-black (ADMIN)' `
    -Why 'Creates the second color; it goes after sand.' `
    -Method POST -Path '/colors' -Token $admin -Expect 201 -Body @{
        code = 's25-black'; hex = '#000000'; sortOrder = 20
        translations = @{ en = @{ name = 'Black' } } }).Json.id
$categoryBody = @{ slug = 's25-dresses'; translations = @{ en = @{ name = 'Dresses' } } }
$categoryId = (Test-Call -Ref 'setup' -Request 'POST /categories (ADMIN)' `
    -Why 'Creates the category of the product.' `
    -Method POST -Path '/categories' -Token $admin -Expect 201 -Body $categoryBody).Json.id
$productBody = @{
    categoryId = $categoryId; slug = 's25-dress'; basePrice = 89.00
    translations = @{ en = @{ title = 'Dress'; description = 'Loose fit'; fabric = '100% linen' } }
}
$productId = (Test-Call -Ref 'setup' -Request 'POST /products, in stock only (ADMIN)' `
    -Why 'Creates a draft that is not made to order: only ready pieces are sold.' `
    -Method POST -Path '/products' -Token $admin -Expect 201 -Body $productBody).Json.id
$path = "/products/$productId/variants"

# --- publishing and access ---
Test-Call -Ref 'AC-19' -Request 'POST /products/{id}/publish without variants' `
    -Why 'Admin publishes a product with no sizes and colors: there is nothing to buy.' `
    -Method POST -Path "/products/$productId/publish" -Token $admin -Expect 409 | Out-Null
Test-Call -Ref 'AC-18' -Request 'POST variant without token' `
    -Why 'A valid variant with no login.' `
    -Method POST -Path $path -Expect 401 -Body (New-Variant $mediumId $sand 1) | Out-Null
Test-Call -Ref 'AC-18' -Request 'POST variant (USER)' `
    -Why 'The same body from a customer: only ADMIN edits variants.' `
    -Method POST -Path $path -Token $user -Expect 403 -Body (New-Variant $mediumId $sand 1) | Out-Null

# --- create ---
$ready = (Test-Call -Ref 'AC-10' -Request 'POST variant M sand, stock 2 (ADMIN)' `
    -Why 'Admin adds a variant with two ready pieces.' `
    -Method POST -Path $path -Token $admin -Expect 201 -Note 'codes, stock and SKU' `
    -Body (New-Variant $mediumId $sand 2 'S25-SAND-M') -Check {
        param($r)
        $j = $r.Json
        if ($j.sizeCode -ne 'M' -or $j.colorCode -ne 's25-sand') { "$($j.sizeCode) $($j.colorCode)" }
        if ($j.stock -ne 2 -or $j.sku -ne 'S25-SAND-M') { "$($j.stock) $($j.sku)" }
    }).Json.id
$soldOut = (Test-Call -Ref 'AC-10' -Request 'POST variant S black, stock 0 (ADMIN)' `
    -Why 'Admin adds a sold out variant.' `
    -Method POST -Path $path -Token $admin -Expect 201 -Body (New-Variant $smallId $black 0)).Json.id
Test-Call -Ref 'AC-11' -Request 'POST variant with stock -1 and no size' `
    -Why 'Both mistakes are named.' `
    -Method POST -Path $path -Token $admin -Expect 400 -Note 'errors: sizeId, stock' `
    -Body @{ colorId = $sand; stock = -1 } -Check {
        param($r)
        $f = @($r.Json.errors | ForEach-Object { $_.field } | Sort-Object) -join ','
        if ($f -ne 'sizeId,stock') { "fields: $f" }
    } | Out-Null
Test-Call -Ref 'AC-12' -Request 'POST variant with an unknown color' `
    -Why 'An unknown id in the body is 400.' `
    -Method POST -Path $path -Token $admin -Expect 400 -Body (New-Variant $mediumId 999999 1) | Out-Null
Test-Call -Ref 'AC-13' -Request 'POST variant to an unknown product' `
    -Why 'An unknown id in the path is 404.' `
    -Method POST -Path '/products/999999/variants' -Token $admin -Expect 404 `
    -Body (New-Variant $mediumId $sand 1) | Out-Null
Test-Call -Ref 'AC-14' -Request 'POST variant M sand again' `
    -Why 'The product already has this size and color.' `
    -Method POST -Path $path -Token $admin -Expect 409 -Body (New-Variant $mediumId $sand 1) | Out-Null
Test-Call -Ref 'AC-15' -Request 'POST variant with a taken SKU' `
    -Why 'One SKU for two variants.' `
    -Method POST -Path $path -Token $admin -Expect 409 `
    -Body (New-Variant $largeId $sand 1 'S25-SAND-M') | Out-Null

# --- what the customer sees ---
Add-Photo $productId
Test-Call -Ref 'AC-19' -Request 'POST /products/{id}/publish with variants' `
    -Why 'Now the product can be published.' `
    -Method POST -Path "/products/$productId/publish" -Token $admin -Expect 200 | Out-Null
$card = Test-Call -Ref 'AC-2, AC-3, AC-7' -Request 'GET /products/s25-dress' `
    -Why 'A visitor opens the page: M sand can be bought, S black is shown as sold out.' `
    -Method GET -Path '/products/s25-dress' -Expect 200 `
    -Note 'sand then black, S then M, no stock and SKU' -Check {
        param($r)
        $j = $r.Json
        $v = @($j.variants)
        if ($j.available -ne $true) { 'product is not available' }
        if ((@($j.colors | ForEach-Object { $_.code }) -join ',') -ne 's25-sand,s25-black') { 'colors' }
        if ((@($j.sizes | ForEach-Object { $_.code }) -join ',') -ne 'S,M') { 'sizes' }
        if ($v.Count -ne 2) { "variants: $($v.Count)" }
        if ($v[0].inStock -ne $true -or $v[0].available -ne $true) { 'M sand is not in stock' }
        if ($v[1].inStock -ne $false -or $v[1].available -ne $false) { 'S black is not sold out' }
        if ($v[0].price -ne 89) { "price: $($v[0].price)" }
        if ($r.Text -match '"(stock|sku)"') { 'stock or SKU is public' }
    }
Test-Call -Ref 'AC-6' -Request 'GET /products?lang=ru' `
    -Why 'The list shows the colors in the request language, sold out ones too.' `
    -Method GET -Path '/products?lang=ru' -Expect 200 -Note 'Pesochny, Black' -Check {
        param($r)
        $item = $r.Json.content | Where-Object { $_.slug -eq 's25-dress' }
        $names = @($item.colors | ForEach-Object { $_.name }) -join ','
        if ($names -ne 'Pesochny,Black') { "colors: $names" }
        if ($item.available -ne $true) { 'not available' }
    } | Out-Null

# --- change ---
Test-Call -Ref 'AC-17' -Request 'PUT variant M sand with size L' `
    -Why 'Admin tries to turn M into L: it could be in a cart already.' `
    -Method PUT -Path "$path/$ready" -Token $admin -Expect 409 `
    -Body (New-Variant $largeId $sand 2) | Out-Null
Test-Call -Ref 'AC-10' -Request 'PUT variant M sand, stock 0, no SKU (ADMIN)' `
    -Why 'The last pieces are gone; a missing SKU is cleared.' `
    -Method PUT -Path "$path/$ready" -Token $admin -Expect 200 -Note 'stock 0, sku null' `
    -Body (New-Variant $mediumId $sand 0) -Check {
        param($r)
        if ($r.Json.stock -ne 0 -or $null -ne $r.Json.sku) { "$($r.Json.stock) $($r.Json.sku)" }
    } | Out-Null
Test-Call -Ref 'AC-5' -Request 'GET /products/s25-dress, all sold out' `
    -Why 'A sold out product still opens.' `
    -Method GET -Path '/products/s25-dress' -Expect 200 -Note 'available false' -Check {
        param($r)
        if ($r.Json.available -ne $false) { 'still available' }
    } | Out-Null
$productBody.madeToOrder = $true
$productBody.productionDaysMin = 7
$productBody.productionDaysMax = 14
Test-Call -Ref 'setup' -Request 'PUT /products/{id} made to order (ADMIN)' `
    -Why 'Admin allows sewing to order, 7 to 14 days.' `
    -Method PUT -Path "/products/$productId" -Token $admin -Expect 200 -Body $productBody | Out-Null
Test-Call -Ref 'AC-4' -Request 'GET /products/s25-dress, made to order' `
    -Why 'Nothing in stock, but both variants can be ordered.' `
    -Method GET -Path '/products/s25-dress' -Expect 200 -Note 'inStock false, available true' -Check {
        param($r)
        foreach ($v in @($r.Json.variants)) {
            if ($v.inStock -ne $false -or $v.available -ne $true) { "variant $($v.id)" }
        }
    } | Out-Null

# --- delete ---
Test-Call -Ref 'AC-22' -Request 'DELETE /colors/{id} used by a variant' `
    -Why 'Admin deletes a color that the product has.' `
    -Method DELETE -Path "/colors/$sand" -Token $admin -Expect 409 | Out-Null
Test-Call -Ref 'AC-22' -Request 'DELETE /sizes/{id} used by a variant' `
    -Why 'Admin deletes a size that the product has.' `
    -Method DELETE -Path "/sizes/$smallId" -Token $admin -Expect 409 | Out-Null
Test-Call -Ref 'AC-20' -Request 'DELETE variant M sand' `
    -Why 'One variant is left, so the product stays published.' `
    -Method DELETE -Path "$path/$ready" -Token $admin -Expect 204 | Out-Null
Test-Call -Ref 'AC-20' -Request 'GET /products/s25-dress, one variant' `
    -Why 'The page is still there.' `
    -Method GET -Path '/products/s25-dress' -Expect 200 | Out-Null
Test-Call -Ref 'AC-22' -Request 'DELETE /colors/{id}, no longer used' `
    -Why 'The color is free now.' `
    -Method DELETE -Path "/colors/$sand" -Token $admin -Expect 204 | Out-Null
Test-Call -Ref 'AC-20' -Request 'DELETE the last variant' `
    -Why 'Deleting the last variant also unpublishes the product.' `
    -Method DELETE -Path "$path/$soldOut" -Token $admin -Expect 204 | Out-Null
Test-Call -Ref 'AC-20' -Request 'GET /products/s25-dress, no variants' `
    -Why 'The product has left the catalog.' `
    -Method GET -Path '/products/s25-dress' -Expect 404 | Out-Null
Test-Call -Ref 'AC-20' -Request 'GET /products/{id}/admin (ADMIN)' `
    -Why 'Admin sees a draft that keeps its first publication date.' `
    -Method GET -Path "/products/$productId/admin" -Token $admin -Expect 200 `
    -Note 'published false, publishedAt set' -Check {
        param($r)
        if ($r.Json.published -ne $false) { 'still published' }
        if (-not $r.Json.publishedAt) { 'publishedAt is gone' }
        if (@($r.Json.variants).Count -ne 0) { 'variants are not empty' }
    } | Out-Null

# for the human check (AC-28): the page with one ready and one sold out variant
[System.IO.File]::WriteAllText((Join-Path $script:WorkDir 'card-2.5.json'), $card.Text, $script:Utf8)
