$ErrorActionPreference = "Stop"
$baseUrl = if ($env:BASE_URL) { $env:BASE_URL } else { "http://localhost:8080" }

function Assert-HttpError {
    param(
        [scriptblock]$Action,
        [int]$ExpectedStatus
    )
    try {
        & $Action
        throw "Ожидался HTTP $ExpectedStatus, но запрос завершился успешно"
    }
    catch {
        $actualStatus = [int]$_.Exception.Response.StatusCode
        if ($actualStatus -ne $ExpectedStatus) {
            throw "Ожидался HTTP $ExpectedStatus, получен HTTP $actualStatus"
        }
    }
}

Write-Host "1/6 Создание сообщения"
$created = Invoke-RestMethod -Method Post -Uri "$baseUrl/api/messages" `
    -ContentType "application/json" -Body '{"text":"быстрая проверка"}'
if (-not $created.id -or $created.text -ne "быстрая проверка") {
    throw "Получен неожиданный ответ при создании сообщения"
}

Write-Host "2/6 Получение сообщения"
$found = Invoke-RestMethod -Method Get -Uri "$baseUrl/api/messages/$($created.id)"
if ($found.id -ne $created.id) {
    throw "GET вернул другое сообщение"
}

Write-Host "3/6 Получение списка сообщений"
$messages = @(Invoke-RestMethod -Method Get -Uri "$baseUrl/api/messages")
if ($messages.id -notcontains $created.id) {
    throw "Созданное сообщение отсутствует в списке"
}

Write-Host "4/6 Проверка отклонения пустого текста"
Assert-HttpError -ExpectedStatus 400 -Action {
    Invoke-RestMethod -Method Post -Uri "$baseUrl/api/messages" `
        -ContentType "application/json" -Body '{"text":"   "}'
}

Write-Host "5/6 Удаление сообщения"
Invoke-RestMethod -Method Delete -Uri "$baseUrl/api/messages/$($created.id)"

Write-Host "6/6 Проверка ответа 404 после удаления"
Assert-HttpError -ExpectedStatus 404 -Action {
    Invoke-RestMethod -Method Get -Uri "$baseUrl/api/messages/$($created.id)"
}

Write-Host "Быстрая проверка успешно пройдена. Идентификатор сообщения=$($created.id)" -ForegroundColor Green
