# Smoke scenario for TZ step 2.3 (products). Dot-sourced by run.ps1.
# Ref column: TZ item (2.3.x), a check of the step (check), a CLAUDE.md convention (CLAUDE.md),
# or 'not in TZ' for a check the TZ does not state (a fail there is a gap, not a code bug).
# Not covered here: "no N+1" (counted by ProductIntegrationTests); publish without a default
# translation (create already requires it, 400); variants themselves (2.5.ps1).

$admin = $script:AdminToken
$user = $script:UserToken

function New-Product {
    param([long]$CategoryId, [string]$Slug, [hashtable]$Extra = @{}, [hashtable]$Translations)
    if (-not $Translations) {
        $Translations = @{
            en = @{ title = "Linen dress $Slug"; description = 'Loose fit'; fabric = '100% linen' }
            ru = @{ title = "Lnyanoe plate $Slug"; description = 'Svobodny kroy'; fabric = '100% len' }
        }
    }
    $body = @{ categoryId = $CategoryId; slug = $Slug; basePrice = 89.00; translations = $Translations }
    foreach ($key in $Extra.Keys) { $body[$key] = $Extra[$key] }
    return $body
}

# --- categories for the scenario ---
$root = Test-Call -Ref 'setup' -Request 'POST /categories root (ADMIN)' `
    -Why 'Creates root category s23-women; it gets a child next, so later a product cannot go into it.' `
    -Method POST -Path '/categories' -Token $admin -Expect 201 `
    -Body @{ slug = 's23-women'; translations = @{ en = @{ name = 'Women' } } }
$rootId = $root.Json.id
$leaf = Test-Call -Ref 'setup' -Request 'POST /categories leaf under root (ADMIN)' `
    -Why 'Creates leaf s23-dresses under s23-women, made to order allowed: the home of product A.' `
    -Method POST -Path '/categories' -Token $admin -Expect 201 `
    -Body @{ parentId = $rootId; slug = 's23-dresses'; translations = @{ en = @{ name = 'Dresses' } } }
$leafId = $leaf.Json.id
$stock = Test-Call -Ref 'setup' -Request 'POST /categories made to order off (ADMIN)' `
    -Why 'Creates root s23-stock-only with madeToOrderAllowed=false: a category that sells from stock only.' `
    -Method POST -Path '/categories' -Token $admin -Expect 201 -Body @{
        slug = 's23-stock-only'; madeToOrderAllowed = $false
        translations = @{ en = @{ name = 'Stock only' } }
    }
$stockId = $stock.Json.id

# --- access ---
$dressA = @{ madeToOrder = $true; productionDaysMin = 7; productionDaysMax = 14
    customSizeAllowed = $true; customSizeSurcharge = 20.00 }
Test-Call -Ref 'not in TZ' -Request 'POST /products without token' `
    -Why 'A valid product body with no Authorization header: writing must require a login.' `
    -Method POST -Path '/products' -Expect 401 -Body (New-Product $leafId 's23-a' $dressA) | Out-Null
Test-Call -Ref 'check' -Request 'POST /products (USER)' `
    -Why 'The same body from a logged-in customer: only ADMIN may create products.' `
    -Method POST -Path '/products' -Token $user -Expect 403 `
    -Body (New-Product $leafId 's23-a' $dressA) | Out-Null

# --- create a draft ---
$a = Test-Call -Ref '2.3.4, 2.3.7' -Request 'POST /products A: made to order, custom size (ADMIN)' `
    -Why 'Creates A (en+ru, 89 EUR, made to order 7-14 days, custom size +20 EUR); a new product must be a draft.' `
    -Method POST -Path '/products' -Token $admin -Expect 201 -Note 'draft, publishedAt null' `
    -Body (New-Product $leafId 's23-a' $dressA) -Check {
        param($r)
        if ($r.Json.published -ne $false) { 'published is not false' }
        if ($null -ne $r.Json.publishedAt) { 'publishedAt is set' }
    }
$aId = $a.Json.id
Test-Call -Ref 'check' -Request 'GET /products/{id}/admin A (USER)' `
    -Why 'A customer opens the admin view of A: it shows drafts and settings, so ADMIN only.' `
    -Method GET -Path "/products/$aId/admin" -Token $user -Expect 403 | Out-Null
Test-Call -Ref 'check' -Request 'GET /products/s23-a, draft, no token' `
    -Why 'A visitor opens the card of draft A: a draft must not be visible publicly.' `
    -Method GET -Path '/products/s23-a' -Expect 404 | Out-Null
Test-Call -Ref 'check' -Request 'GET /products, draft, no token' `
    -Why 'A visitor opens the catalogue list: draft A must not be in it.' `
    -Method GET -Path '/products' -Expect 200 -Note 'A not in the list' -Check {
        param($r)
        if (@($r.Json.content | Where-Object { $_.slug -eq 's23-a' }).Count -gt 0) { 'A is listed' }
    } | Out-Null

# --- a variant: publishing needs one from step 2.5 on ---
$color = Test-Call -Ref 'setup' -Request 'POST /colors (ADMIN)' `
    -Why 'Creates color s23-sand for the variants of A and B.' `
    -Method POST -Path '/colors' -Token $admin -Expect 201 `
    -Body @{ code = 's23-sand'; hex = '#D8C3A5'; translations = @{ en = @{ name = 'Sand' } } }
$sizeId = @((Invoke-Api -Method GET -Path '/sizes').Json)[0].id
$variantBody = @{ sizeId = $sizeId; colorId = $color.Json.id; stock = 1 }
Test-Call -Ref 'setup' -Request 'POST /products/{id}/variants A (ADMIN)' `
    -Why 'Gives A one variant: a product without variants cannot be published.' `
    -Method POST -Path "/products/$aId/variants" -Token $admin -Expect 201 `
    -Body $variantBody | Out-Null

Add-Photo $aId

# --- publish ---
Test-Call -Ref 'check' -Request 'POST /products/{id}/publish A (USER)' `
    -Why 'A customer tries to publish A: publication is an admin action.' `
    -Method POST -Path "/products/$aId/publish" -Token $user -Expect 403 | Out-Null
$published = Test-Call -Ref '2.3.4' -Request 'POST /products/{id}/publish A (ADMIN)' `
    -Why 'Admin publishes A: it becomes visible and gets the first publication date (base for "New in").' `
    -Method POST -Path "/products/$aId/publish" -Token $admin -Expect 200 `
    -Note 'published, publishedAt set' -Check {
        param($r)
        if ($r.Json.published -ne $true) { 'published is not true' }
        if ($null -eq $r.Json.publishedAt) { 'publishedAt is null' }
    }
$firstPublishedAt = $published.Json.publishedAt

Test-Call -Ref '2.3.2, 2.3.3, 2.3.6' -Request 'GET /products/s23-a, no token' `
    -Why 'A visitor opens the card of A: days as numbers, "from" price = 89 + 20, custom days fall back to standard ones, category path.' `
    -Method GET -Path '/products/s23-a' -Expect 200 `
    -Note 'madeToOrder, days 7-14, priceFrom 109, 2 breadcrumbs' -Check {
        param($r)
        $j = $r.Json
        if ($j.madeToOrder -ne $true) { 'madeToOrder is not true' }
        if ((Get-Field $j 'productionDays.min') -ne 7 -or (Get-Field $j 'productionDays.max') -ne 14) {
            'productionDays is not 7-14'
        }
        if ($null -eq $j.dispatchDays) { 'dispatchDays is missing' }
        if ((Get-Field $j 'customSize.allowed') -ne $true) { 'customSize.allowed is not true' }
        if ([decimal](Get-Field $j 'customSize.priceFrom') -ne 109) { 'customSize.priceFrom is not 109' }
        if ((Get-Field $j 'customSize.productionDays.min') -ne 7) {
            'customSize.productionDays is not the standard 7-14'
        }
        if (@($j.breadcrumbs).Count -ne 2) { "breadcrumbs: $(@($j.breadcrumbs).Count), not 2" }
    } | Out-Null
Test-Call -Ref 'check' -Request 'GET /products/s23-a?lang=ru' `
    -Why 'The same card in Russian: texts come in the requested language.' `
    -Method GET -Path '/products/s23-a?lang=ru' -Expect 200 -Note 'ru title' -Check {
        param($r)
        if ($r.Json.title -ne 'Lnyanoe plate s23-a') { "title: $($r.Json.title)" }
    } | Out-Null

# --- B: en only, in a category with made to order off ---
$enOnly = @{ en = @{ title = 'Linen shirt s23-b'; description = 'Loose fit'; fabric = '100% linen' } }
$b = Test-Call -Ref 'setup' -Request 'POST /products B: en only, stock-only category (ADMIN)' `
    -Why 'Creates B with English text only, made to order + custom size asked, in s23-stock-only.' `
    -Method POST -Path '/products' -Token $admin -Expect 201 `
    -Body (New-Product $stockId 's23-b' $dressA $enOnly)
$bId = $b.Json.id
Test-Call -Ref 'setup' -Request 'POST /products/{id}/variants B (ADMIN)' `
    -Why 'Gives B one variant so that it can be published.' `
    -Method POST -Path "/products/$bId/variants" -Token $admin -Expect 201 `
    -Body $variantBody | Out-Null
Add-Photo $bId
Test-Call -Ref 'setup' -Request 'POST /products/{id}/publish B (ADMIN)' `
    -Why 'Publishes B so the public card and the list can show it.' `
    -Method POST -Path "/products/$bId/publish" -Token $admin -Expect 200 | Out-Null
Test-Call -Ref 'check' -Request 'GET /products/s23-b?lang=ru, no ru text' `
    -Why 'Card of B in Russian: no ru text, so English is shown; the category blocks made to order, so neither it nor custom size is offered.' `
    -Method GET -Path '/products/s23-b?lang=ru' -Expect 200 `
    -Note 'en title (fallback), madeToOrder false, customSize.allowed false' -Check {
        param($r)
        $j = $r.Json
        if ($j.title -ne 'Linen shirt s23-b') { "title: $($j.title)" }
        if ($j.madeToOrder -ne $false) { 'madeToOrder is not false' }
        if ((Get-Field $j 'customSize.allowed') -ne $false) { 'customSize.allowed is not false' }
        if ($null -ne $j.productionDays) { 'productionDays is set' }
    } | Out-Null
Test-Call -Ref '2.3.7' -Request 'GET /products/{id}/admin B (ADMIN)' `
    -Why 'Admin view of B: shows the own setting of the product, the effective one, and which category blocks it.' `
    -Method GET -Path "/products/$bId/admin" -Token $admin -Expect 200 `
    -Note 'own true, effective false, blocked by s23-stock-only' -Check {
        param($r)
        $j = $r.Json
        if ($j.madeToOrder -ne $true) { 'madeToOrder (own) is not true' }
        if ($j.madeToOrderEffective -ne $false) { 'madeToOrderEffective is not false' }
        if (@($j.madeToOrderBlockedBy | Where-Object { $_.slug -eq 's23-stock-only' }).Count -ne 1) {
            'madeToOrderBlockedBy does not name s23-stock-only'
        }
    } | Out-Null
Test-Call -Ref '2.3.6' -Request 'GET /products, no token' `
    -Why 'Catalogue list with defaults: page size 20, the later published B comes before A.' `
    -Method GET -Path '/products' -Expect 200 -Note 'size 20, B before A (newest first)' -Check {
        param($r)
        $slugs = @($r.Json.content | ForEach-Object { $_.slug })
        if ($r.Json.size -ne 20) { "size: $($r.Json.size)" }
        $ia = [array]::IndexOf($slugs, 's23-a'); $ib = [array]::IndexOf($slugs, 's23-b')
        if ($ia -lt 0 -or $ib -lt 0) { 'A or B is not listed' }
        elseif ($ib -gt $ia) { 'A is listed before B' }
    } | Out-Null

# --- unpublish and publish again ---
Test-Call -Ref '2.3.4' -Request 'POST /products/{id}/unpublish A (ADMIN)' `
    -Why 'Admin hides A: it leaves the catalogue, but the first publication date stays.' `
    -Method POST -Path "/products/$aId/unpublish" -Token $admin -Expect 200 `
    -Note 'publishedAt kept' -Check {
        param($r)
        if ($r.Json.published -ne $false) { 'published is not false' }
        if ($r.Json.publishedAt -ne $firstPublishedAt) { 'publishedAt changed' }
    } | Out-Null
Test-Call -Ref 'check' -Request 'GET /products/s23-a, unpublished' `
    -Why 'A visitor opens the card of hidden A: it must be gone.' `
    -Method GET -Path '/products/s23-a' -Expect 404 | Out-Null
Test-Call -Ref '2.3.4' -Request 'POST /products/{id}/publish A again (ADMIN)' `
    -Why 'Admin publishes A again: the date is not reset, or a re-published item would jump to "New in".' `
    -Method POST -Path "/products/$aId/publish" -Token $admin -Expect 200 `
    -Note 'publishedAt = first date' -Check {
        param($r)
        if ($r.Json.publishedAt -ne $firstPublishedAt) { 'publishedAt changed' }
    } | Out-Null

# --- validation ---
Test-Call -Ref 'check' -Request 'POST /products basePrice -1' `
    -Why 'A product with a negative price must be rejected before it reaches the DB.' `
    -Method POST -Path '/products' -Token $admin -Expect 400 `
    -Body (New-Product $leafId 's23-bad' @{ basePrice = -1 }) | Out-Null
Test-Call -Ref 'check' -Request 'POST /products productionDays 14-7' `
    -Why 'Production days with min greater than max make no sense on the card.' `
    -Method POST -Path '/products' -Token $admin -Expect 400 -Body (New-Product $leafId 's23-bad' @{
        madeToOrder = $true; productionDaysMin = 14; productionDaysMax = 7 }) | Out-Null
Test-Call -Ref 'check' -Request 'POST /products madeToOrder without days' `
    -Why 'Made to order with no production days: the card could not say how long sewing takes.' `
    -Method POST -Path '/products' -Token $admin -Expect 400 `
    -Body (New-Product $leafId 's23-bad' @{ madeToOrder = $true }) | Out-Null
Test-Call -Ref 'CLAUDE.md' -Request 'POST /products unknown categoryId' `
    -Why 'An id that does not exist in the request body is a bad request (400), not 404.' `
    -Method POST -Path '/products' -Token $admin -Expect 400 -Body (New-Product 999999 's23-bad') | Out-Null

# --- conflicts (2.3.8) ---
Test-Call -Ref '2.3.8' -Request 'POST /products duplicate slug s23-a' `
    -Why 'A second product with the slug of A: the slug is the public URL and must be unique.' `
    -Method POST -Path '/products' -Token $admin -Expect 409 -Body (New-Product $leafId 's23-a') | Out-Null
Test-Call -Ref '2.3.8' -Request 'POST /products into a category with children' `
    -Why 'A product into s23-women, which has a subcategory: products live only in leaf categories.' `
    -Method POST -Path '/products' -Token $admin -Expect 409 -Body (New-Product $rootId 's23-c') | Out-Null
Test-Call -Ref '2.3.8' -Request 'POST /categories child of a category with products' `
    -Why 'A subcategory under s23-dresses, which holds A: it would stop being a leaf.' `
    -Method POST -Path '/categories' -Token $admin -Expect 409 -Body @{
        parentId = $leafId; slug = 's23-maxi'; translations = @{ en = @{ name = 'Maxi' } } } | Out-Null
Test-Call -Ref '2.3.8' -Request 'DELETE /categories/{id} with products' `
    -Why 'Deleting s23-dresses while A is in it would leave A without a category.' `
    -Method DELETE -Path "/categories/$leafId" -Token $admin -Expect 409 | Out-Null

# --- not found ---
Test-Call -Ref 'check' -Request 'GET /products/no-such-product' `
    -Why 'A visitor opens a card by a slug that never existed.' `
    -Method GET -Path '/products/no-such-product' -Expect 404 | Out-Null
Test-Call -Ref 'CLAUDE.md' -Request 'GET /products/999999/admin (ADMIN)' `
    -Why 'Admin opens a product id that does not exist: unknown id in the path is 404.' `
    -Method GET -Path '/products/999999/admin' -Token $admin -Expect 404 | Out-Null
Test-Call -Ref 'CLAUDE.md' -Request 'PUT /products/999999 (ADMIN)' `
    -Why 'Admin saves a valid body to a product id that does not exist: 404, and nothing is created.' `
    -Method PUT -Path '/products/999999' -Token $admin -Expect 404 `
    -Body (New-Product $leafId 's23-z') | Out-Null

# --- move to another category (2.3.9) ---
Test-Call -Ref '2.3.9' -Request 'PUT /products/{id} A into s23-stock-only (ADMIN)' `
    -Why 'Admin moves A into the stock-only category: effective made to order must switch off at once; publication must not change.' `
    -Method PUT -Path "/products/$aId" -Token $admin -Expect 200 -Note 'madeToOrderEffective false' `
    -Body (New-Product $stockId 's23-a' $dressA) -Check {
        param($r)
        if ($r.Json.madeToOrderEffective -ne $false) { 'madeToOrderEffective is not false' }
        if ($r.Json.published -ne $true) { 'PUT changed publication' }
    } | Out-Null
Test-Call -Ref '2.3.9' -Request 'GET /products/s23-a after the move' `
    -Why 'The public card of A after the move no longer offers made to order.' `
    -Method GET -Path '/products/s23-a' -Expect 200 -Note 'madeToOrder false' -Check {
        param($r)
        if ($r.Json.madeToOrder -ne $false) { 'madeToOrder is not false' }
    } | Out-Null

# --- pagination bounds (2.3.6) ---
Test-Call -Ref '2.3.6' -Request 'GET /products?size=100' `
    -Why 'The largest allowed page size.' `
    -Method GET -Path '/products?size=100' -Expect 200 | Out-Null
Test-Call -Ref '2.3.6' -Request 'GET /products?size=101' `
    -Why 'One above the limit: protects the server from huge pages.' `
    -Method GET -Path '/products?size=101' -Expect 400 | Out-Null
Test-Call -Ref 'not in TZ' -Request 'GET /products?size=0' `
    -Why 'An empty page size makes no sense.' `
    -Method GET -Path '/products?size=0' -Expect 400 | Out-Null
Test-Call -Ref '2.3.6' -Request 'GET /products?page=10000' `
    -Why 'The last allowed page number: far beyond the data, so an empty page, not an error.' `
    -Method GET -Path '/products?page=10000' -Expect 200 -Note 'empty content' -Check {
        param($r)
        if (@($r.Json.content).Count -ne 0) { 'content is not empty' }
    } | Out-Null
Test-Call -Ref '2.3.6' -Request 'GET /products?page=10001' `
    -Why 'One above the limit: a huge page number would overflow the DB offset (500).' `
    -Method GET -Path '/products?page=10001' -Expect 400 | Out-Null
Test-Call -Ref 'not in TZ' -Request 'GET /products?page=-1' `
    -Why 'A negative page number.' `
    -Method GET -Path '/products?page=-1' -Expect 400 | Out-Null

# --- delete ---
Test-Call -Ref 'check' -Request 'DELETE /products/{id} A (USER)' `
    -Why 'A customer tries to delete A: ADMIN only.' `
    -Method DELETE -Path "/products/$aId" -Token $user -Expect 403 | Out-Null
Test-Call -Ref '2.3.7' -Request 'DELETE /products/{id} A (ADMIN)' `
    -Why 'Admin deletes A (soft delete: the row stays for future orders).' `
    -Method DELETE -Path "/products/$aId" -Token $admin -Expect 204 | Out-Null
Test-Call -Ref 'check' -Request 'GET /products/s23-a, deleted' `
    -Why 'A visitor opens the card of deleted A: it must be gone.' `
    -Method GET -Path '/products/s23-a' -Expect 404 | Out-Null
Test-Call -Ref 'check' -Request 'GET /products, deleted' `
    -Why 'The catalogue list no longer shows deleted A.' `
    -Method GET -Path '/products' -Expect 200 -Note 'A not in the list' -Check {
        param($r)
        if (@($r.Json.content | Where-Object { $_.slug -eq 's23-a' }).Count -gt 0) { 'A is listed' }
    } | Out-Null

# --- cleanup: the next scenario expects an empty color dictionary ---
Test-Call -Ref 'setup' -Request 'DELETE /products/{id} B (ADMIN)' `
    -Why 'Deletes B with its variant, so the color is no longer used.' `
    -Method DELETE -Path "/products/$bId" -Token $admin -Expect 204 | Out-Null
Test-Call -Ref 'setup' -Request 'DELETE /colors/{id} (ADMIN)' `
    -Why 'Deletes the color made for this scenario.' `
    -Method DELETE -Path "/colors/$($color.Json.id)" -Token $admin -Expect 204 | Out-Null
