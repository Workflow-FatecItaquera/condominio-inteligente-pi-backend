package com.example.condominio.security

import com.example.condominio.service.AutorizacaoCondominioService
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.stereotype.Component
import org.springframework.web.method.HandlerMethod
import org.springframework.web.servlet.HandlerInterceptor
import org.springframework.web.servlet.HandlerMapping

/** Marca a rota aninhada que contas ainda sem vínculo podem chamar (ex.: solicitar ingresso). */
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class PermiteSemVinculo

/**
 * Rede de segurança de toda rota /api/condominios/{cid}/...: sem vínculo ativo, nada passa.
 * Não substitui a verificação da permissão específica em cada serviço.
 */
@Component
class CondominioMembroInterceptor(
    private val autorizacao: AutorizacaoCondominioService
) : HandlerInterceptor {

    private val rotaAninhada = Regex("""^/api/condominios/\{([A-Za-z0-9_]+)(?::[^}]*)?}/.+""")

    override fun preHandle(request: HttpServletRequest, response: HttpServletResponse, handler: Any): Boolean {
        if (handler !is HandlerMethod || handler.hasMethodAnnotation(PermiteSemVinculo::class.java)) return true
        val padrao = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE)?.toString() ?: return true
        val variavel = rotaAninhada.find(padrao)?.groupValues?.get(1) ?: return true
        val valores = request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE) as? Map<*, *>
        val condominioId = valores?.get(variavel)?.toString()?.toLongOrNull() ?: throw naoEncontrado()
        autorizacao.exigirMembro(condominioId)
        return true
    }
}
