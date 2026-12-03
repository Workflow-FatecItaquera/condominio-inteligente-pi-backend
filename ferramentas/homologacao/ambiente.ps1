# Ferramentas opcionais: usam o application.properties local e pedem no terminal só o que faltar.
# Os valores valem apenas para o processo e são removidos ao final.
$script:Definidas = @()

function Set-VariavelLumen([string]$Nome, [string]$Valor) {
    Set-Item -Path "Env:$Nome" -Value $Valor
    $script:Definidas += $Nome
}

# Lê src\main\resources\application.properties com as regras de escape do Java (ISO-8859-1).
function Read-PropriedadesLocais {
    $valores = @{}
    $caminho = Join-Path $PSScriptRoot '..\..\src\main\resources\application.properties'
    if (-not (Test-Path -LiteralPath $caminho)) { return $valores }
    $acumulada = ''
    foreach ($linha in [IO.File]::ReadAllLines((Resolve-Path -LiteralPath $caminho).Path, [Text.Encoding]::GetEncoding(28591))) {
        $texto = $acumulada + $linha.TrimStart()
        if (-not $acumulada -and $texto -match '^[#!]') { continue }
        if ([regex]::Match($texto, '\\*$').Length % 2 -eq 1) { $acumulada = $texto.Substring(0, $texto.Length - 1); continue }
        $acumulada = ''
        if ($texto -notmatch '^((?:\\.|[^\\=:\s])+)\s*[=:]?\s*(.*)$') { continue }
        $chave = $Matches[1]
        $valores[$chave] = [regex]::Replace($Matches[2], '\\(u[0-9a-fA-F]{4}|.)', {
                param($m)
                $escape = $m.Groups[1].Value
                if ($escape.Length -eq 5) { return [string][char][Convert]::ToInt32($escape.Substring(1), 16) }
                switch -CaseSensitive ($escape) { 't' { "`t" } 'n' { "`n" } 'r' { "`r" } 'f' { "`f" } default { $escape } }
            })
    }
    return $valores
}

# Copia para o processo o que já está preenchido no arquivo; os textos de exemplo do modelo não contam.
function Import-PropriedadesLocais([hashtable]$Campos) {
    $valores = Read-PropriedadesLocais
    foreach ($nome in $Campos.Keys) {
        if (Test-Path "Env:$nome") { continue }
        $valor = $valores[$Campos[$nome]]
        if ($valor -and $valor -notmatch 'mysql-CONTA|NOME_DO_BANCO|SEU-BROKER') { Set-VariavelLumen $nome $valor }
    }
}

function Import-Banco {
    Import-PropriedadesLocais @{
        LUMEN_DB_URL = 'spring.datasource.url'; LUMEN_DB_USUARIO = 'spring.datasource.username'
        LUMEN_DB_SENHA = 'spring.datasource.password'; LUMEN_DEV_SENHA = 'lumen.dev.senha'
    }
}

function Import-Broker {
    # Quem informou outro broker informa também as credenciais dele.
    if (Test-Path Env:LUMEN_MQTT_URL) { return }
    Import-PropriedadesLocais @{
        LUMEN_MQTT_URL = 'app.mqtt.broker-url'; LUMEN_MQTT_USUARIO = 'app.mqtt.username'
        LUMEN_MQTT_SENHA = 'app.mqtt.password'; LUMEN_MQTT_ISOLADO = 'app.mqtt.broker-isolado'
        LUMEN_MQTT_TOPICO = 'app.mqtt.topic-events'
    }
}

function Request-Variavel([string]$Nome, [string]$Pergunta, [switch]$Segredo, [int]$Minimo = 1) {
    if (Test-Path "Env:$Nome") { return }
    if ($Segredo) {
        $seguro = Read-Host -Prompt $Pergunta -AsSecureString
        $valor = (New-Object System.Net.NetworkCredential('', $seguro)).Password
    } else {
        $valor = Read-Host -Prompt $Pergunta
    }
    if ($valor.Length -lt $Minimo) { throw "$Nome precisa ter pelo menos $Minimo caracteres." }
    Set-VariavelLumen $Nome $valor
}

function Request-Banco {
    Import-Banco
    Request-Variavel 'LUMEN_DB_URL' 'URL do banco (jdbc:mysql://mysql-CONTA.alwaysdata.net:3306/CONTA_lumen_homolog?sslMode=VERIFY_IDENTITY)'
    Request-Variavel 'LUMEN_DB_USUARIO' 'Usuário do banco'
    Request-Variavel 'LUMEN_DB_SENHA' 'Senha do banco' -Segredo
    Request-Variavel 'LUMEN_DEV_SENHA' 'Senha para as contas fictícias do Lumen (8 ou mais; use sempre a mesma)' -Segredo -Minimo 8
}

function Invoke-Homologacao([string]$Modo) {
    $jar = Get-ChildItem "$env:USERPROFILE\.gradle\caches\modules-2\files-2.1\com.mysql\mysql-connector-j" -Recurse -Filter 'mysql-connector-j-*.jar' |
        Where-Object { $_.Name -notmatch 'sources|javadoc' } | Select-Object -Last 1
    if (-not $jar) { throw 'Conector MySQL não encontrado; rode antes .\gradlew.bat testClasses' }
    & java '-Dfile.encoding=UTF-8' -cp $jar.FullName (Join-Path $PSScriptRoot 'Homologacao.java') $Modo
}

function Clear-VariaveisLumen {
    foreach ($nome in $script:Definidas) { Remove-Item -Path "Env:$nome" -ErrorAction SilentlyContinue }
    $script:Definidas = @()
}
