# Smoke scenario for TZ step 2.8 (photos). Dot-sourced by run.ps1.
# Ref column: AC of docs/specs/2.8-product-photos.md, or 'setup'.
# Not covered here: storage outage (AC-6, AC-16), concurrent requests (AC-7, AC-17 to AC-20),
# query count (AC-21), settings (AC-22), Swagger (AC-23): automated tests.

$admin = $script:AdminToken
$user = $script:UserToken

function Get-Ids {
    param($Items)
    return @($Items | ForEach-Object { $_.id }) -join ','
}

$jpeg = New-PhotoFile -Name 'dress.jpg' -Signature 0xFF, 0xD8, 0xFF
$png = New-PhotoFile -Name 'really-png.jpg' -Signature 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
$webp = New-PhotoFile -Name 'dress.webp' `
    -Signature ([Text.Encoding]::ASCII.GetBytes('RIFF1234WEBP'))
$text = New-PhotoFile -Name 'text.png' -Signature ([Text.Encoding]::ASCII.GetBytes('not a photo'))
$tooLarge = New-PhotoFile -Name 'large.jpg' -Signature 0xFF, 0xD8, 0xFF -Size (10MB + 1)

# --- setup ---
$catId = (Test-Call -Ref 'setup' -Request 'POST /categories (ADMIN)' -Why 'A category.' `
    -Method POST -Path '/categories' -Token $admin -Expect 201 `
    -Body @{ slug = 's28-dresses'; translations = @{ en = @{ name = 'Dresses' } } }).Json.id
$colors = @{}
foreach ($code in 's28-sand', 's28-black') {
    $colors[$code] = (Test-Call -Ref 'setup' -Request "POST /colors $code (ADMIN)" -Why 'A color.' `
        -Method POST -Path '/colors' -Token $admin -Expect 201 `
        -Body @{ code = $code; hex = '#101010'; translations = @{ en = @{ name = $code } } }).Json.id
}
$sand = $colors['s28-sand']; $black = $colors['s28-black']
$sizeId = @((Invoke-Api -Method GET -Path '/sizes').Json)[0].id
$id = (Test-Call -Ref 'setup' -Request 'POST /products (ADMIN)' -Why 'A draft without photos.' `
    -Method POST -Path '/products' -Token $admin -Expect 201 -Body @{
        categoryId = $catId; slug = 's28-dress'; basePrice = 89
        translations = @{ en = @{ title = 'Dress'; description = 'Text'; fabric = 'Linen' } }
    }).Json.id
Invoke-Api -Method POST -Path "/products/$id/variants" -Token $admin `
    -Body @{ sizeId = $sizeId; colorId = $sand; stock = 1 } | Out-Null
$path = "/products/$id/images"

# --- publishing and access ---
Test-Call -Ref 'AC-12' -Request 'POST publish without photos, lang=ru (ADMIN)' `
    -Why 'The product has a variant but nothing to look at.' `
    -Method POST -Path "/products/$id/publish?lang=ru" -Token $admin -Expect 409 | Out-Null
Test-Call -Ref 'AC-5' -Request 'POST photo, no token' -Why 'Not logged in.' `
    -Method POST -Path $path -File $jpeg -Expect 401 | Out-Null
Test-Call -Ref 'AC-5' -Request 'POST photo (USER)' -Why 'Only ADMIN adds photos.' `
    -Method POST -Path $path -Token $user -File $jpeg -Expect 403 | Out-Null

# --- upload ---
$first = (Test-Call -Ref 'AC-1' -Request 'POST JPEG, color sand (ADMIN)' `
    -Why 'A photo of the sand dress; the name of the file is not in the address.' `
    -Method POST -Path $path -Token $admin -File $jpeg -Form @{ colorId = $sand } -Expect 201 `
    -Note 'url .jpg, colorId' -Check {
        param($r)
        if ($r.Json.url -notmatch '/products/[0-9a-f-]{36}\.jpg$') { $r.Json.url }
        if ($r.Json.colorId -ne $sand) { "color $($r.Json.colorId)" }
    }).Json
$second = (Test-Call -Ref 'AC-2, AC-5' -Request 'POST PNG named .jpg, empty colorId (ADMIN)' `
    -Why 'The format comes from the content; an empty color means a general photo.' `
    -Method POST -Path $path -Token $admin -File $png -Form @{ colorId = '' } -Expect 201 `
    -Note 'url .png, no color' -Check {
        param($r)
        if ($r.Json.url -notmatch '\.png$') { $r.Json.url }
        if ($null -ne $r.Json.colorId) { "color $($r.Json.colorId)" }
    }).Json
$third = (Test-Call -Ref 'AC-1' -Request 'POST WebP (ADMIN)' -Why 'The third allowed format.' `
    -Method POST -Path $path -Token $admin -File $webp -Expect 201).Json
Test-Call -Ref 'AC-1, AC-24' -Request 'GET the photo by its url, no token' `
    -Why 'A browser loads the photo straight from the storage.' `
    -Method GET -Path $first.url -Expect 200 | Out-Null
$bucket = $first.url -replace '/products/[^/]+$', ''
Test-Call -Ref 'AC-24' -Request 'GET the list of files in the storage, no token' `
    -Why 'A stranger must not see what else is stored.' `
    -Method GET -Path $bucket -Expect 403 | Out-Null
Test-Call -Ref 'AC-24' -Request 'PUT a file into the storage, no token' `
    -Why 'A stranger must not add files.' `
    -Method PUT -Path "$bucket/products/x.jpg" -Body 'x' -Expect 403 | Out-Null
Test-Call -Ref 'AC-24' -Request 'DELETE the photo in the storage, no token' `
    -Why 'A stranger must not delete files.' `
    -Method DELETE -Path $first.url -Expect 403 | Out-Null
foreach ($lang in 'en', 'ru') {
    Test-Call -Ref 'AC-2' -Request "POST a text file named .png, lang=$lang (ADMIN)" `
        -Why 'Not a photo, whatever its name says.' `
        -Method POST -Path "${path}?lang=$lang" -Token $admin -File $text -Expect 400 | Out-Null
    Test-Call -Ref 'AC-3' -Request "POST a photo of 10 MB + 1 byte, lang=$lang (ADMIN)" `
        -Why 'Over the limit.' `
        -Method POST -Path "${path}?lang=$lang" -Token $admin -File $tooLarge -Expect 413 | Out-Null
}
Test-Call -Ref 'AC-5' -Request 'POST photo with an unknown color (ADMIN)' `
    -Why 'An unknown id in the body is 400.' `
    -Method POST -Path $path -Token $admin -File $jpeg -Form @{ colorId = 999999 } -Expect 400 | Out-Null
Test-Call -Ref 'AC-5' -Request 'POST photo to an unknown product (ADMIN)' `
    -Why 'An unknown id in the path is 404.' `
    -Method POST -Path '/products/999999/images' -Token $admin -File $jpeg -Expect 404 | Out-Null

# --- order and colors ---
Test-Call -Ref 'AC-8' -Request 'PUT order: WebP (black), JPEG (sand), PNG (ADMIN)' `
    -Why 'The WebP photo becomes the main one and gets a color.' `
    -Method PUT -Path $path -Token $admin -Expect 200 -Note 'new order' -Body @{ images = @(
        @{ id = $third.id; colorId = $black }, @{ id = $first.id; colorId = $sand }, @{ id = $second.id }) } `
    -Check {
        param($r)
        $ids = Get-Ids $r.Json.images
        if ($ids -ne "$($third.id),$($first.id),$($second.id)") { $ids }
    } | Out-Null
Test-Call -Ref 'AC-9' -Request 'PUT order without one photo, lang=ru (ADMIN)' `
    -Why 'The page was opened before the last upload.' `
    -Method PUT -Path "${path}?lang=ru" -Token $admin -Expect 409 `
    -Body @{ images = @(@{ id = $first.id }, @{ id = $second.id }) } | Out-Null
Test-Call -Ref 'AC-9' -Request 'PUT order with one photo twice, lang=ru (ADMIN)' -Why 'A repeated photo.' `
    -Method PUT -Path "${path}?lang=ru" -Token $admin -Expect 400 `
    -Body @{ images = @(@{ id = $first.id }, @{ id = $first.id }, @{ id = $second.id }) } | Out-Null
Test-Call -Ref 'AC-9' -Request 'PUT order with an unknown photo, lang=ru (ADMIN)' -Why 'Not a photo of this product.' `
    -Method PUT -Path "${path}?lang=ru" -Token $admin -Expect 400 `
    -Body @{ images = @(@{ id = 999999 }) } | Out-Null
Test-Call -Ref 'AC-11' -Request 'DELETE color black, used by a photo only, lang=ru (ADMIN)' `
    -Why 'No variant has it, but a photo does.' `
    -Method DELETE -Path "/colors/${black}?lang=ru" -Token $admin -Expect 409 | Out-Null

# --- what the customer sees ---
Test-Call -Ref 'AC-12' -Request 'POST publish with photos (ADMIN)' -Why 'Now it can be published.' `
    -Method POST -Path "/products/$id/publish" -Token $admin -Expect 200 | Out-Null
$page = Test-Call -Ref 'AC-8, AC-10' -Request 'GET /products/s28-dress' `
    -Why 'All photos in the new order, each with its color.' `
    -Method GET -Path '/products/s28-dress' -Expect 200 -Note 'black, sand, general' -Check {
        param($r)
        $c = @($r.Json.images | ForEach-Object { [string]$_.colorId }) -join ','
        if ($c -ne "$black,$sand,") { $c }
    }
Test-Call -Ref 'AC-10' -Request 'GET /products/new?limit=1' `
    -Why 'The card has the main photo.' `
    -Method GET -Path '/products/new?limit=1' -Expect 200 -Note 'imageUrl of the WebP photo' -Check {
        param($r)
        if (@($r.Json)[0].imageUrl -ne $third.url) { "$(@($r.Json)[0].imageUrl)" }
    } | Out-Null

# --- limit ---
for ($i = 4; $i -le 20; $i++) { Add-Photo $id }
Test-Call -Ref 'AC-4' -Request 'POST photo number 21, lang=ru (ADMIN)' -Why 'Twenty is the maximum.' `
    -Method POST -Path "${path}?lang=ru" -Token $admin -File $jpeg -Expect 409 | Out-Null

# --- deletion ---
Test-Call -Ref 'AC-14' -Request 'DELETE an unknown photo, lang=ru (ADMIN)' -Why 'There is no such photo.' `
    -Method DELETE -Path "$path/999999?lang=ru" -Token $admin -Expect 404 | Out-Null
Test-Call -Ref 'AC-14' -Request 'DELETE the main photo (ADMIN)' -Why 'The next one becomes the main one.' `
    -Method DELETE -Path "$path/$($third.id)" -Token $admin -Expect 204 | Out-Null
Test-Call -Ref 'AC-14' -Request 'GET the deleted photo by its url' -Why 'The file is gone too: it was 200, and S3 answers 403 for a missing file.' `
    -Method GET -Path $third.url -Expect 403 | Out-Null
$left = @((Invoke-Api -Method GET -Path "/products/$id/admin" -Token $admin).Json.images)
foreach ($image in $left | Select-Object -Skip 1) {
    Invoke-Api -Method DELETE -Path "$path/$($image.id)" -Token $admin | Out-Null
}
Test-Call -Ref 'AC-13' -Request 'GET /products/s28-dress, one photo left' -Why 'Still published.' `
    -Method GET -Path '/products/s28-dress' -Expect 200 | Out-Null
Test-Call -Ref 'AC-13' -Request 'DELETE the last photo (ADMIN)' -Why 'The product leaves the catalog.' `
    -Method DELETE -Path "$path/$($left[0].id)" -Token $admin -Expect 204 | Out-Null
Test-Call -Ref 'AC-13' -Request 'GET /products/s28-dress without photos' -Why 'Not published any more.' `
    -Method GET -Path '/products/s28-dress' -Expect 404 | Out-Null
$again = Invoke-Api -Method POST -Path $path -Token $admin -File $jpeg -Form @{ colorId = $black }
Test-Call -Ref 'AC-15' -Request 'DELETE the product (ADMIN)' -Why 'Its photos go with it.' `
    -Method DELETE -Path "/products/$id" -Token $admin -Expect 204 | Out-Null
Test-Call -Ref 'AC-15' -Request 'GET its photo by the url' -Why 'The file is deleted: 403 for a missing file, as above.' `
    -Method GET -Path $again.Json.url -Expect 403 | Out-Null
Test-Call -Ref 'AC-15' -Request 'DELETE color black (ADMIN)' -Why 'No photo holds the color now.' `
    -Method DELETE -Path "/colors/$black" -Token $admin -Expect 204 | Out-Null
