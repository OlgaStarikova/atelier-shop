# Smoke scenario for TZ step 2.13 (error texts in the request language). Dot-sourced by run.ps1.
# Ref column: AC of docs/specs/2.13-localized-errors.md, or 'setup'.
# Saved with a BOM: Windows PowerShell 5.1 reads Cyrillic correctly only with it.
# Not covered here: completeness of the files (AC-5, AC-6), server language (AC-4), 500 (AC-14).

$admin = $script:AdminToken
$user = $script:UserToken

function Test-Text {
    param($Response, [string]$Field, [string]$Expected)
    $actual = if ($Field) {
        @($Response.Json.errors | Where-Object { $_.field -eq $Field })[0].message
    } else { $Response.Json.detail }
    if ($actual -cne $Expected) { "got: $actual" }
}

Test-Call -Ref 'AC-1' -Request 'GET /products/nema?lang=ru' `
    -Why 'An unknown product, in Russian.' `
    -Method GET -Path '/products/nema?lang=ru' -Expect 404 -Note 'Russian text' -Check {
        param($r) Test-Text $r '' 'Товар не найден: nema'
    } | Out-Null
Test-Call -Ref 'AC-2' -Request 'GET /products/nema?lang=de' `
    -Why 'A language the shop does not have: English.' `
    -Method GET -Path '/products/nema?lang=de' -Expect 404 -Note 'English text' -Check {
        param($r) Test-Text $r '' 'Product not found: nema'
    } | Out-Null
Test-Call -Ref 'AC-3' -Request 'GET /products/1/admin?lang=ru without token' `
    -Why 'The login check speaks Russian too.' `
    -Method GET -Path '/products/1/admin?lang=ru' -Expect 401 -Note 'Russian text' -Check {
        param($r) Test-Text $r '' 'Войдите в систему'
    } | Out-Null
Test-Call -Ref 'AC-18' -Request 'GET /products/1/admin?x=%ZZ without token' `
    -Why 'A broken address must not turn the login error into a server error.' `
    -Method GET -Path '/products/1/admin?x=%ZZ' -Expect 401 -Note 'English text' -Check {
        param($r) Test-Text $r '' 'Authentication required'
    } | Out-Null
Test-Call -Ref 'AC-18' -Request 'GET /products/nema?lang=-' `
    -Why 'A broken language counts as no language.' `
    -Method GET -Path '/products/nema?lang=-' -Expect 404 -Note 'English text' -Check {
        param($r) Test-Text $r '' 'Product not found: nema'
    } | Out-Null
Test-Call -Ref 'AC-3' -Request 'GET /products/1/admin?lang=ru (USER)' `
    -Why 'A customer in the admin part.' `
    -Method GET -Path '/products/1/admin?lang=ru' -Token $user -Expect 403 -Note 'Russian text' -Check {
        param($r) Test-Text $r '' 'Недостаточно прав для этого действия'
    } | Out-Null
Test-Call -Ref 'AC-8' -Request 'GET /categories/999999/admin?lang=ru (ADMIN)' `
    -Why 'The number has no separators.' `
    -Method GET -Path '/categories/999999/admin?lang=ru' -Token $admin -Expect 404 `
    -Note 'Russian text' -Check {
        param($r) Test-Text $r '' 'Категория не найдена: 999999'
    } | Out-Null
Test-Call -Ref 'AC-9' -Request 'POST /colors?lang=ru, wrong hex and code (ADMIN)' `
    -Why 'Each field has its own Russian hint.' `
    -Method POST -Path '/colors?lang=ru' -Token $admin -Expect 400 -Note 'Russian texts' `
    -Body @{ code = 'Dark Green'; hex = 'green'; translations = @{ en = @{ name = 'Green' } } } -Check {
        param($r)
        Test-Text $r '' 'Проверьте заполнение полей'
        Test-Text $r 'hex' 'укажите цвет в формате #RRGGBB, например #046307'
    } | Out-Null
Test-Call -Ref 'AC-10' -Request 'POST /products?lang=ru, almost empty (ADMIN)' `
    -Why 'Required fields and half of the sewing time.' `
    -Method POST -Path '/products?lang=ru' -Token $admin -Expect 400 -Note 'Russian texts' `
    -Body @{ slug = 's213'; productionDaysMin = 3; translations = @{ ru = @{ title = '' } } } -Check {
        param($r)
        Test-Text $r 'basePrice' 'заполните это поле'
        Test-Text $r 'productionDays' 'срок пошива (productionDaysMin, productionDaysMax): заполните оба поля или оставьте оба пустыми; «от» не больше «до»'
        Test-Text $r 'translations' 'нужен перевод на основном языке сайта: английский (en)'
    } | Out-Null
Test-Call -Ref 'AC-11' -Request 'POST /auth/register?lang=ru, short password' `
    -Why 'A customer sees Russian hints as well.' `
    -Method POST -Path '/auth/register?lang=ru' -Expect 400 -Note 'Russian text' `
    -Body @{ email = 'wrong'; password = 'abc'; repeatPassword = 'abd'; firstName = 'Anna'; lastName = '' } `
    -Check {
        param($r)
        Test-Text $r 'password' 'допустимая длина: от 8 до 72 символов'
        Test-Text $r 'repeatPassword' 'пароли не совпадают'
    } | Out-Null
Test-Call -Ref 'AC-13' -Request 'GET /auth/login?lang=ru' `
    -Why 'An error of Spring itself: Russian, English in brackets for the developer.' `
    -Method GET -Path '/auth/login?lang=ru' -Expect 405 -Note 'both languages' -Check {
        param($r)
        if ($r.Json.detail -notmatch '^Это действие здесь не поддерживается \(.*GET.*\)$') {
            "got: $($r.Json.detail)"
        }
    } | Out-Null
