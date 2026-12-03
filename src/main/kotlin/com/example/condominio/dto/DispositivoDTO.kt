package com.example.condominio.dto

import com.example.condominio.model.ModoTransporte
import com.example.condominio.model.StatusAtivacao
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import java.time.Instant

/** Impede "/", "+" e "#": o identificador entra no nome do tópico MQTT. */
const val FORMATO_DEVICE_ID = "^[A-Za-z0-9_-]{3,50}$"
private const val DEVICE_ID_INVALIDO = "Use de 3 a 50 letras, números, hífen ou sublinhado"
private const val CODIGO_INVALIDO = "O código de ativação precisa ter de 8 a 72 caracteres"

/** Registro feito pela plataforma: é o que torna um equipamento autorizado a ser ativado. */
data class DispositivoEstoqueRequest(
    @field:NotBlank @field:Pattern(regexp = FORMATO_DEVICE_ID, message = DEVICE_ID_INVALIDO)
    val identificadorExterno: String,
    @field:NotBlank @field:Size(max = 60) val numeroSerie: String,
    @field:Size(min = 8, max = 72, message = CODIGO_INVALIDO) val codigoAtivacao: String,
    @field:Size(max = 100) val nome: String? = null
)

data class LiberacaoRequest(
    @field:Size(min = 8, max = 72, message = CODIGO_INVALIDO) val codigoAtivacao: String
)

data class AtivacaoRequest(
    @field:NotBlank @field:Pattern(regexp = FORMATO_DEVICE_ID, message = DEVICE_ID_INVALIDO)
    val identificadorExterno: String,
    @field:NotBlank @field:Size(max = 72) val codigoAtivacao: String,
    @field:Size(max = 100) val nome: String? = null,
    @field:Size(max = 150) val localizacao: String? = null
)

data class DispositivoConfiguracaoRequest(
    @field:NotBlank @field:Size(max = 100) val nome: String,
    @field:Size(max = 150) val localizacao: String? = null,
    val areaComumId: Long? = null
)

data class ProdutoIoTDTOResponse(
    val id: Long, val codigo: String, val nome: String, val descricao: String, val disponivelParaVenda: Boolean
)

data class DispositivoDTOResponse(
    val id: Long,
    val deviceId: String,
    val nome: String,
    val localizacao: String?,
    val areaComumId: Long?,
    val condominioId: Long?,
    val produto: ProdutoIoTDTOResponse?,
    val numeroSerie: String?,
    val statusAtivacao: StatusAtivacao,
    val ativadoEm: Instant?,
    val macAddress: String?,
    val ipAddress: String?,
    val ultimoContatoEm: Instant?,
    /** Sempre DESCONHECIDA: o firmware não envia sinal periódico, silêncio não significa desligado. */
    val conectividade: String = "DESCONHECIDA",
    /** Último MOTION_DETECTED recebido enquanto o equipamento pertencia ao condomínio. */
    val ultimoMovimento: EventoDispositivoDTOResponse? = null
)

/** Resumo para a central de portaria decidir o que mostrar e se o botão de abertura fica ativo. */
data class SituacaoDispositivoDTOResponse(
    val dispositivo: DispositivoDTOResponse,
    val modoTransporte: ModoTransporte,
    val podeSolicitarAbertura: Boolean,
    /** Por que a abertura não está disponível para quem consultou; nulo quando está. */
    val motivoIndisponibilidade: String?
)
