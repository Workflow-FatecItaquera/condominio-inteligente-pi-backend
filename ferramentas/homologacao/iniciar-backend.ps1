# Backend de demonstração em http://127.0.0.1:8080. Dados fictícios.
#   .\ferramentas\homologacao\iniciar-backend.ps1                              banco real de homologação + broker protegido
#   .\ferramentas\homologacao\iniciar-backend.ps1 -Banco h2 -Mqtt local        contingência: tudo local e simulado
#   .\ferramentas\homologacao\iniciar-backend.ps1 -Mqtt publico                HiveMQ público, SOMENTE RECEBENDO
#       -Equipamento condominio-esp32-wk (Wokwi, padrão) ou condominio-esp32-01 (placa física)
param(
    [ValidateSet('mysql', 'h2')][string]$Banco = 'mysql',
    [ValidateSet('externo', 'publico', 'local', 'desligado')][string]$Mqtt = 'externo',
    [ValidatePattern('^[A-Za-z0-9_-]{3,50}$')][string]$Equipamento = 'condominio-esp32-wk'
)

$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'ambiente.ps1')
try {
    Import-ArquivoDeAmbiente
    if ($Banco -eq 'mysql') {
        Request-Banco
        Set-VariavelLumen 'LUMEN_DEV_BANCO' 'mysql'
        # O dialeto vem do servidor (somente leitura), para não depender do que estiver no arquivo local.
        $saida = Invoke-Homologacao 'dialeto'
        if ($LASTEXITCODE -ne 0) { throw "Não foi possível conectar ao banco. $saida" }
        $dialeto = @($saida) -like 'DIALETO=*' -replace '^DIALETO=', ''
        Set-VariavelLumen 'LUMEN_DB_DIALETO' "$dialeto"
        Write-Host "Banco acessível. Dialeto: $dialeto"
    } else {
        Remove-Item Env:LUMEN_DEV_BANCO -ErrorAction SilentlyContinue
        Request-Variavel 'LUMEN_DEV_SENHA' 'Senha para as contas fictícias do Lumen (8 ou mais)' -Segredo -Minimo 8
    }
    if ($Mqtt -eq 'externo') {
        Request-Variavel 'LUMEN_MQTT_URL' 'Endereço do broker (ssl://servidor:8883)'
        Request-Variavel 'LUMEN_MQTT_USUARIO' 'Usuário MQTT do backend'
        Request-Variavel 'LUMEN_MQTT_SENHA' 'Senha MQTT do backend' -Segredo
        if ($env:LUMEN_MQTT_URL -notmatch '^ssl://' -and $env:LUMEN_MQTT_ISOLADO -ne 'true') {
            throw 'Use um broker com TLS (ssl://). Sem TLS, somente em rede isolada com LUMEN_MQTT_ISOLADO=true.'
        }
        Set-VariavelLumen 'LUMEN_DEV_MQTT' 'externo'
    } elseif ($Mqtt -eq 'publico') {
        # O broker do firmware original, sem autenticação: o backend recusa qualquer comando nele e
        # escuta só o tópico do equipamento informado. Use exclusivamente eventos fictícios.
        foreach ($par in @{
                LUMEN_DEV_MQTT = 'externo'; LUMEN_MQTT_URL = 'tcp://broker.hivemq.com:1883'
                LUMEN_MQTT_ISOLADO = 'false'; LUMEN_MQTT_TOPICO = "condominio/$Equipamento/eventos"
            }.GetEnumerator()) { Set-VariavelLumen $par.Key $par.Value }
        # Credenciais de outro broker não podem ser enviadas ao público.
        $env:LUMEN_MQTT_USUARIO = $null
        $env:LUMEN_MQTT_SENHA = $null
        Write-Host "HiveMQ público, somente recebendo de condominio/$Equipamento/eventos. Comandos ficam bloqueados."
    } elseif ($Mqtt -eq 'local') {
        Set-VariavelLumen 'LUMEN_DEV_MQTT' 'local'
    } else {
        Remove-Item Env:LUMEN_DEV_MQTT -ErrorAction SilentlyContinue
    }
    Push-Location (Join-Path $PSScriptRoot '..\..')
    try { & .\gradlew.bat bootTestRun } finally { Pop-Location }
} finally {
    Clear-VariaveisLumen
}
