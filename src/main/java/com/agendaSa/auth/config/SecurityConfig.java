package com.agendaSa.auth.config;

import com.agendaSa.auth.service.IdentidadeGoogleService;
import com.agendaSa.usuarios.repository.UsuarioRepository;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.*;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.oidc.user.*;
import org.springframework.security.core.context.*;
import org.springframework.security.web.*;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.*;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.web.cors.*;
import java.io.IOException;
import java.util.*;

@Configuration(proxyBeanMethods = false)
public class SecurityConfig {
    public static final String CONVITE_PENDENTE = "convitePendente";
    public static final String CONVITE_STATE = "conviteState:";

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, ClientRegistrationRepository clients,
            IdentidadeGoogleService identidades, UsuarioRepository usuarios,
            @Value("${app.frontend-url}") String frontendUrl) throws Exception {
        var contextRepository = new HttpSessionSecurityContextRepository();
        var resolver = new DefaultOAuth2AuthorizationRequestResolver(clients, "/oauth2/authorization");
        OAuth2AuthorizationRequestResolver convites = new OAuth2AuthorizationRequestResolver() {
            private OAuth2AuthorizationRequest contextualizar(jakarta.servlet.http.HttpServletRequest request, OAuth2AuthorizationRequest auth) {
                if (auth != null) {
                    var session = request.getSession();
                    var hash = session.getAttribute(CONVITE_PENDENTE);
                    session.removeAttribute(CONVITE_PENDENTE);
                    if (hash != null) session.setAttribute(CONVITE_STATE + auth.getState(), hash);
                }
                return auth;
            }
            public OAuth2AuthorizationRequest resolve(jakarta.servlet.http.HttpServletRequest request) { return contextualizar(request, resolver.resolve(request)); }
            public OAuth2AuthorizationRequest resolve(jakarta.servlet.http.HttpServletRequest request, String id) { return contextualizar(request, resolver.resolve(request, id)); }
        };
        return http
                .cors(cors -> {})
                .csrf(csrf -> csrf.csrfTokenRepository(new HttpSessionCsrfTokenRepository()))
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .securityContext(context -> context.securityContextRepository(contextRepository))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED)
                        .sessionFixation(fixation -> fixation.changeSessionId()))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers("/oauth2/authorization/google", "/login/oauth2/code/google", "/convite/*",
                                "/api/v1/auth/csrf", "/api/v1/auth/status", "/error").permitAll()
                        .requestMatchers("/api/v1/usuarios/me", "/api/v1/usuarios/me/dados-pessoais").authenticated()
                        .requestMatchers("/api/v1/usuarios", "/api/v1/usuarios/**").hasRole("ADMIN")
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        .requestMatchers("/api/v1/integracoes/google-agenda/**", "/api/v1/integracoes/google-agenda").hasRole("PACIENTE")
                        .requestMatchers(HttpMethod.POST, "/api/v1/medicos", "/api/v1/medicos/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/v1/medicos/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/v1/medicos/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/v1/medicos/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/v1/medicos/*/bloqueios").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((req, res, ex) -> problem(res, 401))
                        .accessDeniedHandler((req, res, ex) -> {
                            if (ex instanceof CsrfException) csrfProblem(res);
                            else problem(res, 403);
                        }))
                .oauth2Login(oauth -> oauth.authorizationEndpoint(endpoint -> endpoint.authorizationRequestResolver(convites))
                        .successHandler((req, res, authentication) -> {
                            var session = req.getSession(false);
                            String key = CONVITE_STATE + req.getParameter("state");
                            String hash = session == null ? null : (String) session.getAttribute(key);
                            if (session != null) session.removeAttribute(key);
                            try {
                                OidcUser google = (OidcUser) authentication.getPrincipal();
                                var usuario = identidades.autenticar(google, hash);
                                var principal = new DefaultOidcUser(List.of(new SimpleGrantedAuthority("ROLE_" + usuario.getPerfil().name())),
                                        google.getIdToken(), google.getUserInfo());
                                var local = new OAuth2AuthenticationToken(principal, principal.getAuthorities(), "google");
                                var context = SecurityContextHolder.createEmptyContext();
                                context.setAuthentication(local);
                                SecurityContextHolder.setContext(context);
                                contextRepository.saveContext(context, req, res);
                                res.setHeader("Cache-Control", "no-store");
                                res.sendRedirect(frontendUrl);
                            } catch (org.springframework.security.oauth2.core.OAuth2AuthenticationException | org.springframework.dao.DataAccessException ex) {
                                AuthFailureDiagnostics.local(ex, hash != null);
                                SecurityContextHolder.clearContext();
                                if (session != null) session.invalidate();
                                loginFailure(res, frontendUrl);
                            }
                        })
                        .failureHandler((req, res, ex) -> {
                            SecurityContextHolder.clearContext();
                            var session = req.getSession(false);
                            AuthFailureDiagnostics.provider(ex, session != null
                                    && session.getAttribute(CONVITE_STATE + req.getParameter("state")) != null);
                            if (session != null) session.invalidate();
                            loginFailure(res, frontendUrl);
                        }))
                .logout(logout -> logout.logoutUrl("/api/v1/auth/logout").invalidateHttpSession(true)
                        .clearAuthentication(true).deleteCookies("JSESSIONID")
                        .logoutSuccessHandler((req, res, auth) -> res.setStatus(204)))
                .addFilterBefore(new UsuarioSessionFilter(usuarios), AuthorizationFilter.class)
                .build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(@Value("${app.cors.allowed-origins}") String origins) {
        var config = new CorsConfiguration();
        config.setAllowedOrigins(Arrays.stream(origins.split(",")).map(String::strip).filter(s -> !s.isEmpty()).toList());
        config.setAllowCredentials(true);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Content-Type", "Accept", "X-CSRF-TOKEN"));
        config.setExposedHeaders(List.of("Location"));
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    static void loginFailure(HttpServletResponse response, String frontendUrl) throws IOException {
        response.setHeader("Cache-Control", "no-store");
        response.sendRedirect(org.springframework.web.util.UriComponentsBuilder.fromUriString(frontendUrl)
                .replaceQueryParam("auth_error", "login_failed").build().toUriString());
    }

    static void csrfProblem(HttpServletResponse response) throws IOException {
        response.setStatus(403);
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Cache-Control", "no-store");
        response.setContentType("application/problem+json");
        response.getWriter().write("{\"type\":\"about:blank\",\"status\":403,\"title\":\"Acesso negado\",\"code\":\"csrf_invalid\",\"detail\":\"Atualize a sessão e tente novamente.\"}");
    }

    static void problem(HttpServletResponse response, int status) throws IOException {
        response.setStatus(status);
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Cache-Control", "no-store");
        response.setContentType("application/problem+json");
        response.getWriter().write("{\"type\":\"about:blank\",\"status\":" + status + ",\"title\":\"Acesso negado\",\"detail\":\"Não foi possível autorizar o acesso.\"}");
    }
}
