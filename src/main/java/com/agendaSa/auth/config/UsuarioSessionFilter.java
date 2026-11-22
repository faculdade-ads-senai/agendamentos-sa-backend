package com.agendaSa.auth.config;

import com.agendaSa.usuarios.repository.UsuarioRepository;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.user.*;
import java.io.IOException;
import java.util.List;

// Não é bean: deve executar somente dentro da cadeia do Spring Security.
public class UsuarioSessionFilter extends OncePerRequestFilter {
    private final UsuarioRepository usuarios;
    public UsuarioSessionFilter(UsuarioRepository usuarios) { this.usuarios = usuarios; }
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof OAuth2AuthenticationToken oauth && oauth.getPrincipal() instanceof OidcUser google) {
            var usuario = usuarios.findByGoogleSub(google.getSubject()).filter(u -> u.isAtivo() && u.getAtivadoEm() != null);
            if (usuario.isEmpty()) {
                SecurityContextHolder.clearContext();
                if (request.getSession(false) != null) request.getSession(false).invalidate();
                SecurityConfig.problem(response, 401);
                return;
            }
            var principal = new DefaultOidcUser(List.of(new SimpleGrantedAuthority("ROLE_" + usuario.get().getPerfil().name())),
                    google.getIdToken(), google.getUserInfo());
            var context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(new OAuth2AuthenticationToken(principal, principal.getAuthorities(), "google"));
            SecurityContextHolder.setContext(context);
        }
        chain.doFilter(request, response);
    }
}