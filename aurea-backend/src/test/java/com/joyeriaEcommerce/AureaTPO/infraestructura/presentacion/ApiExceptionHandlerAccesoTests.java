package com.joyeriaEcommerce.AureaTPO.infraestructura.presentacion;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

/** Un @PreAuthorize rechazado: sin sesión se informa 401 y con sesión, 403; siempre en Problem Details. */
class ApiExceptionHandlerAccesoTests {

    private final ApiExceptionHandler handler = new ApiExceptionHandler();
    private final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/ordenes");

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    private ResponseEntity<ProblemDetail> rechazar() {
        return handler.sinPermiso(new AccessDeniedException("denegado"), request);
    }

    @Test
    void sinAutenticacionSeInformaComo401() {
        ResponseEntity<ProblemDetail> r = rechazar();
        assertThat(r.getStatusCode().value()).isEqualTo(401);
        assertThat(r.getBody().getType().toString()).endsWith("/no-autenticado");
    }

    @Test
    void unUsuarioAnonimoTambienRecibe401() {
        SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken(
                "clave", "anonimo", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
        assertThat(rechazar().getStatusCode().value()).isEqualTo(401);
    }

    @Test
    void conSesionSeInformaComo403() {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated("cliente@example.com", null, List.of()));
        ResponseEntity<ProblemDetail> r = rechazar();
        assertThat(r.getStatusCode().value()).isEqualTo(403);
        assertThat(r.getBody().getType().toString()).endsWith("/acceso-denegado");
        assertThat(r.getBody().getInstance().toString()).isEqualTo("/api/ordenes");
    }
}
