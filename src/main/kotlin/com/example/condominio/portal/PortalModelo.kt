package com.example.condominio.portal

import com.example.condominio.model.Condominio
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import com.example.condominio.model.PapelCondominio
import com.example.condominio.security.requisicaoInvalida
import jakarta.validation.Validator
import org.springframework.stereotype.Component

/**
 * Contrato genérico que o portal do frontend consome: menu, listagem paginada, detalhe com ações
 * permitidas e formulários enviados como texto. Os recursos apenas adaptam os serviços de domínio,
 * que continuam sendo os únicos a decidir permissão e isolamento.
 */
interface ItemDeMenu {
    /** Posição no menu. */
    val ordem: Int

    /** Nulo quando o item não deve aparecer. É só apresentação: não autoriza nada. */
    fun menu(contexto: ContextoMenu): ItemMenu?
}

interface RecursoPortal : ItemDeMenu {
    val id: String

    /** Somente o que a sessão alcança. */
    fun listar(): List<RegistroPortal>

    fun detalhar(id: Long): RegistroPortal?

    fun criar(dados: DadosPortal): Long = throw operacaoIndisponivel()

    fun atualizar(id: Long, dados: DadosPortal): Unit = throw operacaoIndisponivel()

    fun excluir(id: Long): Unit = throw operacaoIndisponivel()

    fun agir(id: Long, operacao: String, dados: DadosPortal): Unit = throw operacaoIndisponivel()
}

fun operacaoIndisponivel() = requisicaoInvalida("Operação não disponível para este registro")

class ContextoMenu(
    val condominioId: Long?,
    val papeis: Set<PapelCondominio>,
    val admin: Boolean,
    /** A conta é de administrador, mesmo quando a tela escolheu um perfil local. */
    val contaAdmin: Boolean = admin
) {
    fun eh(vararg aceitos: PapelCondominio) = admin || aceitos.any { it in papeis }
    val participa get() = admin || papeis.isNotEmpty()
}

data class CampoPortal(
    val nome: String,
    val obrigatorio: Boolean = true,
    val tipo: String = "String",
    val referencia: String? = null,
    val opcoes: List<String>? = null
)

data class ItemMenu(
    val id: String,
    val titulo: String,
    val icone: String,
    val criar: Boolean = false,
    val campos: List<CampoPortal> = emptyList(),
    /** Indicam quais ícones o cliente desenha nas listagens. Cada operação é validada de novo no serviço. */
    val editar: Boolean = false,
    val excluir: Boolean = false
)

class RegistroPortal(
    val id: Long,
    val titulo: String,
    val status: String = "",
    val campos: Map<String, Any?> = emptyMap(),
    val referencias: Map<String, String> = emptyMap(),
    val acoes: List<String> = emptyList(),
    val podeEditar: Boolean = false,
    val podeExcluir: Boolean = false,
    /** Usado no filtro por condomínio da listagem. Nulo: aparece em qualquer filtro. */
    val condominioId: Long? = null
) {
    fun corresponde(busca: String) = busca.isBlank() ||
        (listOf(titulo, status) + campos.values.map { it?.toString().orEmpty() } + referencias.values)
            .any { it.contains(busca.trim(), ignoreCase = true) }

    fun json(): Map<String, Any?> = linkedMapOf<String, Any?>("id" to id, "tituloExibicao" to titulo, "status" to status).apply {
        putAll(campos)
        put("referenciasExibicao", referencias)
        put("acoes", acoes)
        put("podeEditar", podeEditar)
        put("podeExcluir", podeExcluir)
    }
}

/** Corpo dos formulários do portal: todos os valores chegam como texto e campos vazios vêm em branco. */
class DadosPortal(private val valores: Map<String, Any?>) {
    fun texto(nome: String): String? = valores[nome]?.toString()?.trim()?.takeIf { it.isNotEmpty() }

    fun obrigatorio(nome: String): String = texto(nome) ?: throw requisicaoInvalida("Informe o campo $nome")

    fun numero(nome: String): Long? =
        texto(nome)?.let { it.toLongOrNull() ?: throw requisicaoInvalida("O campo $nome precisa ser um número") }

    fun numeroObrigatorio(nome: String): Long = numero(nome) ?: throw requisicaoInvalida("Informe o campo $nome")

    fun inteiro(nome: String): Int = numeroObrigatorio(nome).let {
        if (it < Int.MIN_VALUE || it > Int.MAX_VALUE) throw requisicaoInvalida("O campo $nome está fora do limite")
        it.toInt()
    }

    fun digitos(nome: String): String? = texto(nome)?.filter(Char::isDigit)
}

class DadosInvalidos(val erros: Map<String, String>) : RuntimeException("Dados inválidos")

/** Aplica aos formulários do portal as mesmas validações dos DTOs da API. */
@Component
class ValidadorPortal(private val validador: Validator) {
    fun <T : Any> validar(objeto: T): T {
        val falhas = validador.validate(objeto)
        if (falhas.isNotEmpty()) throw DadosInvalidos(falhas.associate { it.propertyPath.toString() to it.message })
        return objeto
    }
}

/** O portal exibe data e hora como recebe: os instantes vão no fuso do condomínio. */
fun Instant.noHorarioDe(condominio: Condominio): String =
    atZone(runCatching { ZoneId.of(condominio.fusoHorario) }.getOrDefault(ZoneId.of("America/Sao_Paulo")))
        .toLocalDateTime().truncatedTo(ChronoUnit.SECONDS).toString()
