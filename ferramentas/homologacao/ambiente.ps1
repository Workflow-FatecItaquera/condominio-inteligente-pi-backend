# Funções dos scripts de homologação. Lê backend\.env.homologacao (ignorado pelo Git), se existir,
# e pede o que faltar. Senhas digitadas ficam só na memória do processo; nada é gravado.

$script:Definidas = @()

function Set-VariavelLumen([string]$Nome, [string]$Valor) {
    Set-Item -Path "Env:$Nome" -Value $Valor
    $script:Definidas += $Nome
}

function Import-ArquivoDeAmbiente {
    $arquivo = Join-Path $PSScriptRoot '..\..\.env.homologacao'
    if (-not (Test-Path $arquivo)) { return }
    foreach ($linha in Get-Content $arquivo -Encoding UTF8) {
        if ($linha -match '^\s*(LUMEN_[A-Z_]+)\s*=\s*(.*?)\s*$' -and $Matches[2]) {
            if (-not (Test-Path "Env:$($Matches[1])")) { Set-VariavelLumen $Matches[1] $Matches[2] }
        }
    }
    Write-Host "Configurações lidas de backend\.env.homologacao"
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
    Request-Variavel 'LUMEN_DB_URL' 'URL do banco (jdbc:mysql://mysql-CONTA.alwaysdata.net:3306/CONTA_lumen_homolog?sslMode=PREFERRED)'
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
