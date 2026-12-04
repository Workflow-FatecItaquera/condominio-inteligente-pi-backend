package com.example.condominio.service

import com.example.condominio.model.PapelCondominio
import com.example.condominio.model.StatusVinculo
import com.example.condominio.model.Usuario
import com.example.condominio.repository.UsuarioRepository
import com.example.condominio.repository.VinculoCondominioRepository
import com.example.condominio.repository.VinculoPapelRepository
import com.example.condominio.security.Permissao.CONSULTAR_MEMBROS
import com.example.condominio.security.Permissao.GERENCIAR_MEMBROS
import com.example.condominio.security.UserDetailImplementation
import com.example.condominio.security.acessoNegado
import com.example.condominio.security.conflito
import java.time.Instant
import org.springframework.security.core.userdetails.UserDetails
import org.springframework.security.core.userdetails.UserDetailsService
import org.springframework.security.core.userdetails.UsernameNotFoundException
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service

@Service
class UsuarioService(
    private val repository: UsuarioRepository,
    private val passwordEncoder: PasswordEncoder,
    private val vinculos: VinculoCondominioRepository,
    private val papeisVinculo: VinculoPapelRepository,
    private val autorizacao: AutorizacaoCondominioService
) : UserDetailsService {

    /** Procura primeiro o e-mail exato; contas antigas podem ter sido gravadas com maiúsculas. */
    fun porEmail(email: String): Usuario? {
        val limpo = email.trim()
        return repository.findByEmail(limpo) ?: repository.findFirstByEmailIgnoreCaseOrderById(limpo)
    }

    override fun loadUserByUsername(email: String): UserDetails {
        val usuario = porEmail(email) ?: throw UsernameNotFoundException("Usuário não encontrado")
        val papeisLocais = papeisVinculo
            .findAllByVinculoUsuarioIdAndVinculoStatus(requireNotNull(usuario.id), StatusVinculo.ATIVO)
            .filter { it.vinculo.condominio.habilitado() }
            .map { it.papel }
            .toSet()
        return UserDetailImplementation(usuario, papeisLocais)
    }

    fun registrarAcesso(id: Long) {
        val usuario = repository.findById(id).orElse(null) ?: return
        repository.save(usuario.copy(ultimoAcessoEm = Instant.now()))
    }

    /** Contas que a sessão pode consultar: a própria e, para portaria e síndico, os membros do condomínio. */
    private fun membros(condominios: Set<Long>): Set<Long> =
        vinculos.findAllByCondominioIdIn(condominios)
            .filter { it.status != StatusVinculo.ENCERRADO }
            .mapNotNull { it.usuario.id }
            .toSet()

    private fun filtrar(usuarios: List<Usuario>): List<Usuario> {
        val eu = requireNotNull(autorizacao.usuarioAtual().id)
        val visiveis = membros(autorizacao.escopo(CONSULTAR_MEMBROS).condominios) + eu
        // CPF e e-mail só vão para a própria pessoa e para o síndico do condomínio dela.
        val completos = membros(autorizacao.escopo(GERENCIAR_MEMBROS).condominios) + eu
        // A cópia sem esses dados serve apenas para a resposta e nunca é salva.
        return usuarios.filter { it.id in visiveis }.map { if (it.id in completos) it else it.copy(cpf = null, email = "") }
    }

    fun lerPorNome(nome: String): List<Usuario> = filtrar(repository.findByName(nome))

    fun motivoDeDuplicidade(email: String, cpf: String?): String? = when {
        porEmail(email) != null -> "O e-mail informado já está cadastrado."
        cpf != null && repository.findByCpf(cpf) != null -> "O CPF informado já está cadastrado."
        else -> null
    }

    fun cadastrar(usuario: Usuario): Boolean {
        val email = usuario.email.trim().lowercase()
        if (motivoDeDuplicidade(email, usuario.cpf) != null) return false
        val senhaCodificada = passwordEncoder.encode(usuario.senha) ?: return false
        repository.save(usuario.copy(nome = usuario.nome.trim(), email = email, senha = senhaCodificada))
        return true
    }

    fun lerTodos(): List<Usuario> = filtrar(repository.findAllByActiveTrue())

    fun lerPorId(id: Long): Usuario? =
        repository.findByIdAndActiveTrue(id)?.let { filtrar(listOf(it)).firstOrNull() }

    private fun exigirPropriaConta(id: Long) {
        if (autorizacao.usuarioAtual().id != id) throw acessoNegado("Cada pessoa altera apenas a própria conta")
    }

    /** A conta é pessoal: papéis, vínculos e situação não mudam por aqui. */
    fun atualizar(id: Long, dados: Usuario): Boolean {
        exigirPropriaConta(id)
        val existente = repository.findById(id).orElse(null) ?: return false
        if (dados.cpf != existente.cpf && dados.cpf?.let(repository::findByCpf) != null) {
            throw conflito("O CPF informado já está cadastrado.")
        }
        repository.save(
            existente.copy(
                nome = dados.nome, cpf = dados.cpf, telefone = dados.telefone, foto = dados.foto,
                atualizadoEm = Instant.now()
            )
        )
        return true
    }

    /** Desativa a própria conta. Nenhum condomínio pode ficar sem um síndico ativo. */
    fun apagar(id: Long): Boolean {
        exigirPropriaConta(id)
        val usuario = repository.findByIdAndActiveTrue(id) ?: return false
        val unicoSindico = papeisVinculo.findAllByVinculoUsuarioIdAndVinculoStatus(id, StatusVinculo.ATIVO)
            .filter { it.papel == PapelCondominio.SINDICO && it.vinculo.condominio.habilitado() }
            .any { meu ->
                papeisVinculo.findAllByVinculoCondominioIdAndPapelAndVinculoStatus(
                    requireNotNull(meu.vinculo.condominio.id), PapelCondominio.SINDICO, StatusVinculo.ATIVO
                ).none { it.vinculo.usuario.id != id && it.vinculo.usuario.active }
            }
        if (unicoSindico) throw conflito("Indique outro síndico antes de desativar a conta")
        repository.save(usuario.copy(active = false, atualizadoEm = Instant.now()))
        return true
    }
}
