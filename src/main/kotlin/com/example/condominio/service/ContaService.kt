package com.example.condominio.service

import com.example.condominio.dto.ContaDTOResponse
import com.example.condominio.mapper.ContaMapper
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
    private val imagens: ImagemService,
    private val fotografias: ImagemArmazenadaRepository,
    private val mapper: ContaMapper
) {

    private fun conta(): Usuario = usuarios.findById(requireNotNull(autorizacao.usuarioAtual().id)).orElseThrow()

    fun resumo(): ContaDTOResponse {
        val usuario = conta()
        val id = requireNotNull(usuario.id)
        val meus = vinculos.findAllByUsuarioId(id).filter { it.status != StatusVinculo.ENCERRADO }.sortedBy { it.id }
        val papeisDe = meus.associate { v -> v.id to papeis.findAllByVinculoId(requireNotNull(v.id)).map { it.papel }.sorted() }
        val abertos = meus.filter { it.status == StatusVinculo.ATIVO && it.condominio.habilitado() }
        val fotos = if (abertos.isEmpty()) emptyMap() else
            fotografias.versoesDe(TipoDonoImagem.CONDOMINIO, abertos.map { requireNotNull(it.condominio.id) })
                .associate { it.donoId to it.sha256 }
        val acessiveis = abertos.map { mapper.toCondominioResponse(it, papeisDe[it.id].orEmpty(), fotos[it.condominio.id]) }

        val linhas = meus.flatMap { vinculo ->
            val situacao = when {
                vinculo.condominio.statusVerificacao == StatusVerificacao.REJEITADO -> "Recusado"
                vinculo.status == StatusVinculo.SUSPENSO || !vinculo.condominio.habilitado() -> "Suspenso"
                else -> "Aprovado"
            }
            val unidades = ocupacoes.findAllByVinculoIdAndFimEmIsNull(requireNotNull(vinculo.id)).map { it.apartamento }
            (unidades.ifEmpty { listOf(null) }).map {
                mapper.toVinculoResponse(vinculo.id, vinculo.condominio, it, papeisDe[vinculo.id].orEmpty(), situacao)
            }
        }
        val pedidos = solicitacoes.findAllByUsuarioId(id)
            .filter { it.status == StatusSolicitacao.PENDENTE || it.status == StatusSolicitacao.RECUSADA }
            .sortedByDescending { it.id }
            .distinctBy { Triple(it.condominio.id, it.papel, it.alvo) }
            .map {
                val situacao = if (it.status == StatusSolicitacao.PENDENTE) "Aguardando" else "Recusado"
                mapper.toVinculoResponse(null, it.condominio, it.apartamento, listOf(it.papel), situacao)
            }

        return mapper.toResponse(usuario, imagens.buscarPessoal(TipoDonoImagem.USUARIO, id), acessiveis, linhas + pedidos)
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
