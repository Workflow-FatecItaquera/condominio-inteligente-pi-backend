package com.example.condominio

import com.example.condominio.config.MariaDbComConectorMySql
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.core.io.ClassPathResource
import org.springframework.core.io.support.PropertiesLoaderUtils

class ConfiguracaoTradicionalTests {
    private fun modelo() = PropertiesLoaderUtils.loadProperties(ClassPathResource("application.properties.example"))

    @Test
    fun `modelo compartilhado valida MariaDB e exige segredos locais`() {
        val p = modelo()
        assertTrue(p.getProperty("spring.datasource.url").endsWith("?sslMode=VERIFY_IDENTITY"))
        assertEquals("validate", p.getProperty("spring.jpa.hibernate.ddl-auto"))
        assertEquals(MariaDbComConectorMySql::class.java.name, p.getProperty("spring.jpa.properties.hibernate.dialect"))
        for (campo in listOf("spring.datasource.password", "app.jwt.secret", "app.admin.senha")) {
            assertEquals("", p.getProperty(campo), campo)
        }
    }

    @Test
    fun `demonstracao le o arquivo local e o ambiente tem precedencia`() {
        val arquivo = java.util.Properties().apply {
            setProperty("spring.datasource.username", "do-arquivo")
        }
        assertEquals("do-arquivo", LeitorDeDesenvolvimento(arquivo) { null }.ler("LUMEN_DB_USUARIO"))
        val comAmbiente = LeitorDeDesenvolvimento(arquivo) { if (it == "LUMEN_DB_USUARIO") "do-ambiente" else null }
        assertEquals("do-ambiente", comAmbiente.ler("LUMEN_DB_USUARIO"))
    }

    @Test
    fun `o topico do arquivo nao acompanha um broker informado por fora`() {
        val arquivo = java.util.Properties().apply {
            setProperty("app.mqtt.broker-url", "tcp://broker-do-arquivo:1883")
            setProperty("app.mqtt.topic-events", "condominio/do-arquivo/eventos")
        }
        val publico = mapOf("LUMEN_DEV_MQTT" to "externo", "LUMEN_MQTT_URL" to "tcp://broker.hivemq.com:1883")
        val modo = ModoMqttDeDesenvolvimento.doAmbiente(LeitorDeDesenvolvimento(arquivo, publico::get)::ler)
        assertTrue("--app.mqtt.broker-url=tcp://broker.hivemq.com:1883" in modo.argumentos)
        assertTrue("--app.mqtt.topic-events=condominio/+/eventos" in modo.argumentos)
    }

    @Test
    fun `modelo liga o MQTT do firmware original sem credenciais`() {
        val p = modelo()
        assertEquals("true", p.getProperty("app.mqtt.enabled"))
        assertEquals("tcp://broker.hivemq.com:1883", p.getProperty("app.mqtt.broker-url"))
        assertEquals("condominio/+/eventos", p.getProperty("app.mqtt.topic-events"))
        assertEquals(
            listOf("app.mqtt.broker-url", "app.mqtt.enabled", "app.mqtt.topic-events"),
            p.stringPropertyNames().filter { it.startsWith("app.mqtt") }.sorted()
        )
    }
}
