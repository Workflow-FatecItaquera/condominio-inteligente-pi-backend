package com.example.condominio.service

import com.example.condominio.dto.AssociacaoDispositivoDTORequest
import com.example.condominio.dto.DispositivoConfiguracaoDTORequest
import com.example.condominio.model.AtivacaoDispositivo
import com.example.condominio.model.Dispositivo
import com.example.condominio.model.StatusAtivacao
import com.example.condominio.repository.AreaComumRepository
import com.example.condominio.repository.AtivacaoDispositivoRepository
import com.example.condominio.repository.DispositivoRepository
import com.example.condominio.security.Permissao.CONFIGURAR_DISPOSITIVOS
import com.example.condominio.security.Permissao.CONSULTAR_DISPOSITIVOS
import com.example.condominio.security.conflito
import com.example.condominio.security.naoEncontrado
import com.example.condominio.security.requisicaoInvalida
import java.time.Instant
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class DispositivoService(
    private val repository: DispositivoRepository,
    private val ativacoes: AtivacaoDispositivoRepository,
    private val areas: AreaComumRepository,
    private val produtos: ProdutoIoTService,
    private val autorizacao: AutorizacaoCondominioService,
    /** Teto de equipamentos desconhecidos guardados: o broker pode receber mensagens de qualquer um. */
    @Value("\${app.iot.limite-pendentes:50}") private val limitePendentes: Int
) {

    fun exigirConsulta(condominioId: Long) {
        autorizacao.exigir(condominioId, CONSULTAR_DISPOSITIVOS)
    }

    /** Condomínios cujos eventos a sessão pode consultar. */
    fun condominiosComConsulta(): Set<Long> = autorizacao.escopo(CONSULTAR_DISPOSITIVOS).condominios

    fun listar(condominioId: Long): List<Dispositivo> {
        exigirConsulta(condominioId)
        return repository.findAllByCondominioIdAndActiveTrueOrderByNome(condominioId)
    }

    fun buscar(condominioId: Long, id: Long): Dispositivo {
        exigirConsulta(condominioId)
        return doCondominio(condominioId, id)
    }

    /**
     * O síndico associa o equipamento pelo identificador gravado no programa do Arduino. O que está em
     * outro condomínio só muda depois que o síndico de lá o desvincular.
     */
    @Transactional
    fun associar(condominioId: Long, dados: AssociacaoDispositivoDTORequest): Dispositivo {
        val vinculo = autorizacao.exigir(condominioId, CONFIGURAR_DISPOSITIVOS).vinculoObrigatorio()
        val dispositivo = repository.findByIdentificadorExterno(dados.identificadorExterno)
            ?: Dispositivo(identificadorExterno = dados.identificadorExterno)
        val dono = dispositivo.condominio
        if (dono != null && dono.id != condominioId) {
            throw conflito("Este equipamento já está vinculado a outro condomínio.")
        }
        if (dono != null && dispositivo.statusAtivacao == StatusAtivacao.ATIVADO) {
            throw conflito("Este equipamento já está associado a este condomínio.")
        }
        dispositivo.condominio = vinculo.condominio
        dispositivo.statusAtivacao = StatusAtivacao.ATIVADO
        dispositivo.ativadoEm = Instant.now()
        dispositivo.produto = dispositivo.produto ?: produtos.lumenAccess()
        dispositivo.codigoAtivacaoHash = null
        dispositivo.active = true
        dados.nome?.trim()?.ifBlank { null }?.let { dispositivo.nome = it }
        dados.localizacao?.trim()?.ifBlank { null }?.let { dispositivo.localizacao = it }
        val salvo = repository.saveAndFlush(dispositivo)
        ativacoes.save(AtivacaoDispositivo(dispositivo = salvo, condominio = vinculo.condominio, ativadoPor = vinculo))
        return salvo
    }

    @Transactional
    fun configurar(condominioId: Long, id: Long, dados: DispositivoConfiguracaoDTORequest): Dispositivo {
        autorizacao.exigir(condominioId, CONFIGURAR_DISPOSITIVOS)
        val dispositivo = doCondominio(condominioId, id)
        dispositivo.nome = dados.nome.trim()
        dispositivo.localizacao = dados.localizacao?.trim()?.ifBlank { null }
        dispositivo.areaComum = dados.areaComumId?.let { areaId ->
            areas.findById(areaId).orElse(null)?.takeIf { it.condominio.id == condominioId }
                ?: throw requisicaoInvalida("Área comum não pertence a este condomínio")
        }
        return repository.save(dispositivo)
    }

    @Transactional
    fun desativar(condominioId: Long, id: Long): Dispositivo {
        autorizacao.exigir(condominioId, CONFIGURAR_DISPOSITIVOS)
        val dispositivo = doCondominio(condominioId, id)
        if (dispositivo.statusAtivacao != StatusAtivacao.ATIVADO) throw conflito("O equipamento não está ativado")
        encerrarAtivacao(dispositivo)
        dispositivo.statusAtivacao = StatusAtivacao.DESATIVADO
        return repository.save(dispositivo)
    }

    /** Solta o equipamento, que pode ser associado de novo. Os eventos já recebidos continuam onde estão. */
    @Transactional
    fun desvincular(condominioId: Long, id: Long) {
        autorizacao.exigir(condominioId, CONFIGURAR_DISPOSITIVOS)
        val dispositivo = doCondominio(condominioId, id)
        encerrarAtivacao(dispositivo)
        dispositivo.condominio = null
        dispositivo.areaComum = null
        dispositivo.localizacao = null
        dispositivo.nome = dispositivo.identificadorExterno
        dispositivo.ativadoEm = null
        dispositivo.statusAtivacao = StatusAtivacao.DISPONIVEL
        repository.save(dispositivo)
    }

    /**
     * Identifica quem publicou. Um desconhecido fica pendente, sem condomínio. Devolve nulo quando
     * o teto de pendentes foi atingido: o evento ainda é guardado, sem equipamento.
     */
    @Transactional
    fun registrarContato(deviceId: String, mac: String, ip: String, quando: Instant): Dispositivo? {
        val dispositivo = repository.findByIdentificadorExterno(deviceId)
            ?: if (repository.countByStatusAtivacao(StatusAtivacao.PENDENTE) >= limitePendentes) null
            else repository.save(Dispositivo(identificadorExterno = deviceId))
        dispositivo?.let { repository.registrarContato(requireNotNull(it.id), quando, mac, ip) }
        return dispositivo
    }

    private fun doCondominio(condominioId: Long, id: Long): Dispositivo =
        repository.findByIdAndCondominioIdAndActiveTrue(id, condominioId) ?: throw naoEncontrado()

    private fun encerrarAtivacao(dispositivo: Dispositivo) {
        val agora = Instant.now()
        ativacoes.findAllByDispositivoIdAndDesativadoEmIsNull(requireNotNull(dispositivo.id))
            .forEach { it.desativadoEm = agora; ativacoes.save(it) }
    }
}
