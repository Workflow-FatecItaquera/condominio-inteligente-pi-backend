package com.example.condominio

import com.example.condominio.config.MariaDbComConectorMySql
import com.example.condominio.model.ModoTransporte
import com.example.condominio.mqtt.ConfiguracaoDeComandos
import com.example.condominio.mqtt.ConfiguracaoMqtt
import com.example.condominio.mqtt.TransporteDeComandos
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.AnnotationConfigApplicationContext
import org.springframework.core.env.PropertiesPropertySource
import org.springframework.core.io.ClassPathResource
import org.springframework.core.io.support.PropertiesLoaderUtils
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ConfiguracaoTradicionalTests {
    private fun modelo() = PropertiesLoaderUtils.loadProperties(ClassPathResource("application.properties.example"))

    @Test
    fun `modelo compartilhado valida MariaDB e exige segredos locais`() {
        val p = modelo()
        assertTrue(p.getProperty("spring.datasource.url").endsWith("?sslMode=VERIFY_IDENTITY"))
        assertEquals("validate", p.getProperty("spring.jpa.hibernate.ddl-auto"))
        assertEquals(MariaDbComConectorMySql::class.java.name, p.getProperty("spring.jpa.properties.hibernate.dialect"))
        for (campo in listOf("spring.datasource.password", "app.jwt.secret", "app.admin.senha", "lumen.dev.senha", "app.mqtt.password")) {
            assertEquals("", p.getProperty(campo), campo)
        }
    }

    @Test
    fun `demonstracao le o arquivo local e o ambiente tem precedencia`() {
        val arquivo = java.util.Properties().apply {
            setProperty("spring.datasource.username", "do-arquivo")
            setProperty("app.mqtt.username", "backend-do-arquivo")
        }
        assertEquals("do-arquivo", LeitorDeDesenvolvimento(arquivo) { null }.ler("LUMEN_DB_USUARIO"))
        val comAmbiente = LeitorDeDesenvolvimento(arquivo) { if (it == "LUMEN_DB_USUARIO") "do-ambiente" else null }
        assertEquals("do-ambiente", comAmbiente.ler("LUMEN_DB_USUARIO"))
    }

    @Test
    fun `credenciais do arquivo nao acompanham um broker informado por fora`() {
        val arquivo = java.util.Properties().apply {
            setProperty("app.mqtt.broker-url", "ssl://broker-do-arquivo:8883")
            setProperty("app.mqtt.username", "backend-do-arquivo")
            setProperty("app.mqtt.password", "senha-ficticia")
        }
        val publico = mapOf("LUMEN_DEV_MQTT" to "externo", "LUMEN_MQTT_URL" to "tcp://broker.hivemq.com:1883",
            "LUMEN_MQTT_TOPICO" to "condominio/condominio-esp32-01/eventos")
        val modo = ModoMqttDeDesenvolvimento.doAmbiente(LeitorDeDesenvolvimento(arquivo, publico::get)::ler)
        assertTrue("--app.mqtt.broker-url=tcp://broker.hivemq.com:1883" in modo.argumentos)
        assertTrue("--app.mqtt.username=" in modo.argumentos)
        assertTrue("--app.mqtt.password=" in modo.argumentos)
        assertTrue("--app.mqtt.topic-events=condominio/condominio-esp32-01/eventos" in modo.argumentos)
    }

    @Test
    fun `Spring injeta MQTT desligado e seleciona o transporte do arquivo`() {
        for (modo in listOf(ModoTransporte.DESATIVADO, ModoTransporte.SIMULADO)) {
            val p = modelo()
            if (modo == ModoTransporte.SIMULADO) p.setProperty("app.iot.comandos.transporte", modo.name)
            AnnotationConfigApplicationContext().use { contexto ->
                contexto.environment.propertySources.addFirst(PropertiesPropertySource("modelo", p))
                contexto.register(ConfiguracaoMqtt::class.java, ConfiguracaoDeComandos::class.java)
                contexto.refresh()
                val mqtt = contexto.getBean(ConfiguracaoMqtt::class.java)
                assertFalse(mqtt.habilitado)
                assertEquals("condominio/+/eventos", mqtt.topicoEventos)
                assertEquals(modo, contexto.getBean(TransporteDeComandos::class.java).modo)
            }
        }
    }
}
