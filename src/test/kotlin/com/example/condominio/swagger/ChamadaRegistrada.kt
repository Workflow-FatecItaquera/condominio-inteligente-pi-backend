package com.example.condominio.swagger

import java.io.File
import java.time.LocalDateTime

/** Uma chamada HTTP feita a um controller e a resposta recebida. */
data class ChamadaRegistrada(
    val titulo: String,
    val metodo: String,
    val caminho: String,
    val corpoRequisicao: String?,
    val autenticado: Boolean,
    val status: Int,
    val corpoResposta: String
)

/**
 * Registra as chamadas dos testes em `build/swagger-evidencias/chamadas.md`,
 * como evidência de quais endpoints foram chamados e o que responderam.
 */
object RegistroDeChamadas {

    private val arquivo = File("build/swagger-evidencias/chamadas.md")
    private var iniciado = false

    @Synchronized
    fun registrar(chamada: ChamadaRegistrada) {
        if (!iniciado) {
            arquivo.parentFile.mkdirs()
            arquivo.writeText(
                "# Chamadas aos controllers (testes do Swagger/OpenAPI)\n\n" +
                    "Gerado em ${LocalDateTime.now()}\n\n"
            )
            iniciado = true
        }
        val corpo = chamada.corpoResposta.let { if (it.length > 600) it.take(600) + " ...(truncado)" else it }
        arquivo.appendText(
            buildString {
                appendLine("## ${chamada.titulo}")
                appendLine()
                appendLine("- Requisição: `${chamada.metodo} ${chamada.caminho}`")
                appendLine("- Header Authorization (Bearer): ${if (chamada.autenticado) "sim" else "não"}")
                if (chamada.corpoRequisicao != null) {
                    appendLine("- Corpo enviado:")
                    appendLine("```json")
                    appendLine(chamada.corpoRequisicao.trim())
                    appendLine("```")
                }
                appendLine("- Status recebido: **${chamada.status}**")
                appendLine("- Corpo da resposta:")
                appendLine("```")
                appendLine(corpo.ifBlank { "(vazio)" })
                appendLine("```")
                appendLine()
            }
        )
    }
}
