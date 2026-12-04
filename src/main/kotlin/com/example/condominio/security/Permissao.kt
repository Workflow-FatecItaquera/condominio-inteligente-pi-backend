package com.example.condominio.security

import com.example.condominio.model.PapelCondominio
import com.example.condominio.model.PapelCondominio.MORADOR
import com.example.condominio.model.PapelCondominio.PORTARIA
import com.example.condominio.model.PapelCondominio.SINDICO

/**
 * Matriz de permissões. Todas exigem vínculo ativo no condomínio: nenhum papel vale na plataforma inteira.
 * Em permissões limitadas à unidade, quem é apenas MORADOR só alcança as próprias unidades.
 */
enum class Permissao(val papeis: Set<PapelCondominio>) {
    VER_CONDOMINIO(setOf(MORADOR, PORTARIA, SINDICO)),
    ADMINISTRAR_CONDOMINIO(setOf(SINDICO)),
    GERENCIAR_MEMBROS(setOf(SINDICO)),
    /** A portaria recebe só o necessário para atender: nome, telefone e unidade. */
    CONSULTAR_MEMBROS(setOf(PORTARIA, SINDICO)),
    GERENCIAR_UNIDADES(setOf(SINDICO)),
    GERENCIAR_AREAS(setOf(SINDICO)),

    /** Todas as reservas do condomínio. O morador consulta apenas as próprias. */
    CONSULTAR_RESERVAS(setOf(SINDICO)),
    RESERVAR(setOf(MORADOR, SINDICO)),
    GERENCIAR_RESERVAS(setOf(SINDICO)),

    CONSULTAR_ENCOMENDAS(setOf(MORADOR, PORTARIA, SINDICO)),
    REGISTRAR_ENCOMENDAS(setOf(PORTARIA)),
    EXCLUIR_ENCOMENDAS(setOf(SINDICO)),

    REGISTRAR_OCORRENCIAS(setOf(MORADOR, PORTARIA, SINDICO)),
    GERENCIAR_OCORRENCIAS(setOf(SINDICO)),

    /** Limitada às unidades em que o morador é responsável financeiro. */
    CONSULTAR_COBRANCAS(setOf(MORADOR, SINDICO)),
    GERENCIAR_FINANCEIRO(setOf(SINDICO)),

    CONSULTAR_VISITAS(setOf(MORADOR, PORTARIA, SINDICO)),
    AUTORIZAR_VISITAS(setOf(MORADOR, PORTARIA, SINDICO)),
    CONSULTAR_AGENDA(setOf(PORTARIA, SINDICO)),
    /** Autorizar, recusar, registrar entrada e saída: quem opera a portaria. */
    REGISTRAR_ACESSO(setOf(PORTARIA)),

    CONSULTAR_DISPOSITIVOS(setOf(PORTARIA, SINDICO)),
    CONFIGURAR_DISPOSITIVOS(setOf(SINDICO)),
    /** Um síndico que também opera a portaria precisa receber o papel PORTARIA. */
    OPERAR_PORTAO(setOf(PORTARIA))
}
