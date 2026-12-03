package com.example.condominio.service

import com.example.condominio.model.PapelGlobal
import com.example.condominio.model.StatusVinculo
import com.example.condominio.model.Usuario
import com.example.condominio.repository.UsuarioRepository
import com.example.condominio.repository.VinculoCondominioRepository
import com.example.condominio.repository.VinculoPapelRepository
import com.example.condominio.security.Papeis
import com.example.condominio.security.Permissao.CONSULTAR_MEMBROS
import com.example.condominio.security.Permissao.GERENCIAR_MEMBROS
import com.example.condominio.security.UserDetailImplementation
import com.example.condominio.security.acessoNegado
import org.springframework.security.core.userdetails.UserDetails
import org.springframework.security.core.userdetails.UserDetailsService
import org.springframework.security.core.userdetails.UsernameNotFoundException
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import java.time.Instant

@Service
class UsuarioService(
    private val repository: UsuarioRepository,
    private val passwordEncoder: PasswordEncoder,
    private val vinculos: VinculoCondominioRepository,
    private val papeisVinculo: VinculoPapelRepository,
    private val autorizacao: AutorizacaoCondominioService
) : UserDetailsService {

    override fun loadUserByUsername(email: String): UserDetails {
        val usuario = repository.findByEmail(email)
            ?: throw UsernameNotFoundException("Usuário não encontrado: $email")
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
        val consulta = autorizacao.escopo(CONSULTAR_MEMBROS)
        if (consulta.total) return usuarios
        val eu = requireNotNull(autorizacao.usuarioAtual().id)
        val visiveis = membros(consulta.condominios) + eu
        // O CPF só vai para a própria pessoa e para o síndico do condomínio dela.
        val comDocumento = membros(autorizacao.escopo(GERENCIAR_MEMBROS).condominios) + eu
        // A cópia sem CPF serve apenas para a resposta e nunca é salva.
        return usuarios.filter { it.id in visiveis }.map { if (it.id in comDocumento) it else it.copy(cpf = "") }
    }

    fun lerPorNome(nome: String): List<Usuario> = filtrar(repository.findByName(nome))

    fun cadastrar(usuario: Usuario): Boolean {
        if (repository.findByEmail(usuario.email) != null || repository.findByCpf(usuario.cpf) != null) {
            return false
        }
        val senhaCodificada = passwordEncoder.encode(usuario.senha) ?: return false
        repository.save(usuario.copy(senha = senhaCodificada))
        return true
    }

    fun lerTodos(): List<Usuario> = filtrar(repository.findAllByActiveTrue())

    fun lerPorId(id: Long): Usuario? =
        repository.findByIdAndActiveTrue(id)?.let { filtrar(listOf(it)).firstOrNull() }

    /** A conta é global: somente a própria pessoa ou o administrador da plataforma a alteram. */
    fun atualizar(id: Long, dados: Usuario): Boolean {
        val admin = autorizacao.ehAdminPlataforma()
        if (!admin && autorizacao.usuarioAtual().id != id) throw acessoNegado()
        val existente = repository.findById(id).orElse(null) ?: return false
        repository.save(
            existente.copy(
                nome = dados.nome,
                cpf = dados.cpf,
                telefone = dados.telefone,
                active = if (admin) dados.active else existente.active,
                foto = dados.foto,
                atualizadoEm = Instant.now()
            )
        )
        return true
    }

    /** Concede ou retira o papel de administrador da plataforma. */
    fun alterarPapelGlobal(id: Long, papel: PapelGlobal): Boolean {
        autorizacao.exigirAdminPlataforma()
        val existente = repository.findById(id).orElse(null) ?: return false
        repository.save(
            existente.copy(
                papelGlobal = papel,
                papeis = if (papel == PapelGlobal.ADMIN) Papeis.ADMIN else Papeis.MORADOR,
                atualizadoEm = Instant.now()
            )
        )
        return true
    }

    fun apagar(id: Long): Boolean {
        val usuario = repository.findByIdAndActiveTrue(id) ?: return false
        repository.save(usuario.copy(active = false, atualizadoEm = Instant.now()))
        return true
    }
}
