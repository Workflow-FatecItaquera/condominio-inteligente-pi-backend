package com.example.condominio

import com.example.condominio.config.MariaDbComConectorMySql
import org.junit.jupiter.api.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Salvaguardas do backend de desenvolvimento quando apontado para um MySQL. */
class BancoDeDesenvolvimentoTests {

    private fun configurar(vararg variaveis: Pair<String, String>) =
        BancoDeDesenvolvimento.doAmbiente(mapOf(*variaveis)::get)

    private fun mysql(url: String, senha: String = "ficticia") = configurar(
        "LUMEN_DEV_BANCO" to "mysql", "LUMEN_DB_URL" to url, "LUMEN_DB_USUARIO" to "usuario", "LUMEN_DB_SENHA" to senha
    )

    @Test
    fun `sem variavel usa H2 recriado a cada execucao`() {
        val argumentos = configurar().argumentos
        assertTrue(argumentos.any { it.startsWith("--spring.datasource.url=jdbc:h2:mem:") })
        assertTrue("--spring.jpa.hibernate.ddl-auto=create-drop" in argumentos)
    }

    @Test
    fun `mysql de homologacao apenas valida o esquema`() {
        val argumentos = mysql("jdbc:mysql://servidor:3306/conta_lumen_homolog?sslMode=PREFERRED").argumentos
        assertTrue("--spring.jpa.hibernate.ddl-auto=validate" in argumentos)
        assertTrue(argumentos.none { "create" in it })
    }

    @Test
    fun `aceita nome de banco com hifen`() {
        val argumentos = mysql("jdbc:mysql://servidor:3306/conta-x_lumen_homolog").argumentos
        assertTrue("--spring.datasource.url=jdbc:mysql://servidor:3306/conta-x_lumen_homolog" in argumentos)
    }

    @Test
    fun `mariadb pelo conector do mysql nao usa insert returning`() {
        val argumentos = configurar(
            "LUMEN_DEV_BANCO" to "mysql", "LUMEN_DB_URL" to "jdbc:mysql://servidor:3306/x_homolog",
            "LUMEN_DB_USUARIO" to "usuario", "LUMEN_DB_SENHA" to "ficticia",
            "LUMEN_DB_DIALETO" to "org.hibernate.dialect.MariaDBDialect"
        ).argumentos
        assertTrue("--spring.jpa.properties.hibernate.dialect=${MariaDbComConectorMySql::class.java.name}" in argumentos)
        assertFalse(MariaDbComConectorMySql().supportsInsertReturning())
    }

    @Test
    fun `recusa banco que nao seja de homologacao`() {
        assertFailsWith<IllegalArgumentException> { mysql("jdbc:mysql://homolog-servidor:3306/conta_lumen") }
        assertFailsWith<IllegalArgumentException> { mysql("jdbc:mysql://servidor:3306/conta_lumen?x=homolog") }
    }

    @Test
    fun `recusa configuracao incompleta ou senha na url`() {
        assertFailsWith<IllegalArgumentException> { mysql("jdbc:mysql://servidor:3306/x_homolog", senha = "") }
        assertFailsWith<IllegalArgumentException> { mysql("jdbc:mysql://servidor:3306/x_homolog?password=abc") }
        assertFailsWith<IllegalArgumentException> { mysql("") }
        assertFailsWith<IllegalStateException> { configurar("LUMEN_DEV_BANCO" to "postgres") }
    }
}
