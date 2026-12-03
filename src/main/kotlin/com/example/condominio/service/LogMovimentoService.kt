package com.example.condominio.service

import com.example.condominio.model.LogMovimento
import com.example.condominio.model.StatusAtivacao
import com.example.condominio.mqtt.LeitorDeEvento
import com.example.condominio.mqtt.MensagemInvalida
import com.example.condominio.mqtt.RelogioDosDispositivos
import com.example.condominio.mapper.LogMovimentoMapper
import com.example.condominio.repository.LogMovimentoRepository
import org.slf4j.LoggerFactory
import org.springframework.data.domain.Page
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant

/** Recebe, armazena e consulta os dados do sensor de movimento. */
@Service
class LogMovimentoService(
    private val repository: LogMovimentoRepository,
    private val mapper: LogMovimentoMapper,
    private val leitor: LeitorDeEvento,
    private val relogio: RelogioDosDispositivos,
    private val dispositivos: DispositivoService
) {

    private val log = LoggerFactory.getLogger(javaClass)

    // ----- Recebimento (sem sessão de usuário) -----

    /**
     * Valida e grava uma mensagem do broker. Mensagens retidas são ignoradas, porque seriam
     * regravadas como novas a cada reconexão.
     *
     * @throws MensagemInvalida quando a mensagem não segue o protocolo
     */
    @Transactional
    fun processarMensagem(topico: String, corpo: ByteArray, retida: Boolean): LogMovimento? {
        if (retida) return null
        val mensagem = leitor.ler(topico, corpo)
        val agora = Instant.now()
        val dispositivo = dispositivos.registrarContato(mensagem.deviceId, mensagem.macAddress, mensagem.ipAddress, agora)
        // O que o equipamento envia nunca escolhe o condomínio: vale a ativação feita pelo síndico.
        val condominio = dispositivo?.takeIf { it.statusAtivacao == StatusAtivacao.ATIVADO && it.active }?.condominio
        val salvo = repository.save(mapper.toModel(mensagem, relogio.agora(agora), dispositivo, condominio))
        log.info("Evento {} do dispositivo {} gravado", mensagem.eventType, mensagem.deviceId)
        return salvo
    }

    // ----- Consulta pelo condomínio -----

    fun eventosDoDispositivo(condominioId: Long, dispositivoId: Long, pagina: Int, tamanho: Int): Page<LogMovimento> {
        dispositivos.buscar(condominioId, dispositivoId)
        return repository.findByCondominioIdAndDispositivoIdAndActiveTrueOrderByReceivedAtDescIdDesc(
            condominioId, dispositivoId, pagina(pagina, tamanho)
        )
    }

    fun ultimoMovimento(condominioId: Long, dispositivoId: Long): LogMovimento? {
        dispositivos.buscar(condominioId, dispositivoId)
        return repository.findFirstByCondominioIdAndDispositivoIdAndEventTypeAndActiveTrueOrderByReceivedAtDescIdDesc(
            condominioId, dispositivoId, MOVIMENTO
        )
    }

    /** Histórico do condomínio, inclusive de equipamentos que depois saíram dele. */
    fun eventosDoCondominio(condominioId: Long, pagina: Int, tamanho: Int): Page<LogMovimento> {
        dispositivos.exigirConsulta(condominioId)
        return repository.findByCondominioIdAndActiveTrueOrderByReceivedAtDescIdDesc(condominioId, pagina(pagina, tamanho))
    }

    // ----- Consulta da plataforma (rotas antigas, restritas ao administrador) -----

    fun lerTodos(): List<LogMovimento> = repository.findAll()

    fun listarPorDispositivo(deviceId: String): List<LogMovimento> =
        repository.findByDeviceIdOrderByReceivedAtDescIdDesc(deviceId)

    private fun pagina(numero: Int, tamanho: Int) = PageRequest.of(numero.coerceAtLeast(0), tamanho.coerceIn(1, 100))

    companion object {
        const val MOVIMENTO = "MOTION_DETECTED"
    }
}
