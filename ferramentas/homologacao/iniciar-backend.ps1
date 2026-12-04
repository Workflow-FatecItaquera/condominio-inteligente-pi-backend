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
    } elseif ($Mqtt -eq 'externo') {
        Import-Broker
        Request-Variavel 'LUMEN_MQTT_URL' 'Endereço do broker (tcp://servidor:1883)'
        Set-VariavelLumen 'LUMEN_DEV_MQTT' 'externo'
    } elseif ($Mqtt -eq 'publico') {
        foreach ($par in @{
                LUMEN_DEV_MQTT = 'externo'; LUMEN_MQTT_URL = 'tcp://broker.hivemq.com:1883'
                LUMEN_MQTT_TOPICO = "condominio/$Equipamento/eventos"
            }.GetEnumerator()) { Set-VariavelLumen $par.Key $par.Value }
        Write-Host "HiveMQ público, ouvindo condominio/$Equipamento/eventos. A abertura aciona o LED do protótipo."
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
