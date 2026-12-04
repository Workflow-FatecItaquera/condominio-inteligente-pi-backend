package com.example.condominio

import java.nio.file.Files
import java.nio.file.Path
import java.util.Properties

/** Valores da demonstração: a variável de ambiente quando existe, senão o `application.properties` local. */
class LeitorDeDesenvolvimento(
    private val arquivo: Properties,
    private val ambiente: (String) -> String? = System::getenv
) {

    fun ler(nome: String): String? {
        ambiente(nome)?.let { return it }
        // O tópico do arquivo pertence ao broker do arquivo: não acompanha outro informado por fora.
        if (nome == "LUMEN_MQTT_TOPICO" && ambiente("LUMEN_MQTT_URL") != null) return null
        return CAMPOS[nome]?.let(arquivo::getProperty)
    }

    companion object {
        private val CAMPOS = mapOf(
            "LUMEN_DB_URL" to "spring.datasource.url",
            "LUMEN_DB_USUARIO" to "spring.datasource.username",
            "LUMEN_DB_SENHA" to "spring.datasource.password",
            "LUMEN_DB_DIALETO" to "spring.jpa.properties.hibernate.dialect",
            "LUMEN_MQTT_URL" to "app.mqtt.broker-url",
            "LUMEN_MQTT_TOPICO" to "app.mqtt.topic-events",
            "LUMEN_DEV_SENHA" to "lumen.dev.senha"
        )

        fun doArquivoLocal(caminho: Path = Path.of("src/main/resources/application.properties")): LeitorDeDesenvolvimento {
            val arquivo = Properties()
            if (Files.exists(caminho)) Files.newInputStream(caminho).use(arquivo::load)
            return LeitorDeDesenvolvimento(arquivo)
        }
    }
}
