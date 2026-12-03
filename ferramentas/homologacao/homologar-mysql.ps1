# Homologação do banco: verifica, migra (se for o caso), testa o fluxo prioritário, reinicia e confere.
# Uso, em backend\:  .\ferramentas\homologacao\homologar-mysql.ps1
# Com -SomenteVerificar nada é alterado no banco.
param([switch]$SomenteVerificar)

$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'ambiente.ps1')
try {
    Import-ArquivoDeAmbiente
    if ($SomenteVerificar) {
        Request-Variavel 'LUMEN_DB_URL' 'URL do banco (jdbc:mysql://servidor:3306/banco?sslMode=PREFERRED)'
        Request-Variavel 'LUMEN_DB_USUARIO' 'Usuário do banco'
        Request-Variavel 'LUMEN_DB_SENHA' 'Senha do banco' -Segredo
        $jar = Get-ChildItem "$env:USERPROFILE\.gradle\caches\modules-2\files-2.1\com.mysql\mysql-connector-j" -Recurse -Filter 'mysql-connector-j-*.jar' |
            Where-Object { $_.Name -notmatch 'sources|javadoc' } | Select-Object -Last 1
        if (-not $jar) { throw 'Conector MySQL não encontrado; rode antes .\gradlew.bat testClasses' }
        & java '-Dfile.encoding=UTF-8' -cp $jar.FullName (Join-Path $PSScriptRoot 'Homologacao.java') verificar
    } else {
        Request-Banco
        & python (Join-Path $PSScriptRoot 'homologar.py')
    }
    $codigo = $LASTEXITCODE
} finally {
    Clear-VariaveisLumen
}
exit $codigo
