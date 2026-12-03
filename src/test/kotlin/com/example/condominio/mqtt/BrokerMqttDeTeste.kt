package com.example.condominio.mqtt

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/**
 * Broker MQTT 3.1.1 mínimo, somente para testes e demonstração local: escuta apenas em 127.0.0.1,
 * entrega mensagens QoS 0 e 1 e não guarda mensagens retidas nem sessões. Não é um broker de uso real.
 */
class BrokerMqttDeTeste(porta: Int = 0) : AutoCloseable {

    class Publicacao(val topico: String, val corpo: String, val qos: Int, val retida: Boolean)

    private val servidor = ServerSocket(porta, 50, InetAddress.getByName("127.0.0.1"))
    private val conexoes = CopyOnWriteArrayList<Conexao>()
    val publicacoes = CopyOnWriteArrayList<Publicacao>()

    /** Quando falso, publicações QoS 1 ficam sem PUBACK, como um broker que parou de responder. */
    @Volatile var confirmarPublicacoes = true

    val url: String get() = "tcp://127.0.0.1:${servidor.localPort}"

    init {
        thread(isDaemon = true, name = "broker-de-teste") {
            while (!servidor.isClosed) {
                val socket = try {
                    servidor.accept()
                } catch (e: IOException) {
                    break
                }
                val conexao = Conexao(socket)
                conexoes.add(conexao)
                thread(isDaemon = true) { conexao.atender() }
            }
        }
    }

    fun assinantes(topico: String): Int = conexoes.count { c -> c.filtros.any { combina(it, topico) } }

    fun derrubarConexoes() = conexoes.forEach { it.fechar() }

    override fun close() {
        runCatching { servidor.close() }
        derrubarConexoes()
    }

    private fun distribuir(topico: String, corpo: ByteArray) {
        conexoes.filter { c -> c.filtros.any { combina(it, topico) } }.forEach { destino ->
            val pacote = ByteArrayOutputStream()
            pacote.writeTexto(topico)
            pacote.write(corpo)
            destino.enviar(0x30, pacote.toByteArray())
        }
    }

    private fun combina(filtro: String, topico: String): Boolean {
        val esperado = filtro.split("/")
        val partes = topico.split("/")
        esperado.forEachIndexed { i, nivel ->
            if (nivel == "#") return true
            if (i >= partes.size || (nivel != "+" && nivel != partes[i])) return false
        }
        return esperado.size == partes.size
    }

    private fun ByteArrayOutputStream.writeTexto(texto: String) {
        val bytes = texto.toByteArray()
        write(bytes.size shr 8)
        write(bytes.size and 0xFF)
        write(bytes)
    }

    private fun DataInputStream.lerTexto(): String = ByteArray(readUnsignedShort()).also { readFully(it) }.decodeToString()

    private inner class Conexao(private val socket: Socket) {
        val filtros = CopyOnWriteArrayList<String>()

        fun atender() {
            try {
                val entrada = DataInputStream(BufferedInputStream(socket.getInputStream()))
                while (true) {
                    val cabecalho = entrada.readUnsignedByte()
                    var tamanho = 0
                    var casa = 0
                    do {
                        val b = entrada.readUnsignedByte()
                        tamanho += (b and 0x7F) shl casa
                        casa += 7
                    } while (b and 0x80 != 0 && casa < 28)
                    if (tamanho > 65_536) break
                    val corpo = ByteArray(tamanho).also { entrada.readFully(it) }
                    if (!tratar(cabecalho, corpo)) break
                }
            } catch (e: IOException) {
                // Conexão encerrada pelo outro lado.
            } finally {
                fechar()
            }
        }

        private fun tratar(cabecalho: Int, corpo: ByteArray): Boolean {
            val dados = DataInputStream(corpo.inputStream())
            when (cabecalho shr 4) {
                1 -> enviar(0x20, byteArrayOf(0, 0)) // CONNECT -> CONNACK aceito
                3 -> { // PUBLISH
                    val qos = (cabecalho shr 1) and 0x03
                    if (qos > 1) return false
                    val topico = dados.lerTexto()
                    val id = if (qos == 1) dados.readUnsignedShort() else 0
                    val mensagem = dados.readBytes()
                    publicacoes.add(Publicacao(topico, mensagem.decodeToString(), qos, cabecalho and 0x01 == 1))
                    distribuir(topico, mensagem)
                    if (qos == 1 && confirmarPublicacoes) enviar(0x40, byteArrayOf((id shr 8).toByte(), id.toByte()))
                }
                8 -> { // SUBSCRIBE -> SUBACK concedendo QoS 0
                    val id = dados.readUnsignedShort()
                    var quantidade = 0
                    while (dados.available() > 0) {
                        filtros.add(dados.lerTexto())
                        dados.readUnsignedByte()
                        quantidade++
                    }
                    enviar(0x90, byteArrayOf((id shr 8).toByte(), id.toByte()) + ByteArray(quantidade))
                }
                10 -> { // UNSUBSCRIBE
                    val id = dados.readUnsignedShort()
                    while (dados.available() > 0) filtros.remove(dados.lerTexto())
                    enviar(0xB0, byteArrayOf((id shr 8).toByte(), id.toByte()))
                }
                12 -> enviar(0xD0, ByteArray(0)) // PINGREQ
                14 -> return false // DISCONNECT
            }
            return true
        }

        @Synchronized
        fun enviar(cabecalho: Int, corpo: ByteArray) {
            try {
                val saida = ByteArrayOutputStream()
                saida.write(cabecalho)
                var resto = corpo.size
                do {
                    var b = resto and 0x7F
                    resto = resto shr 7
                    if (resto > 0) b = b or 0x80
                    saida.write(b)
                } while (resto > 0)
                saida.write(corpo)
                socket.getOutputStream().apply { write(saida.toByteArray()); flush() }
            } catch (e: IOException) {
                fechar()
            }
        }

        fun fechar() {
            conexoes.remove(this)
            runCatching { socket.close() }
        }
    }
}
