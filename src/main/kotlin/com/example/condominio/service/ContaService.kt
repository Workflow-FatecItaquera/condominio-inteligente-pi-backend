package com.example.condominio.service

import com.example.condominio.dto.CAMINHO_FOTO_DO_PERFIL
import com.example.condominio.model.*
import com.example.condominio.repository.*
import com.example.condominio.security.requisicaoInvalida
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant

/** Operações da própria conta. Nenhuma delas altera papéis, vínculos ou situação da conta. */
@Service
@Transactional
class ContaService(
    private val usuarios: UsuarioRepository,
    private val vinculos: VinculoCondominioRepository,
    private val papeis: VinculoPapelRepository,
    private val ocupacoes: VinculoApartamentoRepository,
    private val solicitacoes: SolicitacaoIngressoRepository,
    private val passwordEncoder: PasswordEncoder,
    private val autorizacao: AutorizacaoCondominioService,
    private val imagens: ImagemService
) {

    private fun conta(): Usuario = usuarios.findById(requireNotNull(autorizacao.usuarioAtual().id)).orElseThrow()

    /** Formato consumido por GET /api/usuarios/me (ver documentacao/CONTRATO_CORE.md). */
    fun resumo(): Map<String, Any?> {
        val usuario = conta()
        val id = requireNotNull(usuario.id)
        val meus = vinculos.findAllByUsuarioId(id).filter { it.status != StatusVinculo.ENCERRADO }.sortedBy { it.id }
        val papeisDe = meus.associate { v -> v.id to papeis.findAllByVinculoId(requireNotNull(v.id)).map { it.papel }.sorted() }
        val acessiveis = meus.filter { it.status == StatusVinculo.ATIVO && it.condominio.habilitado() }

        val linhas = meus.flatMap { vinculo ->
            val funcoes = papeisDe[vinculo.id].orEmpty()
            val situacao = when {
                vinculo.condominio.statusVerificacao == StatusVerificacao.REJEITADO -> "Recusado"
                vinculo.status == StatusVinculo.SUSPENSO || !vinculo.condominio.habilitado() -> "Suspenso"
                else -> "Aprovado"
            }
            fun linha(unidade: Apartamento?) = linhaDeVinculo(
                vinculo.id, vinculo.condominio, unidade,
                unidade?.let(::nomeDaUnidade) ?: descricaoSemUnidade(funcoes), funcoes.map { it.name }, situacao
            )
            val ocupadas = ocupacoes.findAllByVinculoIdAndFimEmIsNull(requireNotNull(vinculo.id))
            if (ocupadas.isEmpty()) listOf(linha(null)) else ocupadas.map { linha(it.apartamento) }
        }
        val pedidos = solicitacoes.findAllByUsuarioId(id)
            .filter { it.status == StatusSolicitacao.PENDENTE || it.status == StatusSolicitacao.RECUSADA }
            .sortedByDescending { it.id }
            .distinctBy { Triple(it.condominio.id, it.papel, it.alvo) }
            .map {
                linhaDeVinculo(
                    null, it.condominio, it.apartamento, it.apartamento?.let(::nomeDaUnidade) ?: "Portaria",
                    listOf(it.papel.name), if (it.status == StatusSolicitacao.PENDENTE) "Aguardando" else "Recusado"
                )
            }

        val fotografia = imagens.buscarPessoal(TipoDonoImagem.USUARIO, id)

        return linkedMapOf(
            "temFoto" to (fotografia != null), "fotoUrl" to fotografia?.let { CAMINHO_FOTO_DO_PERFIL },
            "fotoVersao" to fotografia?.sha256,
            "id" to id, "nome" to usuario.nome, "email" to usuario.email, "telefone" to usuario.telefone,
            "foto" to usuario.foto, "avisosAtivos" to usuario.avisosAtivos.toString(),
            "papelGlobal" to if (usuario.ehAdminPlataforma()) "ADMIN" else "USUARIO",
            "condominioId" to acessiveis.firstOrNull()?.condominio?.id,
            "condominios" to acessiveis.map {
                mapOf(
                    "id" to it.condominio.id, "nome" to it.condominio.nome,
                    "papeis" to papeisDe[it.id].orEmpty().map { p -> p.name },
                    "statusVerificacao" to it.condominio.statusVerificacao.name
                )
            },
            "vinculos" to linhas + pedidos
        )
    }

    private fun linhaDeVinculo(
        vinculoId: Long?, condominio: Condominio, unidade: Apartamento?, descricao: String,
        funcoes: List<String>, situacao: String
    ): Map<String, Any?> = linkedMapOf(
        "vinculoId" to vinculoId, "condominioId" to condominio.id, "condominio" to condominio.nome,
        "apartamentoId" to unidade?.id, "unidade" to descricao, "papeis" to funcoes, "status" to situacao
    )

    private fun descricaoSemUnidade(funcoes: List<PapelCondominio>) = when {
        PapelCondominio.SINDICO in funcoes -> "Administração"
        PapelCondominio.PORTARIA in funcoes -> "Portaria"
        else -> "Sem unidade"
    }

    fun atualizarPerfil(nome: String?, telefone: String?, foto: String?, avisosAtivos: String?) {
        val atual = conta()
        val novoNome = nome?.trim() ?: atual.nome
        if (novoNome.length !in 3..100) throw requisicaoInvalida("O nome precisa ter entre 3 e 100 caracteres")
        // Campo ausente mantém o valor; campo em branco apaga.
        val novoTelefone = if (telefone == null) atual.telefone else telefone.trim().ifEmpty { null }
        if (novoTelefone != null && novoTelefone.length !in 8..20) throw requisicaoInvalida("O telefone precisa ter entre 8 e 20 caracteres")
        val novaFoto = if (foto == null) atual.foto else foto.trim().ifEmpty { null }
        if (novaFoto != null && novaFoto.length > 255) throw requisicaoInvalida("O endereço da foto é longo demais")
        usuarios.save(
            atual.copy(
                nome = novoNome, telefone = novoTelefone, foto = novaFoto,
                avisosAtivos = avisosAtivos?.toBooleanStrictOrNull() ?: atual.avisosAtivos,
                atualizadoEm = Instant.now()
            )
        )
    }

    fun alterarSenha(atual: String, nova: String) {
        val usuario = conta()
        if (!passwordEncoder.matches(atual, usuario.senha)) throw requisicaoInvalida("A senha atual não confere")
        if (nova.length !in 8..50) throw requisicaoInvalida("A nova senha precisa ter entre 8 e 50 caracteres")
        val codificada = requireNotNull(passwordEncoder.encode(nova))
        usuarios.save(usuario.copy(senha = codificada, atualizadoEm = Instant.now()))
    }
}

fun nomeDaUnidade(unidade: Apartamento) = "Bloco ${unidade.bloco} · ${unidade.numero}"
