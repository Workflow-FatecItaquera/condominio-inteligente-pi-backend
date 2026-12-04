package com.example.condominio

import com.example.condominio.model.PapelCondominio
import com.example.condominio.model.PapelGlobal
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.springframework.boot.test.context.SpringBootTest
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import javax.imageio.ImageIO

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = [
    "spring.datasource.url=jdbc:h2:mem:fotocadastro;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "app.mqtt.enabled=false"
])
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class FotoCadastroTests : ApoioDeTeste() {

    private val cliente = HttpClient.newHttpClient()

    private lateinit var sindico: Pessoa
    private lateinit var morador: Pessoa
    private lateinit var porteiro: Pessoa
    private lateinit var sindicoSul: Pessoa
    private lateinit var admin: Pessoa
    private var norte = 0L
    private var sul = 0L
    private var area = 0L

    private fun png(cor: Int): ByteArray {
        val imagem = BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB)
        imagem.setRGB(0, 0, cor)
        return ByteArrayOutputStream().also { ImageIO.write(imagem, "png", it) }.toByteArray()
    }

    private fun enviar(caminho: String, quem: Pessoa, bytes: ByteArray, metodo: String = "POST"): Int {
        val divisa = "divisa-de-teste"
        val corpo = ByteArrayOutputStream().apply {
            write("--$divisa\r\nContent-Disposition: form-data; name=\"arquivo\"; filename=\"f.png\"\r\n".toByteArray())
            write("Content-Type: image/png\r\n\r\n".toByteArray())
            write(bytes)
            write("\r\n--$divisa--\r\n".toByteArray())
        }.toByteArray()
        val pedido = HttpRequest.newBuilder(URI.create("http://localhost:$porta$caminho"))
            .header("Content-Type", "multipart/form-data; boundary=$divisa")
            .header("Authorization", "Bearer ${quem.token}")
            .method(metodo, HttpRequest.BodyPublishers.ofByteArray(corpo))
        return cliente.send(pedido.build(), HttpResponse.BodyHandlers.ofString()).statusCode()
    }

    private fun baixar(caminho: String, quem: Pessoa?): HttpResponse<ByteArray> {
        val pedido = HttpRequest.newBuilder(URI.create("http://localhost:$porta$caminho"))
        quem?.let { pedido.header("Authorization", "Bearer ${it.token}") }
        return cliente.send(pedido.build(), HttpResponse.BodyHandlers.ofByteArray())
    }

    @BeforeAll
    fun preparar() {
        val n = condominio("Fotos Norte", "45000000000101")
        val s = condominio("Fotos Sul", "45000000000102")
        norte = n.id!!
        sul = s.id!!
        sindico = membro("sindico-fc", n, PapelCondominio.SINDICO)
        morador = membro("morador-fc", n, PapelCondominio.MORADOR)
        porteiro = membro("porteiro-fc", n, PapelCondominio.PORTARIA)
        sindicoSul = membro("sindicosul-fc", s, PapelCondominio.SINDICO)
        val conta = pessoa("admin-fc")
        usuarios.save(usuarios.findById(conta.id).get().copy(papelGlobal = PapelGlobal.ADMIN))
        admin = conta
        assertEquals(201, status("POST", "/api/areascomuns", sindico,
            """{"condominioId":$norte,"nome":"Salão","tipo":"Festa","capacidade":20}"""))
        area = ler("/api/areascomuns", sindico).first().get("id").asLong()
    }

    @Test
    fun `quem ainda nao participa ve a foto somente pela busca`() {
        val leste = condominio("Vitrine Leste", "45000000000103")
        val id = leste.id!!
        val dono = membro("sindico-vitrine", leste, PapelCondominio.SINDICO)
        assertEquals(201, enviar("/api/condominios/$id/foto", dono, png(7)))

        val caminho = "/api/primeiro-acesso/condominios/$id/foto"
        assertEquals(caminho, ler("/api/primeiro-acesso/condominios?q=Vitrine", sindicoSul).single().get("fotoUrl").asText())
        assertEquals(200, baixar(caminho, sindicoSul).statusCode())
        assertNotEquals(200, baixar("/api/condominios/$id/foto", sindicoSul).statusCode())
        assertTrue(baixar(caminho, null).statusCode() in listOf(401, 403))
        assertEquals(404, baixar("/api/primeiro-acesso/condominios/$sul/foto", sindico).statusCode())

        condominios.save(condominios.findById(id).get().copy(visivelNaBusca = false))
        assertEquals(404, baixar(caminho, sindicoSul).statusCode())
    }

    @Test
    fun `cada pessoa gerencia somente a propria foto de perfil`() {
        val primeira = png(1)
        assertEquals(201, enviar("/api/usuarios/me/foto", morador, primeira))
        assertEquals(200, enviar("/api/usuarios/me/foto", morador, png(2), "PUT"))
        val eu = ler("/api/usuarios/me", morador)
        assertTrue(eu.get("temFoto").asBoolean())
        assertEquals("/api/usuarios/me/foto", eu.get("fotoUrl").asText())
        assertEquals(200, baixar("/api/usuarios/me/foto", morador).statusCode())
        assertEquals(401, baixar("/api/usuarios/me/foto", null).statusCode())

        assertNotEquals(201, enviar("/api/usuarios/${morador.id}/foto", admin, png(3)))
        assertNotEquals(201, enviar("/api/usuarios/${morador.id}/foto", sindico, png(3)))
        assertEquals(404, baixar("/api/usuarios/me/foto", sindico).statusCode())

        val rota = "/api/usuarios/${morador.id}/foto"
        assertArrayEquals(png(2), baixar(rota, sindico).body())
        assertArrayEquals(png(2), baixar(rota, porteiro).body())
        assertEquals(404, baixar(rota, sindicoSul).statusCode())
        assertTrue(ler("/api/usuarios/${morador.id}", sindico).get("temFoto").asBoolean())

        assertEquals(204, status("DELETE", "/api/usuarios/me/foto", morador))
        assertEquals(404, baixar(rota, sindico).statusCode())
        assertFalse(ler("/api/usuarios/me", morador).get("temFoto").asBoolean())
    }

    @Test
    fun `foto do condominio segue a administracao e nao atravessa condominios`() {
        val rota = "/api/condominios/$norte/foto"
        assertEquals(403, enviar(rota, morador, png(4)))
        assertEquals(403, enviar(rota, porteiro, png(4)))
        assertEquals(403, enviar(rota, sindicoSul, png(4)))
        assertEquals(201, enviar(rota, sindico, png(4)))
        assertEquals(403, enviar(rota, admin, png(9), "PUT"))
        assertEquals(200, enviar(rota, sindico, png(5), "PUT"))
        assertArrayEquals(png(5), baixar(rota, morador).body())
        assertEquals(403, baixar(rota, sindicoSul).statusCode())
        assertEquals(rota, ler("/api/condominios/$norte", morador).get("fotoUrl").asText())
        assertFalse(ler("/api/condominios/$sul", sindicoSul).get("temFoto").asBoolean())
        assertEquals(404, baixar("/api/condominios/$sul/foto", sindicoSul).statusCode())
        assertEquals(403, status("DELETE", rota, morador))
        assertEquals(204, status("DELETE", rota, sindico))
        assertEquals(404, baixar(rota, morador).statusCode())
    }

    @Test
    fun `foto da area comum exige a gestao das areas e o condominio certo`() {
        val rota = "/api/condominios/$norte/areascomuns/$area/foto"
        assertEquals(403, enviar(rota, morador, png(6)))
        assertEquals(403, enviar(rota, sindicoSul, png(6)))
        assertEquals(404, enviar("/api/condominios/$sul/areascomuns/$area/foto", sindicoSul, png(6)))
        assertEquals(415, enviar(rota, sindico, "texto".toByteArray()))
        assertEquals(201, enviar(rota, sindico, png(6)))
        assertArrayEquals(png(6), baixar(rota, morador).body())
        assertEquals(403, baixar(rota, sindicoSul).statusCode())
        assertEquals(404, baixar("/api/condominios/$sul/areascomuns/$area/foto", sindicoSul).statusCode())
        val naLista = ler("/api/areascomuns", morador).first { it.get("id").asLong() == area }
        assertEquals(rota, naLista.get("fotoUrl").asText())
        assertEquals(204, status("DELETE", rota, sindico))
        assertFalse(ler("/api/areascomuns/$area", sindico).get("temFoto").asBoolean())
    }
}
