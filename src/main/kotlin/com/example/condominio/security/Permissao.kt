package com.example.condominio.security

import com.example.condominio.model.PapelCondominio
import com.example.condominio.model.PapelCondominio.MORADOR
import com.example.condominio.model.PapelCondominio.PORTARIA
import com.example.condominio.model.PapelCondominio.SINDICO

/**
 * Matriz de permissões locais. [adminPlataforma] diz se o administrador global dispensa vínculo;
 * dados de visitantes e o controle físico de acesso sempre exigem papel no condomínio.
 * Em permissões limitadas à unidade, quem é apenas MORADOR só alcança as próprias unidades.
 */
enum class Permissao(
    val papeis: Set<PapelCondominio>,
    val adminPlataforma: Boolean = true,
    val exigeCondominioVerificado: Boolean = false
) {
    VER_CONDOMINIO(setOf(MORADOR, PORTARIA, SINDICO)),
    ADMINISTRAR_CONDOMINIO(setOf(SINDICO)),
    GERENCIAR_MEMBROS(setOf(SINDICO)),
    CONSULTAR_MEMBROS(setOf(PORTARIA, SINDICO)),
    GERENCIAR_UNIDADES(setOf(SINDICO)),
    GERENCIAR_AREAS(setOf(SINDICO)),

    /** Todas as reservas do condomínio. O morador consulta apenas as próprias. */
    CONSULTAR_RESERVAS(setOf(PORTARIA, SINDICO)),
    RESERVAR(setOf(MORADOR, SINDICO)),
    GERENCIAR_RESERVAS(setOf(SINDICO)),

    CONSULTAR_ENCOMENDAS(setOf(MORADOR, PORTARIA, SINDICO)),
    REGISTRAR_ENCOMENDAS(setOf(PORTARIA)),
    /** Ocorrências são relatos de pessoas do condomínio: o administrador global só age com vínculo. */
    REGISTRAR_OCORRENCIAS(setOf(MORADOR, PORTARIA, SINDICO), adminPlataforma = false),
    GERENCIAR_OCORRENCIAS(setOf(SINDICO), adminPlataforma = false),

    /** Limitada às unidades em que o morador é responsável financeiro. */
    CONSULTAR_COBRANCAS(setOf(MORADOR, SINDICO)),
    GERENCIAR_FINANCEIRO(setOf(SINDICO)),

    CONSULTAR_VISITAS(setOf(MORADOR, PORTARIA, SINDICO), adminPlataforma = false),
    AUTORIZAR_VISITAS(setOf(MORADOR, PORTARIA, SINDICO), adminPlataforma = false),
    REGISTRAR_ACESSO(setOf(PORTARIA, SINDICO), adminPlataforma = false),

    CONSULTAR_DISPOSITIVOS(setOf(PORTARIA, SINDICO), adminPlataforma = false, exigeCondominioVerificado = true),
    CONFIGURAR_DISPOSITIVOS(setOf(SINDICO), adminPlataforma = false, exigeCondominioVerificado = true),
    /** Um síndico que também opera a portaria precisa receber o papel PORTARIA. */
    OPERAR_PORTAO(setOf(PORTARIA), adminPlataforma = false, exigeCondominioVerificado = true)
}
