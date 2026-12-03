package com.example.condominio.portal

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

@Configuration
class MenusDeCadastro {

    @Bean
    fun menuVisitantes(): ItemDeMenu = MenuDeCadastro(72) { c ->
        if (!c.temAcessoAVisitas()) null
        else ItemMenu("visitantes", "Visitantes", "pass", criar = true, editar = true, excluir = true)
    }

    @Bean
    fun menuVisitas(): ItemDeMenu = MenuDeCadastro(74) { c ->
        if (!c.temAcessoAVisitas()) null
        else ItemMenu("visitas", if (c.eh(PORTARIA, SINDICO)) "Visitas e acessos" else "Minhas visitas", "key", criar = true)
    }
}
