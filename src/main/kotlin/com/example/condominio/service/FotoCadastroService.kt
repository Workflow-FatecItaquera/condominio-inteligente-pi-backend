package com.example.condominio.service

import com.example.condominio.model.*
import com.example.condominio.repository.AreaComumRepository
import com.example.condominio.repository.CondominioRepository
import com.example.condominio.repository.ImagemArmazenadaRepository
import com.example.condominio.security.Permissao.ADMINISTRAR_CONDOMINIO
import com.example.condominio.security.Permissao.GERENCIAR_AREAS
import com.example.condominio.security.Permissao.VER_CONDOMINIO
import com.example.condominio.security.naoEncontrado
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.multipart.MultipartFile

/**
 * Fotografias de perfil, de condomínio e de área comum, na mesma tabela das fotos de visitantes, cada
 * uma com a permissão do próprio cadastro:
 * - perfil: somente a própria pessoa envia e remove; vê quem pode consultar a conta;
 * - condomínio: membros veem; o síndico altera;
 * - área comum: membros veem; quem gerencia as áreas altera.
 */
@Service
@Transactional(readOnly = true)
class FotoCadastroService(
    private val imagens: ImagemService,
    private val armazenadas: ImagemArmazenadaRepository,
    private val autorizacao: AutorizacaoCondominioService,
    private val usuarios: UsuarioService,
    private val condominios: CondominioRepository,
    private val areas: AreaComumRepository
) {
    private fun eu() = requireNotNull(autorizacao.usuarioAtual().id)

    /** Versão (sha256) das fotos dos donos informados. Quem chama já filtrou o que a sessão alcança. */
    fun versoes(tipo: TipoDonoImagem, donos: Collection<Long?>): Map<Long, String> {
        val ids = donos.filterNotNull()
        return if (ids.isEmpty()) emptyMap() else armazenadas.versoesDe(tipo, ids).associate { it.donoId to it.sha256 }
    }

    fun obterDeUsuario(id: Long): ImagemArmazenada {
        if (id != eu()) usuarios.lerPorId(id) ?: throw naoEncontrado()
        return imagens.buscarPessoal(TipoDonoImagem.USUARIO, id) ?: throw naoEncontrado("Usuário sem fotografia")
    }

    fun obterDoPerfil() = obterDeUsuario(eu())

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun enviarDoPerfil(arquivo: MultipartFile) = gravar(null, TipoDonoImagem.USUARIO, eu(), arquivo)

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun removerDoPerfil() {
        if (!imagens.removerPessoal(TipoDonoImagem.USUARIO, eu())) throw naoEncontrado("Usuário sem fotografia")
    }

    private fun condominio(cid: Long, permissao: com.example.condominio.security.Permissao): Condominio {
        autorizacao.exigir(cid, permissao)
        return condominios.findByIdAndActiveTrue(cid) ?: throw naoEncontrado()
    }

    fun obterDeCondominio(cid: Long): ImagemArmazenada {
        condominio(cid, VER_CONDOMINIO)
        return imagens.buscar(cid, TipoDonoImagem.CONDOMINIO, cid) ?: throw naoEncontrado("Condomínio sem fotografia")
    }

    /** Quem ainda não participa vê apenas a foto, e só dos condomínios que aceitam pedidos. */
    fun obterNaBusca(cid: Long): ImagemArmazenada {
        condominios.findByIdAndActiveTrue(cid)?.takeIf { it.habilitado() && it.visivelNaBusca } ?: throw naoEncontrado()
        return imagens.buscar(cid, TipoDonoImagem.CONDOMINIO, cid) ?: throw naoEncontrado("Condomínio sem fotografia")
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun enviarDeCondominio(cid: Long, arquivo: MultipartFile) =
        gravar(condominio(cid, ADMINISTRAR_CONDOMINIO), TipoDonoImagem.CONDOMINIO, cid, arquivo)

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun removerDeCondominio(cid: Long) {
        condominio(cid, ADMINISTRAR_CONDOMINIO)
        if (!imagens.remover(cid, TipoDonoImagem.CONDOMINIO, cid)) throw naoEncontrado("Condomínio sem fotografia")
    }

    private fun area(cid: Long, id: Long, permissao: com.example.condominio.security.Permissao): AreaComum {
        autorizacao.exigir(cid, permissao)
        return areas.findByIdAndCondominioIdAndActiveTrue(id, cid) ?: throw naoEncontrado()
    }

    fun obterDeArea(cid: Long, id: Long): ImagemArmazenada {
        area(cid, id, VER_CONDOMINIO)
        return imagens.buscar(cid, TipoDonoImagem.AREA_COMUM, id) ?: throw naoEncontrado("Área sem fotografia")
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun enviarDeArea(cid: Long, id: Long, arquivo: MultipartFile) =
        gravar(area(cid, id, GERENCIAR_AREAS).condominio, TipoDonoImagem.AREA_COMUM, id, arquivo)

    @Transactional(isolation = Isolation.READ_COMMITTED)
    fun removerDeArea(cid: Long, id: Long) {
        area(cid, id, GERENCIAR_AREAS)
        if (!imagens.remover(cid, TipoDonoImagem.AREA_COMUM, id)) throw naoEncontrado("Área sem fotografia")
    }

    /** O tamanho declarado é conferido antes de o arquivo ir para a memória. */
    private fun gravar(onde: Condominio?, tipo: TipoDonoImagem, donoId: Long, arquivo: MultipartFile): ImagemService.Salva {
        imagens.exigirTamanho(arquivo.size)
        return imagens.salvar(onde, tipo, donoId, arquivo.bytes)
    }
}
