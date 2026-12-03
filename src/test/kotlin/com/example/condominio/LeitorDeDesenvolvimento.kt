package com.example.condominio

import java.nio.file.Files
import java.nio.file.Path
import java.util.Properties

/**
 * Valores da demonstração (`bootTestRun`): a variável de ambiente, quando existe, e senão o
 * `application.properties` local. O classpath de testes tem prioridade na demonstração, então o
 * arquivo local é lido diretamente, e banco e broker externos continuam exigindo escolha explícita.
 */
class LeitorDeDesenvolvimento(
    private val arquivo: Properties,
    private val ambiente: (String) -> String? = System::getenv
) {

    fun ler(nome: String): String? {
        ambiente(nome)?.let { return it }
        // Quem informa outro broker informa também as credenciais dele: as do arquivo nunca vão junto.
        if (nome in DO_BROKER && ambiente("LUMEN_MQTT_URL") != null) return null
        return CAMPOS[nome]?.let(arquivo::getProperty)
    }

    companion object {
        private val CAMPOS = mapOf(
            "LUMEN_DB_URL" to "spring.datasource.url",
            "LUMEN_DB_USUARIO" to "spring.datasource.username",
            "LUMEN_DB_SENHA" to "spring.datasource.password",
            "LUMEN_DB_DIALETO" to "spring.jpa.properties.hibernate.dialect",
            "LUMEN_MQTT_URL" to "app.mqtt.broker-url",
            "LUMEN_MQTT_USUARIO" to "app.mqtt.username",
            "LUMEN_MQTT_SENHA" to "app.mqtt.password",
            "LUMEN_MQTT_ISOLADO" to "app.mqtt.broker-isolado",
            "LUMEN_MQTT_TOPICO" to "app.mqtt.topic-events",
            "LUMEN_DEV_SENHA" to "lumen.dev.senha"
        )
        private val DO_BROKER = setOf("LUMEN_MQTT_USUARIO", "LUMEN_MQTT_SENHA", "LUMEN_MQTT_ISOLADO", "LUMEN_MQTT_TOPICO")

        fun doArquivoLocal(caminho: Path = Path.of("src/main/resources/application.properties")): LeitorDeDesenvolvimento {
            val arquivo = Properties()
            if (Files.exists(caminho)) Files.newInputStream(caminho).use(arquivo::load)
            return LeitorDeDesenvolvimento(arquivo)
        }
    }
}
