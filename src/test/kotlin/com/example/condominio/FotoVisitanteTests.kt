package com.example.condominio

import com.example.condominio.model.*
import com.example.condominio.repository.*
import com.example.condominio.service.ImagemService
import com.example.condominio.service.UsuarioService
import com.example.condominio.service.VinculoService
import jakarta.servlet.Filter
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.api.Assertions.*
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.HttpMethod
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.mock.web.MockMultipartFile
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import org.springframework.web.server.ResponseStatusException
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.UUID
import javax.imageio.ImageIO

@SpringBootTest(properties = [
    "spring.datasource.url=jdbc:h2:mem:fotosvisitante;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "app.mqtt.enabled=false"
])
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class FotoVisitanteTests {
    @Autowired private lateinit var web: WebApplicationContext
    @Autowired @Qualifier("springSecurityFilterChain") private lateinit var seguranca: Filter
    @Autowired private lateinit var json: ObjectMapper
    @Autowired private lateinit var condominios: CondominioRepository
    @Autowired private lateinit var apartamentos: ApartamentoRepository
    @Autowired private lateinit var contas: UsuarioService
    @Autowired private lateinit var usuarios: UsuarioRepository
    @Autowired private lateinit var vinculos: VinculoService
    @Autowired private lateinit var repositorioImagens: ImagemArmazenadaRepository
    @Autowired private lateinit var jdbc: JdbcTemplate
    private lateinit var mvc: MockMvc
    private lateinit var a: Condominio
    private lateinit var b: Condominio
    private lateinit var ap: Apartamento
    private lateinit var vizinho: Apartamento
    private lateinit var apB: Apartamento
    private lateinit var morador: String
    private lateinit var colega: String
    private lateinit var outro: String
    private lateinit var portaria: String
    private lateinit var sindico: String
    private lateinit var moradorB: String
    private lateinit var portariaB: String
    private lateinit var admin: String
    private lateinit var semVinculo: String
    private var sequencia = 10
    private val base get() = "/api/condominios/${a.id}"
    private val baseB get() = "/api/condominios/${b.id}"

    private fun conta(papel: PapelCondominio? = null, cond: Condominio? = null, unidade: Apartamento? = null,
                      global: Boolean = false): String {
        val n = sequencia++
        val email = "f$n@foto.test"
        val senha = UUID.randomUUID().toString()
        assertTrue(contas.cadastrar(Usuario(nome = "Pessoa $n", cpf = "913400" + n.toString().padStart(5, '0'),
            email = email, senha = senha)))
        val u = usuarios.findByEmail(email)!!
        if (global) usuarios.save(u.copy(papelGlobal = PapelGlobal.ADMIN))
        val vinculo = papel?.let { vinculos.vincular(u.id!!, cond!!.id!!, setOf(it)) }
        if (unidade != null) vinculos.associarApartamento(vinculo!!.id!!, unidade.id!!, TipoOcupacao.LOCATARIO)
        val login = executar("POST", "/auth/login", null, """{"email":"$email","senha":"$senha"}""")
        assertEquals(200, login.status)
        return login.contentAsString.trim('"')
    }

    @BeforeAll
    fun iniciar() {
        mvc = MockMvcBuilders.webAppContextSetup(web).addFilters<DefaultMockMvcBuilder>(seguranca).build()
        fun cond(nome: String, cnpj: String) = condominios.save(Condominio(nome = nome, cnpj = cnpj,
            rua = "Rua", bairro = "Centro", cidade = "SP", numero = 1, fusoHorario = "America/Sao_Paulo"))
        a = cond("Norte Foto", "41000000000001")
        b = cond("Sul Foto", "42000000000002")
        fun apt(c: Condominio, n: Int) = apartamentos.save(Apartamento(condominio = c, bloco = "A",
            numero = n, andar = "1", interfone = n.toString()))
        ap = apt(a, 101)
        vizinho = apt(a, 102)
        apB = apt(b, 101)
        morador = conta(PapelCondominio.MORADOR, a, ap)
        colega = conta(PapelCondominio.MORADOR, a, ap)
        outro = conta(PapelCondominio.MORADOR, a, vizinho)
        portaria = conta(PapelCondominio.PORTARIA, a)
        sindico = conta(PapelCondominio.SINDICO, a)
        moradorB = conta(PapelCondominio.MORADOR, b, apB)
        portariaB = conta(PapelCondominio.PORTARIA, b)
        admin = conta(global = true)
        semVinculo = conta()
    }

    private fun executar(metodo: String, caminho: String, token: String?, corpo: String? = null): MockHttpServletResponse =
        mvc.perform(request(HttpMethod.valueOf(metodo), caminho).contentType("application/json").also {
            if (token != null) it.header("Authorization", "Bearer $token")
            if (corpo != null) it.content(corpo)
        }).andReturn().response

    private fun enviar(metodo: HttpMethod, caminho: String, token: String?, bytes: ByteArray,
                       tipo: String = "image/jpeg", nome: String = "foto.jpg", campo: String = "arquivo"): MockHttpServletResponse {
        val pedido = multipart(metodo, caminho).file(MockMultipartFile(campo, nome, tipo, bytes))
        if (token != null) pedido.header("Authorization", "Bearer $token")
        return mvc.perform(pedido).andReturn().response
    }

    private fun corpo(r: MockHttpServletResponse): JsonNode = json.readTree(r.contentAsByteArray)

    private fun imagem(formato: String = "jpeg"): ByteArray {
        val saida = ByteArrayOutputStream()
        assertTrue(ImageIO.write(BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB), formato, saida))
        return saida.toByteArray()
    }

    /** JPEG válido completado até o tamanho pedido; o que vem depois do fim da imagem é ignorado. */
    private fun jpegDeTamanho(n: Int) = imagem("jpeg").also { assertTrue(it.size <= n) }.copyOf(n)

    /** Imagem com ruído, para que o arquivo cortado perca dados de pixels. */
    private fun ruido(formato: String): ByteArray {
        val sorteio = java.util.Random(7)
        val desenho = BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB)
        for (x in 0 until 64) for (y in 0 until 64) desenho.setRGB(x, y, sorteio.nextInt())
        val saida = ByteArrayOutputStream()
        assertTrue(ImageIO.write(desenho, formato, saida))
        return saida.toByteArray()
    }

    private fun visitante(rota: String = base, token: String = morador): Long {
        val doc = UUID.randomUUID().toString().take(16)
        val r = executar("POST", "$rota/visitantes", token,
            """{"nome":"Pessoa visitante","documento":"$doc","foto":"foto-teste.jpg"}""")
        assertEquals(201, r.status)
        return corpo(r)["id"].asLong()
    }

    private fun autorizar(p: Long, unidade: Apartamento = ap, token: String = morador) {
        val r = executar("POST", "$base/visitas", token, """{"visitanteId":$p,"apartamentoId":${unidade.id}}""")
        assertEquals(201, r.status)
    }

    private fun foto(p: Long, rota: String = base) = "$rota/visitantes/$p/foto"

    private fun comFoto(token: String = morador): Long =
        visitante(token = token).also { assertEquals(201, enviar(HttpMethod.POST, foto(it), token, imagem()).status) }

    @Test
    fun `envia JPEG, recupera os mesmos bytes e grava o binario no banco`() {
        val p = visitante()
        val bytes = imagem("jpeg")
        val r = enviar(HttpMethod.POST, foto(p), morador, bytes)
        assertEquals(201, r.status)
        val meta = corpo(r)
        assertEquals(p, meta["visitanteId"].asLong())
        assertEquals("image/jpeg", meta["contentType"].asString())
        assertEquals(bytes.size, meta["tamanho"].asInt())
        assertEquals(foto(p), meta["url"].asString())

        val g = executar("GET", foto(p), morador)
        assertEquals(200, g.status)
        assertEquals("image/jpeg", g.contentType)
        assertArrayEquals(bytes, g.contentAsByteArray)
        assertEquals("nosniff", g.getHeader("X-Content-Type-Options"))
        assertTrue(g.getHeader("Cache-Control")!!.contains("private"))
        assertNotNull(g.getHeader("ETag"))
        val gravado = jdbc.queryForObject("select octet_length(dados) from imagens_armazenadas where dono_id = ?",
            Long::class.javaObjectType, p)
        assertEquals(bytes.size.toLong(), gravado)
    }

    @Test
    fun `PUT substitui a foto por PNG e mantem uma unica linha`() {
        val p = visitante()
        assertEquals(201, enviar(HttpMethod.POST, foto(p), morador, imagem("jpeg")).status)
        fun versao() = corpo(executar("GET", "$base/visitantes/$p", morador))["fotoVersao"].asString()
        val anterior = versao()
        val png = imagem("png")
        val r = enviar(HttpMethod.PUT, foto(p), morador, png, tipo = "image/png", nome = "foto.png")
        assertEquals(200, r.status)
        assertEquals("image/png", corpo(r)["contentType"].asString())
        assertEquals(corpo(r)["sha256"].asString(), versao())
        assertTrue(anterior != versao(), "a versão acompanha a substituição")
        val g = executar("GET", foto(p), morador)
        assertEquals("image/png", g.contentType)
        assertArrayEquals(png, g.contentAsByteArray)
        assertEquals(1L, jdbc.queryForObject("select count(*) from imagens_armazenadas where dono_id = ?",
            Long::class.javaObjectType, p))
    }

    @Test
    fun `listagem e detalhe indicam a foto sem trazer bytes e preservam o campo foto`() {
        val com = comFoto()
        val sem = visitante()
        val lista = executar("GET", "$base/visitantes", morador)
        assertEquals(200, lista.status)
        val texto = lista.contentAsString
        assertFalse(texto.contains("\"dados\""), "bytes não podem aparecer na listagem")
        val itemCom = corpo(lista).first { it["id"].asLong() == com }
        val itemSem = corpo(lista).first { it["id"].asLong() == sem }
        assertTrue(itemCom["temFoto"].asBoolean())
        assertEquals(foto(com), itemCom["fotoUrl"].asString())
        assertEquals("foto-teste.jpg", itemCom["foto"].asString())
        assertFalse(itemSem["temFoto"].asBoolean())
        assertTrue(corpo(executar("GET", "$base/visitantes/$com", morador))["temFoto"].asBoolean())
    }

    @Test
    fun `formato e deduzido do conteudo, nao do que o cliente declara`() {
        val p = visitante()
        val texto = "isto nao e uma imagem".toByteArray()
        assertEquals(415, enviar(HttpMethod.POST, foto(p), morador, texto, tipo = "image/jpeg", nome = "x.jpg").status)
        assertEquals(415, enviar(HttpMethod.POST, foto(p), morador, "GIF89a123456".toByteArray(), tipo = "image/gif").status)
        assertEquals(404, executar("GET", foto(p), morador).status, "rejeitados não podem ficar gravados")

        val r = enviar(HttpMethod.POST, foto(p), morador, imagem("png"), tipo = "application/octet-stream", nome = "x.bin")
        assertEquals(201, r.status)
        assertEquals("image/png", corpo(r)["contentType"].asString())
    }

    @Test
    fun `arquivo vazio, campo ausente e corpo que nao e multipart sao recusados`() {
        val p = visitante()
        assertEquals(400, enviar(HttpMethod.POST, foto(p), morador, ByteArray(0)).status)
        val semCampo = enviar(HttpMethod.POST, foto(p), morador, imagem(), campo = "outro")
        assertEquals(400, semCampo.status)
        assertNotNull(corpo(semCampo)["mensagem"])
        assertEquals(415, executar("POST", foto(p), morador, "{}").status)
    }

    @Test
    fun `limite de 10 MB - exatamente 10 MB passa e 10 MB mais um byte recebe 413`() {
        val p = visitante()
        val grande = enviar(HttpMethod.POST, foto(p), morador, jpegDeTamanho(10_485_761))
        assertEquals(413, grande.status)
        assertNotNull(corpo(grande)["mensagem"])
        assertEquals(404, executar("GET", foto(p), morador).status)
        assertEquals(201, enviar(HttpMethod.POST, foto(p), morador, jpegDeTamanho(10_485_760)).status)
    }

    @Test
    fun `limite e configuravel`() {
        val bytes = imagem("jpeg")
        val servico = ImagemService(repositorioImagens, bytes.size.toLong(), 8)
        assertEquals("image/jpeg", servico.validar(bytes))
        val grande = assertThrows(ResponseStatusException::class.java) { servico.validar(bytes.copyOf(bytes.size + 1)) }
        assertEquals(413, grande.statusCode.value())
        val larga = assertThrows(ResponseStatusException::class.java) {
            ImagemService(repositorioImagens, 100_000L, 7).validar(bytes)
        }
        assertEquals(413, larga.statusCode.value())
    }

    @Test
    fun `arquivo corrompido ou cortado e recusado mesmo com assinatura correta`() {
        val p = visitante()
        val apenasAssinatura = ByteArray(200).also { it[0] = 0xFF.toByte(); it[1] = 0xD8.toByte(); it[2] = 0xFF.toByte() }
        val jpeg = ruido("jpeg")
        val png = ruido("png")
        for (bytes in listOf(apenasAssinatura, jpeg.copyOf(jpeg.size / 2), png.copyOf(png.size / 2), png.copyOf(8))) {
            assertEquals(415, enviar(HttpMethod.POST, foto(p), morador, bytes).status)
        }
        assertEquals(404, executar("GET", foto(p), morador).status)
        assertEquals(201, enviar(HttpMethod.POST, foto(p), morador, jpeg).status)
        assertEquals(200, enviar(HttpMethod.POST, foto(p), morador, png).status)
    }

    @Test
    fun `foto grande e reduzida a 4096 pixels e foto girada pela camera e endireitada`() {
        val p = visitante()
        val larga = ByteArrayOutputStream()
        ImageIO.write(BufferedImage(6000, 3000, BufferedImage.TYPE_INT_RGB), "jpeg", larga)
        assertEquals(201, enviar(HttpMethod.POST, foto(p), morador, larga.toByteArray()).status)
        val reduzida = ImageIO.read(ByteArrayInputStream(executar("GET", foto(p), morador).contentAsByteArray))
        assertEquals(4096 to 2048, reduzida.width to reduzida.height)

        val pequena = ByteArrayOutputStream()
        ImageIO.write(BufferedImage(40, 20, BufferedImage.TYPE_INT_RGB), "jpeg", pequena)
        val original = pequena.toByteArray()
        val exif = byteArrayOf(0xFF.toByte(), 0xE1.toByte(), 0x00, 0x22) +
            "Exif".toByteArray() + byteArrayOf(0, 0) +
            "MM".toByteArray() + byteArrayOf(0, 0x2A, 0, 0, 0, 8, 0, 1, 0x01, 0x12, 0, 3, 0, 0, 0, 1, 0, 6, 0, 0, 0, 0, 0, 0)
        val girada = original.copyOfRange(0, 2) + exif + original.copyOfRange(2, original.size)
        assertEquals(200, enviar(HttpMethod.POST, foto(p), morador, girada).status)
        val gravada = ImageIO.read(ByteArrayInputStream(executar("GET", foto(p), morador).contentAsByteArray))
        assertEquals(20 to 40, gravada.width to gravada.height)
    }

    @Test
    fun `dimensoes excessivas sao recusadas`() {
        val p = visitante()
        val saida = ByteArrayOutputStream()
        assertTrue(ImageIO.write(BufferedImage(10001, 2, BufferedImage.TYPE_BYTE_GRAY), "png", saida))
        val r = enviar(HttpMethod.POST, foto(p), morador, saida.toByteArray())
        assertEquals(413, r.status)
        assertEquals(404, executar("GET", foto(p), morador).status)
    }

    @Test
    fun `sem token 401, sem vinculo e administrador global 403`() {
        val p = comFoto()
        assertEquals(401, executar("GET", foto(p), null).status)
        assertEquals(401, enviar(HttpMethod.POST, foto(p), null, imagem()).status)
        for (token in listOf(semVinculo, admin)) {
            assertEquals(403, executar("GET", foto(p), token).status)
            assertEquals(403, enviar(HttpMethod.POST, foto(p), token, imagem()).status)
            assertEquals(403, executar("DELETE", foto(p), token).status)
        }
    }

    @Test
    fun `morador de unidade alheia nao ve nem altera a foto`() {
        val p = comFoto()
        assertEquals(403, executar("GET", foto(p), outro).status)
        assertEquals(403, enviar(HttpMethod.PUT, foto(p), outro, imagem()).status)
        assertEquals(403, executar("DELETE", foto(p), outro).status)
        assertEquals(200, executar("GET", foto(p), morador).status, "a foto continua intacta")
    }

    @Test
    fun `morador da unidade visitada ve a foto mas so autor, portaria e sindico alteram`() {
        val p = comFoto()
        assertEquals(403, executar("GET", foto(p), colega).status, "ainda sem visita para a unidade")
        autorizar(p)
        assertEquals(200, executar("GET", foto(p), colega).status)
        assertEquals(403, enviar(HttpMethod.PUT, foto(p), colega, imagem()).status)
        assertEquals(200, enviar(HttpMethod.PUT, foto(p), portaria, imagem("png"), tipo = "image/png").status)
        assertEquals(200, enviar(HttpMethod.PUT, foto(p), sindico, imagem()).status)
    }

    @Test
    fun `portaria recupera a foto dos visitantes esperados`() {
        val com = comFoto()
        val sem = visitante()
        autorizar(com)
        autorizar(sem)
        val esperadas = corpo(executar("GET", "$base/visitas/esperadas", portaria))
        val itemCom = esperadas.first { it["visitanteId"].asLong() == com }
        val itemSem = esperadas.first { it["visitanteId"].asLong() == sem }
        assertTrue(itemCom["temFoto"].asBoolean())
        assertEquals(foto(com), itemCom["fotoUrl"].asString())
        assertFalse(itemSem["temFoto"].asBoolean())
        val g = executar("GET", itemCom["fotoUrl"].asString(), portaria)
        assertEquals(200, g.status)
        assertTrue(g.contentAsByteArray.isNotEmpty())
        assertEquals(404, executar("GET", foto(sem), portaria).status)
        val visitasDaCasa = corpo(executar("GET", "$base/visitas", morador))
        val comMarca = visitasDaCasa.first { it["visitante"]["id"].asLong() == com }["visitante"]
        assertTrue(comMarca["temFoto"].asBoolean())
        assertEquals(foto(com), comMarca["fotoUrl"].asString())
        assertFalse(visitasDaCasa.first { it["visitante"]["id"].asLong() == sem }["visitante"]["temFoto"].asBoolean())
    }

    @Test
    fun `remover apaga a foto e a segunda remocao e 404`() {
        val p = comFoto()
        assertEquals(204, executar("DELETE", foto(p), morador).status)
        assertEquals(404, executar("GET", foto(p), morador).status)
        assertEquals(404, executar("DELETE", foto(p), morador).status)
        assertFalse(corpo(executar("GET", "$base/visitantes/$p", morador))["temFoto"].asBoolean())
        assertEquals(0L, jdbc.queryForObject("select count(*) from imagens_armazenadas where dono_id = ?",
            Long::class.javaObjectType, p))
    }

    @Test
    fun `visitante arquivado deixa de entregar a foto`() {
        val p = comFoto()
        assertEquals(200, executar("DELETE", "$base/visitantes/$p", morador).status)
        assertEquals(404, executar("GET", foto(p), morador).status)
        assertEquals(0L, jdbc.queryForObject("select count(*) from imagens_armazenadas where dono_id = ?",
            Long::class.javaObjectType, p))
    }

    @Test
    fun `condominio B nao alcanca a foto de visitante de A`() {
        val p = comFoto()
        for (token in listOf(moradorB, portariaB)) {
            assertEquals(403, executar("GET", foto(p), token).status)
            assertEquals(403, enviar(HttpMethod.PUT, foto(p), token, imagem()).status)
            assertEquals(403, executar("DELETE", foto(p), token).status)
        }
        assertEquals(404, executar("GET", foto(p, baseB), moradorB).status)
        assertEquals(404, executar("GET", foto(p, baseB), portariaB).status)
        assertEquals(404, enviar(HttpMethod.PUT, foto(p, baseB), moradorB, imagem()).status)
        assertEquals(404, executar("DELETE", foto(p, baseB), moradorB).status)
        assertEquals(200, executar("GET", foto(p), morador).status, "a foto de A continua intacta")
    }

    @Test
    fun `condominio A nao alcanca a foto de visitante de B e cada foto fica no seu condominio`() {
        val pB = visitante(baseB, moradorB)
        assertEquals(201, enviar(HttpMethod.POST, foto(pB, baseB), moradorB, imagem()).status)
        assertEquals(404, executar("GET", foto(pB), morador).status)
        assertEquals(404, executar("GET", foto(pB), portaria).status)
        assertEquals(404, enviar(HttpMethod.PUT, foto(pB), sindico, imagem()).status)
        assertEquals(b.id, jdbc.queryForObject("select condominio_id from imagens_armazenadas where dono_id = ?",
            Long::class.javaObjectType, pB))
    }
}
