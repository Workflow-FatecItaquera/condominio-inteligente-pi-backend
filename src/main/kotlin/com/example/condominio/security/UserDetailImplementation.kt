package com.example.condominio.security

import com.example.condominio.model.PapelCondominio
import com.example.condominio.model.Usuario
import org.springframework.security.core.GrantedAuthority
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.userdetails.UserDetails

class UserDetailImplementation(
    val usuario: Usuario,
    private val papeisLocais: Set<PapelCondominio> = emptySet()
) : UserDetails {

    override fun getPassword(): String {
        return usuario.senha
    }

    override fun getUsername(): String {
        return usuario.email
    }

    override fun isEnabled(): Boolean {
        return usuario.active
    }

    override fun getAuthorities(): Collection<GrantedAuthority> =
        papeisLocais.sorted().map { SimpleGrantedAuthority("ROLE_${it.name}") }

    override fun isCredentialsNonExpired(): Boolean { return true }
    override fun isAccountNonExpired(): Boolean { return true }
    override fun isAccountNonLocked(): Boolean { return true }
}
