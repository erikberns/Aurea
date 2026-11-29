package com.joyeriaEcommerce.AureaTPO.infraestructura.configuracion;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

        static final String SESION_VENCIDA = "Tu sesión venció. Iniciá sesión de nuevo: tu bolsa se conserva.";
        static final String SIN_PERMISO = "No tenés permiso para realizar esta acción.";

        private final AuthenticationProvider authenticationProvider;
        private final JwtAuthenticationFilter jwtAuthenticationFilter;
        private final IJwtService jwtService;

        public SecurityConfig(
                        AuthenticationProvider authenticationProvider,
                        JwtAuthenticationFilter jwtAuthenticationFilter,
                        IJwtService jwtService) {
                this.authenticationProvider = authenticationProvider;
                this.jwtAuthenticationFilter = jwtAuthenticationFilter;
                this.jwtService = jwtService;
        }

        @Bean
        SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
                return http
                                .cors(Customizer.withDefaults())
                                .csrf(csrf -> csrf
                                                .ignoringRequestMatchers(req -> {
                                                        String auth = req.getHeader(HttpHeaders.AUTHORIZATION);
                                                        return auth != null && auth.startsWith("Bearer ");
                                                })
                                                .csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                                                .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler()))
                                .authorizeHttpRequests(authorize -> authorize
                                                .requestMatchers("/api/csrf", "/api/usuarios/sesion", "/api/usuarios",
                                                                "/api/usuarios/autenticar", "/actuator/health",
                                                                "/actuator/info")
                                                .permitAll()
                                                // Contrato OpenAPI público (solo lectura): lo usan las pruebas de contrato.
                                                .requestMatchers(org.springframework.http.HttpMethod.GET,
                                                                "/v3/api-docs", "/v3/api-docs/**")
                                                .permitAll()
                                                .requestMatchers("/actuator/**").hasRole("ADMIN")
                                                .requestMatchers(org.springframework.http.HttpMethod.GET,
                                                                "/api/productos", "/api/productos/**")
                                                .permitAll()
                                                // HEAD es un GET sin cuerpo: el catálogo público también responde a HEAD.
                                                .requestMatchers(org.springframework.http.HttpMethod.HEAD,
                                                                "/api/productos", "/api/productos/**")
                                                .permitAll()
                                                .requestMatchers("/api/carrito/checkout").authenticated()
                                                .requestMatchers("/api/carrito", "/api/carrito/items",
                                                                "/api/carrito/items/*")
                                                .permitAll()
                                                .anyRequest().authenticated())
                                // 401 y 403 en formato Problem Details (RFC 9457), igual que el resto de los errores.
                                .exceptionHandling(errors -> errors
                                                .authenticationEntryPoint((req, res, ex) -> ProblemaHttp.escribir(req, res, 401,
                                                                "no-autenticado", "No autenticado", SESION_VENCIDA))
                                                .accessDeniedHandler((req, res, ex) -> {
                                                        if (ex instanceof CsrfException) {
                                                                ProblemaHttp.escribir(req, res, 403, "csrf-invalido", "Token CSRF inválido",
                                                                                "Falta el token CSRF o no es válido: recargá la página e intentá de nuevo.");
                                                        } else {
                                                                ProblemaHttp.escribir(req, res, 403, "acceso-denegado", "Acceso denegado",
                                                                                SIN_PERMISO);
                                                        }
                                                }))
                                .sessionManagement(session -> session
                                                .sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                                .authenticationProvider(authenticationProvider)
                                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                                .logout(logout -> logout
                                                .logoutUrl("/api/usuarios/salir")
                                                .addLogoutHandler((req, res, auth) -> {
                                                        String authHeader = req.getHeader(HttpHeaders.AUTHORIZATION);
                                                        if (authHeader != null && authHeader.startsWith("Bearer ")) {
                                                                jwtService.revokeToken(authHeader.substring(7).trim());
                                                        }
                                                        String cookieToken = JwtAuthenticationFilter.extractTokenFromCookie(req);
                                                        if (cookieToken != null) {
                                                                jwtService.revokeToken(cookieToken);
                                                        }
                                                })
                                                .invalidateHttpSession(true)
                                                .deleteCookies("JSESSIONID", "XSRF-TOKEN", JwtAuthenticationFilter.JWT_COOKIE_NAME)
                                                .logoutSuccessHandler((req, res, auth) -> res.setStatus(200)))
                                .build();
        }

        @Bean
        UrlBasedCorsConfigurationSource corsConfigurationSource(
                        @Value("${app.cors.allowed-origin:http://localhost:5173}") String allowedOrigin) {
                CorsConfiguration configuration = new CorsConfiguration();
                configuration.setAllowedOrigins(List.of(allowedOrigin));
                configuration.setAllowedMethods(List.of("GET", "POST", "PATCH", "OPTIONS", "PUT", "DELETE"));
                configuration.setAllowedHeaders(List.of("Content-Type", "Authorization", "X-XSRF-TOKEN",
                                "Idempotency-Key", "If-None-Match", "If-Match"));
                configuration.setExposedHeaders(List.of("Authorization", "ETag", "Idempotency-Replayed", "Retry-After"));
                configuration.setAllowCredentials(true);

                UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
                source.registerCorsConfiguration("/api/**", configuration);
                return source;
        }
}
