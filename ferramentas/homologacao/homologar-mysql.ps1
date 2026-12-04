param([switch]$SomenteVerificar)

$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'ambiente.ps1')
try {
    if ($SomenteVerificar) {
        Import-Banco
        Request-Variavel 'LUMEN_DB_URL' 'URL do banco (jdbc:mysql://servidor:3306/banco?sslMode=VERIFY_IDENTITY)'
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
