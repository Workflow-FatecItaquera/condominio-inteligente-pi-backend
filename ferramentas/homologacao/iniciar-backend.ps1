# Sem parâmetros: a aplicação normal (bootRun) com src\main\resources\application.properties.
# Com qualquer parâmetro: demonstração com dados fictícios em http://127.0.0.1:8080.
#   .\ferramentas\homologacao\iniciar-backend.ps1 -Banco h2 -Mqtt desligado    contingência local
#   .\ferramentas\homologacao\iniciar-backend.ps1 -Banco h2 -Mqtt local        tudo local e simulado
#   .\ferramentas\homologacao\iniciar-backend.ps1 -Mqtt publico                HiveMQ público, SOMENTE RECEBENDO
#       -Equipamento condominio-esp32-wk (Wokwi, padrão) ou condominio-esp32-01 (placa física)
#   .\ferramentas\homologacao\iniciar-backend.ps1 -Banco mysql -Mqtt externo   banco de ensaio e broker protegido
# O que não foi informado vale: -Banco h2 -Mqtt desligado.
param(
    [ValidateSet('mysql', 'h2')][string]$Banco = 'h2',
    [ValidateSet('externo', 'publico', 'local', 'desligado')][string]$Mqtt = 'desligado',
    [ValidatePattern('^[A-Za-z0-9_-]{3,50}$')][string]$Equipamento = 'condominio-esp32-wk'
)

$ErrorActionPreference = 'Stop'
$demonstracao = $PSBoundParameters.Count -gt 0
$raiz = Join-Path $PSScriptRoot '..\..'
. (Join-Path $PSScriptRoot 'ambiente.ps1')
try {
    if (-not $demonstracao) {
        if (-not (Test-Path (Join-Path $raiz 'src\main\resources\application.properties'))) {
            throw 'Falta src\main\resources\application.properties; ver CONFIGURACAO-SPRING.md.'
        }
    } elseif ($Banco -eq 'mysql') {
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
        Import-PropriedadesLocais @{ LUMEN_DEV_SENHA = 'lumen.dev.senha' }
        Request-Variavel 'LUMEN_DEV_SENHA' 'Senha para as contas fictícias do Lumen (8 ou mais)' -Segredo -Minimo 8
    }
    if (-not $demonstracao) {
        # O MQTT da aplicação normal é o do arquivo.
    } elseif ($Mqtt -eq 'externo') {
        Import-Broker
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
    $tarefa = if ($demonstracao) { 'bootTestRun' } else { 'bootRun' }
    Push-Location $raiz
    try { & .\gradlew.bat $tarefa; $codigo = $LASTEXITCODE } finally { Pop-Location }
} finally {
    Clear-VariaveisLumen
}
exit $codigo
