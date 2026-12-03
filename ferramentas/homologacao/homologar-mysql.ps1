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
        Invoke-Homologacao 'verificar'
    } else {
        Request-Banco
        & python (Join-Path $PSScriptRoot 'homologar.py')
    }
    $codigo = $LASTEXITCODE
} finally {
    Clear-VariaveisLumen
}
exit $codigo
