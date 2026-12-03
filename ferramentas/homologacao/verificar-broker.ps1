# Confere o broker protegido (TLS, autenticação e permissões por tópico). Não envia comando de abertura.
# Uso, em backend\:  .\ferramentas\homologacao\verificar-broker.ps1
#                    .\ferramentas\homologacao\verificar-broker.ps1 -Equipamento condominio-esp32-01
param([string]$Equipamento = 'condominio-esp32-wk')

$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'ambiente.ps1')
try {
    Import-Broker
    Import-PropriedadesLocais @{
        LUMEN_MQTT_DISP_USUARIO = 'lumen.homolog.mqtt-dispositivo.usuario'
        LUMEN_MQTT_DISP_SENHA = 'lumen.homolog.mqtt-dispositivo.senha'
    }
    Request-Variavel 'LUMEN_MQTT_URL' 'Endereço do broker (ssl://servidor:8883)'
    Request-Variavel 'LUMEN_MQTT_USUARIO' 'Usuário MQTT do backend'
    Request-Variavel 'LUMEN_MQTT_SENHA' 'Senha MQTT do backend' -Segredo
    Set-VariavelLumen 'LUMEN_MQTT_DISP_ID' $Equipamento
    Request-Variavel 'LUMEN_MQTT_DISP_USUARIO' "Usuário MQTT do equipamento $Equipamento"
    Request-Variavel 'LUMEN_MQTT_DISP_SENHA' "Senha MQTT do equipamento $Equipamento" -Segredo
    $jar = Get-ChildItem "$env:USERPROFILE\.gradle\caches\modules-2\files-2.1\org.eclipse.paho\org.eclipse.paho.client.mqttv3" -Recurse -Filter '*.jar' |
        Where-Object { $_.Name -notmatch 'sources|javadoc' } | Select-Object -Last 1
    if (-not $jar) { throw 'Biblioteca Paho não encontrada; rode antes .\gradlew.bat testClasses' }
    $saida = & java '-Dfile.encoding=UTF-8' -cp $jar.FullName (Join-Path $PSScriptRoot 'VerificarBroker.java')
    $codigo = $LASTEXITCODE
    $saida | ForEach-Object { Write-Host $_ }
    $pasta = Join-Path $PSScriptRoot "..\..\..\evidencias\homologacao-mqtt-$(Get-Date -Format yyyy-MM-dd)"
    New-Item -ItemType Directory -Force $pasta | Out-Null
    @("# Broker protegido - $(Get-Date -Format 'dd/MM/yyyy HH:mm') - equipamento $Equipamento", '', '```') + $saida + '```' |
        Out-File -Encoding utf8 (Join-Path $pasta "broker-$Equipamento-$(Get-Date -Format HHmmss).md")
} finally {
    Clear-VariaveisLumen
}
exit $codigo
