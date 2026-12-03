package com.example.condominio.service

import com.example.condominio.model.Condominio
import com.example.condominio.model.StatusVerificacao
import com.example.condominio.repository.CondominioRepository
import com.example.condominio.security.Permissao.ADMINISTRAR_CONDOMINIO
import com.example.condominio.security.Permissao.VER_CONDOMINIO
import org.springframework.stereotype.Service
import java.time.Instant

@Service
class CondominioService(
    private val repository: CondominioRepository,
    private val autorizacao: AutorizacaoCondominioService
) {

    fun lerTodos(): List<Condominio> {
        val escopo = autorizacao.escopo(VER_CONDOMINIO)
        return if (escopo.total) repository.findAllByActiveTrue()
        else repository.findAllById(escopo.condominios).filter { it.active }
    }

    fun lerPorId(id: Long): Condominio? =
        repository.findById(id).orElse(null)?.takeIf { autorizacao.pode(it.id, VER_CONDOMINIO) }

    fun lerPorNome(nome: String): List<Condominio> {
        val escopo = autorizacao.escopo(VER_CONDOMINIO)
        return repository.findByName(nome).filter { escopo.inclui(it.id) }
    }

    /** Cadastro pelo administrador global. O cadastro autônomo pelo síndico é etapa posterior. */
    fun cadastrar(condominio: Condominio): Condominio {
        autorizacao.exigirAdminPlataforma()
        return repository.save(
            condominio.copy(criadoPor = autorizacao.usuarioAtual(), statusVerificacao = StatusVerificacao.VERIFICADO)
        )
    }

    fun apagar(id: Long): Boolean {
        autorizacao.exigirAdminPlataforma()
        val condominio = repository.findByIdAndActiveTrue(id) ?: return false
        repository.save(condominio.copy(active = false, atualizadoEm = Instant.now()))
        return true
    }

    fun atualizar(id: Long, dados: Condominio): Boolean {
        val existente = lerPorId(id) ?: return false
        autorizacao.exigir(id, ADMINISTRAR_CONDOMINIO)
        repository.save(
            existente.copy(
                nome = dados.nome,
                rua = dados.rua,
                numero = dados.numero,
                bairro = dados.bairro,
                cidade = dados.cidade,
                cnpj = dados.cnpj,
                foto = dados.foto,
                // Arquivar ou reativar é decisão da plataforma.
                active = if (autorizacao.ehAdminPlataforma()) dados.active else existente.active,
                // Campos novos ausentes no corpo (clientes antigos) mantêm o valor atual.
                cep = dados.cep ?: existente.cep,
                uf = dados.uf ?: existente.uf,
                complemento = dados.complemento ?: existente.complemento,
                descricao = dados.descricao ?: existente.descricao,
                telefoneContato = dados.telefoneContato ?: existente.telefoneContato,
                emailContato = dados.emailContato ?: existente.emailContato,
                atualizadoEm = Instant.now()
            )
        )
        return true
    }
}
