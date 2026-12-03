package com.example.condominio.service

import com.example.condominio.dto.*
import com.example.condominio.model.AtivacaoDispositivo
import com.example.condominio.model.Dispositivo
import com.example.condominio.model.StatusAtivacao
import com.example.condominio.repository.AreaComumRepository
import com.example.condominio.repository.AtivacaoDispositivoRepository
import com.example.condominio.repository.DispositivoRepository
import com.example.condominio.security.*
import com.example.condominio.security.Permissao.CONFIGURAR_DISPOSITIVOS
import com.example.condominio.security.Permissao.CONSULTAR_DISPOSITIVOS
import org.springframework.beans.factory.annotation.Value
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant

@Service
class DispositivoService(
    private val repository: DispositivoRepository,
    private val ativacoes: AtivacaoDispositivoRepository,
    private val areas: AreaComumRepository,
    private val produtos: ProdutoIoTService,
    private val autorizacao: AutorizacaoCondominioService,
    private val senhas: PasswordEncoder,
    /** Teto de equipamentos desconhecidos guardados: o broker pode receber mensagens de qualquer um. */
    @Value("\${app.iot.limite-pendentes:50}") private val limitePendentes: Int
) {

    // ----- Plataforma -----

    fun listarTodos(status: StatusAtivacao?): List<Dispositivo> {
        autorizacao.exigirAdminPlataforma()
        return status?.let(repository::findAllByStatusAtivacaoOrderByIdentificadorExterno)
            ?: repository.findAllByOrderByIdentificadorExterno()
    }

    /** Autoriza um equipamento novo, ou um que até então só tinha aparecido no MQTT. */
    @Transactional
    fun registrarNoEstoque(dados: DispositivoEstoqueRequest): Dispositivo {
        autorizacao.exigirAdminPlataforma()
        val existente = repository.findByIdentificadorExterno(dados.identificadorExterno)
        if (existente != null && existente.statusAtivacao != StatusAtivacao.PENDENTE) {
            throw conflito("Este equipamento já está registrado")
        }
        val serie = dados.numeroSerie.trim()
        if (repository.existsByNumeroSerie(serie)) throw conflito("Número de série já registrado")
        val dispositivo = existente ?: Dispositivo(dados.identificadorExterno)
        dados.nome?.trim()?.ifBlank { null }?.let { dispositivo.nome = it }
        dispositivo.numeroSerie = serie
        dispositivo.produto = produtos.lumenAccess()
        dispositivo.codigoAtivacaoHash = senhas.encode(dados.codigoAtivacao)
        dispositivo.statusAtivacao = StatusAtivacao.DISPONIVEL
        return repository.save(dispositivo)
    }

    /** Devolve o equipamento ao estoque, com código novo. Só assim ele muda de condomínio. */
    @Transactional
    fun liberar(id: Long, dados: LiberacaoRequest): Dispositivo {
        autorizacao.exigirAdminPlataforma()
        val dispositivo = repository.findById(id).orElseThrow { naoEncontrado() }
        if (dispositivo.statusAtivacao == StatusAtivacao.PENDENTE) throw conflito("Registre o equipamento primeiro")
        encerrarAtivacao(dispositivo)
        dispositivo.condominio = null
        dispositivo.areaComum = null
        dispositivo.localizacao = null
        dispositivo.nome = dispositivo.identificadorExterno
        dispositivo.ativadoEm = null
        dispositivo.codigoAtivacaoHash = senhas.encode(dados.codigoAtivacao)
        dispositivo.statusAtivacao = StatusAtivacao.DISPONIVEL
        return repository.save(dispositivo)
    }

    // ----- Condomínio -----

    fun exigirConsulta(condominioId: Long) {
        autorizacao.exigir(condominioId, CONSULTAR_DISPOSITIVOS)
    }

    fun listar(condominioId: Long): List<Dispositivo> {
        exigirConsulta(condominioId)
        return repository.findAllByCondominioIdAndActiveTrueOrderByNome(condominioId)
    }

    fun buscar(condominioId: Long, id: Long): Dispositivo {
        autorizacao.exigir(condominioId, CONSULTAR_DISPOSITIVOS)
        return doCondominio(condominioId, id)
    }

    @Transactional
    fun ativar(condominioId: Long, dados: AtivacaoRequest): Dispositivo {
        val vinculo = autorizacao.exigir(condominioId, CONFIGURAR_DISPOSITIVOS).vinculoObrigatorio()
        val dispositivo = repository.findByIdentificadorExterno(dados.identificadorExterno)
        val resumo = dispositivo?.codigoAtivacaoHash
        // Mesma resposta para código errado e equipamento inexistente: não revela o que há no estoque.
        if (dispositivo == null || resumo == null || !senhas.matches(dados.codigoAtivacao, resumo)) {
            throw requisicaoInvalida("Equipamento ou código de ativação inválido")
        }
        if (dispositivo.statusAtivacao == StatusAtivacao.ATIVADO) throw conflito("Este equipamento já está ativado")
        val anterior = dispositivo.condominio
        if (anterior != null && anterior.id != condominioId) {
            throw conflito("Equipamento vinculado a outro condomínio: peça a liberação à plataforma")
        }
        dispositivo.condominio = vinculo.condominio
        dispositivo.statusAtivacao = StatusAtivacao.ATIVADO
        dispositivo.ativadoEm = Instant.now()
        dados.nome?.trim()?.ifBlank { null }?.let { dispositivo.nome = it }
        dados.localizacao?.trim()?.ifBlank { null }?.let { dispositivo.localizacao = it }
        val salvo = repository.saveAndFlush(dispositivo)
        ativacoes.save(AtivacaoDispositivo(salvo, vinculo.condominio, vinculo))
        return salvo
    }

    @Transactional
    fun configurar(condominioId: Long, id: Long, dados: DispositivoConfiguracaoRequest): Dispositivo {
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

    // ----- Contato recebido do equipamento (sem sessão de usuário) -----

    /**
     * Identifica quem publicou. Um desconhecido fica pendente, sem condomínio. Devolve nulo quando
     * o teto de pendentes foi atingido: o evento ainda é guardado, sem equipamento.
     */
    @Transactional
    fun registrarContato(deviceId: String, mac: String, ip: String, quando: Instant): Dispositivo? {
        val dispositivo = repository.findByIdentificadorExterno(deviceId)
            ?: if (repository.countByStatusAtivacao(StatusAtivacao.PENDENTE) >= limitePendentes) null
            else repository.save(Dispositivo(deviceId))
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
