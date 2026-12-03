package com.example.condominio

import com.example.condominio.config.MariaDbComConectorMySql

/**
 * Onde o backend de desenvolvimento grava, pela variável de ambiente `LUMEN_DEV_BANCO`:
 * - ausente: H2 em memória, recriado a cada execução;
 * - `mysql`: MySQL ou MariaDB de homologação informado em LUMEN_DB_URL, LUMEN_DB_USUARIO e
 *   LUMEN_DB_SENHA (dialeto opcional em LUMEN_DB_DIALETO). O esquema nunca é criado nem alterado
 *   aqui (`ddl-auto=validate`) e o nome do banco precisa conter "homolog" ou "ensaio", para que a
 *   massa fictícia não seja gravada num banco em uso.
 */
class BancoDeDesenvolvimento(val argumentos: List<String>, val descricao: String) {

    companion object {
        private val URL_MYSQL = Regex("^jdbc:mysql://[^/?]+/([A-Za-z0-9_-]+)(\\?.*)?$")
        private const val DIALETO_MARIADB = "org.hibernate.dialect.MariaDBDialect"

        fun doAmbiente(variavel: (String) -> String? = System::getenv): BancoDeDesenvolvimento {
            fun ler(nome: String) = variavel(nome)?.trim().orEmpty()
            return when (val modo = ler("LUMEN_DEV_BANCO").lowercase()) {
                "" -> h2()
                "mysql" -> mysql(
                    url = ler("LUMEN_DB_URL"),
                    usuario = ler("LUMEN_DB_USUARIO"),
                    senha = variavel("LUMEN_DB_SENHA").orEmpty(),
                    // Com o conector do MySQL, o dialeto padrão do MariaDB não consegue inserir.
                    dialeto = when (val pedido = ler("LUMEN_DB_DIALETO")) {
                        "" -> "org.hibernate.dialect.MySQLDialect"
                        DIALETO_MARIADB -> MariaDbComConectorMySql::class.java.name
                        else -> pedido
                    }
                )
                else -> error("LUMEN_DEV_BANCO deve ser 'mysql' ou ficar sem valor, não '$modo'")
            }
        }

        private fun h2() = BancoDeDesenvolvimento(
            listOf(
                "--spring.datasource.url=jdbc:h2:mem:lumendev;MODE=MySQL;DB_CLOSE_DELAY=-1",
                "--spring.datasource.driver-class-name=org.h2.Driver",
                "--spring.datasource.username=sa",
                "--spring.datasource.password=",
                // No H2, as restrições CHECK criadas junto com as tabelas deixam de valer quando a conexão
                // que as criou é fechada; o pool a renovaria após 30 minutos e gravações passariam a dar 409.
                "--spring.datasource.hikari.max-lifetime=0",
                "--spring.jpa.hibernate.ddl-auto=create-drop",
                "--spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect"
            ),
            "Banco: H2 em memória; tudo se perde ao encerrar."
        )

        private fun mysql(url: String, usuario: String, senha: String, dialeto: String): BancoDeDesenvolvimento {
            val banco = URL_MYSQL.find(url)?.groupValues?.get(1)
            requireNotNull(banco) { "Defina LUMEN_DB_URL no formato jdbc:mysql://servidor:3306/banco" }
            require(!url.contains("password=", ignoreCase = true)) { "Não coloque a senha em LUMEN_DB_URL" }
            require(listOf("homolog", "ensaio").any { banco.contains(it, ignoreCase = true) }) {
                "O banco '$banco' não parece ser de homologação: o nome precisa conter 'homolog' ou 'ensaio'"
            }
            require(usuario.isNotEmpty() && senha.isNotEmpty()) { "Defina LUMEN_DB_USUARIO e LUMEN_DB_SENHA" }
            return BancoDeDesenvolvimento(
                listOf(
                    "--spring.datasource.url=$url",
                    "--spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver",
                    "--spring.datasource.username=$usuario",
                    "--spring.datasource.password=$senha",
                    "--spring.datasource.hikari.maximum-pool-size=5",
                    // Menos idas e voltas de controle de sessão: o conector confia no estado que ele mesmo
                    // definiu e não envia ao servidor a marca de transação somente leitura.
                    "--spring.datasource.hikari.data-source-properties.useLocalSessionState=true",
                    "--spring.datasource.hikari.data-source-properties.readOnlyPropagatesToServer=false",
                    "--spring.jpa.hibernate.ddl-auto=validate",
                    "--spring.jpa.show-sql=false",
                    "--spring.jpa.properties.hibernate.dialect=$dialeto",
                    "--spring.servlet.multipart.max-file-size=1MB",
                    "--spring.servlet.multipart.max-request-size=2MB"
                ),
                "Banco: $banco (MySQL/MariaDB de homologação); os dados permanecem entre execuções."
            )
        }
    }
}
