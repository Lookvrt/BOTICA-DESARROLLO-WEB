package com.example.boticadesarrolloweb.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.DefaultRedirectStrategy;
import org.springframework.security.web.RedirectStrategy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.logout.CookieClearingLogoutHandler;
import org.springframework.security.web.session.HttpSessionEventPublisher;
import org.springframework.security.web.session.SessionInformationExpiredStrategy;

import java.nio.charset.StandardCharsets;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class    SecurityConfig {

    private final UserDetailsServiceImpl userDetailsService;
    private final CustomOAuth2UserService customOAuth2UserService;
    private final OAuth2LoginSuccessHandler oAuth2LoginSuccessHandler;
    private final OAuth2LoginFailureHandler oAuth2LoginFailureHandler;
    private final CustomAuthenticationFailureHandler customAuthenticationFailureHandler;

    // Definir REMEMBER_ME_KEY (o app.security.remember-me-key) para conservar las sesiones "recordarme"
    // entre reinicios. Si falta, se genera una clave aleatoria en cada arranque.
    @Value("${app.security.remember-me-key:#{T(java.util.UUID).randomUUID().toString()}}")
    private String rememberMeKey;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .authorizeHttpRequests(auth -> auth
                        // 1. Recursos estáticos y rutas públicas
                        .requestMatchers("/", "/login", "/login/otp-redirect", "/verificar-otp", "/reenviar-otp",
                                "/recuperar-clave", "/recuperar-clave/**",
                                "/oauth2/**", "/login/oauth2/**", "/error",
                                "/css/**", "/js/**", "/images/**", "/webjars/**").permitAll()

                        // 2. Módulos EXCLUSIVOS de ADMINISTRADOR
                        .requestMatchers("/dashboard", "/api/dashboard/**").hasRole("ADMINISTRADOR")
                        .requestMatchers("/usuarios", "/usuarios/**").hasRole("ADMINISTRADOR")
                        .requestMatchers("/reporte", "/reporte/**", "/api/reportes/**").hasRole("ADMINISTRADOR")

                        // 3. Módulos compartidos
                        .requestMatchers("/punto-de-venta", "/punto-de-venta/**").hasAnyRole("ADMINISTRADOR", "VENDEDOR")
                        .requestMatchers("/ventas", "/ventas/**").hasAnyRole("ADMINISTRADOR", "VENDEDOR")
                        .requestMatchers("/clientes", "/clientes/**").hasAnyRole("ADMINISTRADOR", "VENDEDOR")
                        .requestMatchers("/inventario", "/inventario/**").hasAnyRole("ADMINISTRADOR", "ALMACENERO")
                        .requestMatchers("/compras", "/compras/**").hasAnyRole("ADMINISTRADOR", "ALMACENERO")
                        .requestMatchers("/proveedores", "/proveedores/**").hasAnyRole("ADMINISTRADOR", "ALMACENERO")
                        .requestMatchers("/alertas", "/alertas/**").hasAnyRole("ADMINISTRADOR", "ALMACENERO")

                        .anyRequest().authenticated()
                )
                .exceptionHandling(exception -> exception
                        .accessDeniedPage("/login?denied=true")
                )
                .formLogin(form -> form
                        .loginPage("/login")
                        .loginProcessingUrl("/login")
                        .usernameParameter("usuario")
                        .passwordParameter("clave")
                        .successForwardUrl("/login/otp-redirect")
                        .failureHandler(customAuthenticationFailureHandler)
                        .permitAll()
                )
                .rememberMe(remember -> remember
                        .key(rememberMeKey)
                        .tokenValiditySeconds(86400 * 7)
                        .rememberMeParameter("remember-me")
                        .userDetailsService(userDetailsService)
                )
                .oauth2Login(oauth2 -> oauth2
                        .loginPage("/login")
                        .userInfoEndpoint(userInfo -> userInfo.userService(customOAuth2UserService))
                        .successHandler(oAuth2LoginSuccessHandler)
                        .failureHandler(oAuth2LoginFailureHandler)   // ← CAMBIO: antes era .failureUrl("/login?error=oauth2")
                )
                .logout(logout -> logout
                        .logoutUrl("/logout")
                        .logoutSuccessUrl("/login?logout=true")
                        .invalidateHttpSession(true)
                        .deleteCookies("JSESSIONID", "remember-me")
                        .permitAll()
                )
                .sessionManagement(session -> session
                        .maximumSessions(1)
                        .expiredSessionStrategy(sessionInformationExpiredStrategy())
                );

        return http.build();
    }

    @Bean
    public SessionInformationExpiredStrategy sessionInformationExpiredStrategy() {
        RedirectStrategy redirectStrategy = new DefaultRedirectStrategy();
        CookieClearingLogoutHandler cookieCleaner = new CookieClearingLogoutHandler("JSESSIONID", "remember-me");

        return event -> {
            HttpServletRequest request = event.getRequest();
            HttpServletResponse response = event.getResponse();

            cookieCleaner.logout(request, response, null);

            String accept = request.getHeader(HttpHeaders.ACCEPT);
            boolean esApi = request.getRequestURI().contains("/api/")
                    || (accept != null
                        && accept.contains(MediaType.APPLICATION_JSON_VALUE)
                        && !accept.contains(MediaType.TEXT_HTML_VALUE));

            if (esApi) {
                response.setStatus(HttpStatus.UNAUTHORIZED.value());
                response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                response.getWriter().write(
                        "{\"error\":\"Tu sesión se cerró porque se inició sesión con esta cuenta desde otro dispositivo o navegador.\"}");
                return;
            }

            redirectStrategy.sendRedirect(request, response, "/login?error=session_expired");
        };
    }

    @Bean
    public HttpSessionEventPublisher httpSessionEventPublisher() {
        return new HttpSessionEventPublisher();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }
}