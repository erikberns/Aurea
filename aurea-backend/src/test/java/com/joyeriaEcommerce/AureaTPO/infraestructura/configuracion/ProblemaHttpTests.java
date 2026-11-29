package com.joyeriaEcommerce.AureaTPO.infraestructura.configuracion;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class ProblemaHttpTests {

    @Test
    void escaparProtegeComillasBarrasYCaracteresDeControl() {
        assertThat(ProblemaHttp.escapar("a\"b\\c\nd")).isEqualTo("a\\\"b\\\\c\\u000ad");
        assertThat(ProblemaHttp.escapar("sin cambios")).isEqualTo("sin cambios");
    }

    @Test
    void escribeElCuerpoEnFormatoProblemDetails() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/\"prueba\"");
        MockHttpServletResponse response = new MockHttpServletResponse();
        ProblemaHttp.escribir(request, response, 403, "acceso-denegado", "Acceso denegado", "Sin permiso");
        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentType()).startsWith("application/problem+json");
        assertThat(response.getContentAsString())
                .contains("\"type\":\"https://aurea.local/problemas/acceso-denegado\"")
                .contains("\"status\":403")
                .contains("\"instance\":\"/api/\\\"prueba\\\"\"");
    }

    @Test
    void siLaRespuestaYaSeEnvioNoLaModifica() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        response.setCommitted(true);
        ProblemaHttp.escribir(new MockHttpServletRequest(), response, 401, "no-autenticado", "No autenticado", "x");
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getContentAsString()).isEmpty();
    }
}
