package com.example.condominio.portal

import com.example.condominio.model.PapelCondominio.MORADOR
import com.example.condominio.model.PapelCondominio.PORTARIA
import com.example.condominio.model.PapelCondominio.SINDICO
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/** Cadastros que o cliente opera pela API própria de cada módulo, sem passar pelo formato genérico do portal. */
class MenuDeCadastro(override val ordem: Int, private val item: (ContextoMenu) -> ItemMenu?) : ItemDeMenu {
    override fun menu(contexto: ContextoMenu) = item(contexto)
}

/** Dados de visitantes exigem vínculo: o administrador da plataforma não os acessa. */
private fun ContextoMenu.temAcessoAVisitas() = !contaAdmin && papeis.isNotEmpty()

/** Cadastro disponível a quem tem um dos papéis, com os mesmos direitos para gravar, editar e excluir. */
private fun cadastro(
    ordem: Int, id: String, titulo: String, icone: String,
    consulta: (ContextoMenu) -> Boolean, grava: (ContextoMenu) -> Boolean
) = MenuDeCadastro(ordem) { c ->
    if (!consulta(c)) null
    else ItemMenu(id, titulo, icone, criar = grava(c), editar = grava(c), excluir = grava(c))
}

@Configuration
class MenusDeCadastro {

    @Bean
    fun menuUsuarios(): ItemDeMenu = MenuDeCadastro(25) { c ->
        // A conta é global: a portaria e o síndico consultam os membros; só a plataforma cria e exclui contas.
        if (!c.eh(PORTARIA, SINDICO)) null
        else ItemMenu("usuarios", "Usuários", "person", criar = c.admin, editar = c.eh(SINDICO), excluir = c.admin)
    }

    @Bean
    fun menuReservas(): ItemDeMenu =
        cadastro(65, "reservas", "Reservas", "cal", { it.participa }, { it.eh(MORADOR, SINDICO) })

    @Bean
    fun menuCobrancas(): ItemDeMenu =
        cadastro(90, "cobrancas", "Cobranças", "wallet", { it.eh(MORADOR, SINDICO) }, { it.eh(SINDICO) })

    @Bean
    fun menuPagamentos(): ItemDeMenu =
        cadastro(100, "pagamentos", "Pagamentos registrados", "wallet", { it.eh(SINDICO) }, { it.eh(SINDICO) })

    @Bean
    fun menuDespesas(): ItemDeMenu =
        cadastro(110, "despesas", "Despesas", "chart", { it.eh(SINDICO) }, { it.eh(SINDICO) })

    @Bean
    fun menuVisitantes(): ItemDeMenu = MenuDeCadastro(72) { c ->
        if (!c.temAcessoAVisitas()) null
        else ItemMenu("visitantes", "Visitantes", "pass", criar = true, editar = true, excluir = true)
    }

    @Bean
    fun menuVisitas(): ItemDeMenu = MenuDeCadastro(74) { c ->
        if (!c.temAcessoAVisitas()) null
        else ItemMenu("visitas", if (c.eh(PORTARIA, SINDICO)) "Visitas e acessos" else "Minhas visitas", "clock", criar = true)
    }
}
