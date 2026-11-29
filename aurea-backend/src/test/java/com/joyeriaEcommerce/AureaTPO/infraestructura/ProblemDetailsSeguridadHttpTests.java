package com.joyeriaEcommerce.AureaTPO.infraestructura;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.joyeriaEcommerce.AureaTPO.infraestructura.configuracion.IJwtService;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * Eje C (Clase 15): los errores de seguridad 401 y 403 también salen en formato Problem Details (RFC 9457),
 * con el mismo type, title, status, detail e instance que el resto de los errores de la API.
 */
@SpringBootTest
class ProblemDetailsSeguridadHttpTests {

    private static final String TIPO = "https://aurea.local/problemas/";

    @Autowired WebApplicationContext context;
    @Autowired IJwtService jwt;
    MockMvc mvc;

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    private static void esProblema(ResultActions r, int status, String slug, String instancia) throws Exception {
        r.andExpect(status().is(status))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.type").value(TIPO + slug))
                .andExpect(jsonPath("$.instance").value(instancia))
                .andExpect(jsonPath("$.title").isNotEmpty())
                .andExpect(jsonPath("$.detail").isNotEmpty());
    }

    private String clienteRegistrado() throws Exception {
        String json = mvc.perform(get("/api/csrf")).andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(json, "$.token");
        String cabecera = JsonPath.read(json, "$.headerName");
        String email = UUID.randomUUID() + "@example.com";
        return mvc.perform(post("/api/usuarios")
                        .cookie(new jakarta.servlet.http.Cookie("XSRF-TOKEN", token)).header(cabecera, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Ana\",\"apellido\":\"Prueba\",\"email\":\"" + email
                                + "\",\"contrasena\":\"ClaveSegura123\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getHeader(HttpHeaders.AUTHORIZATION);
    }

    @Test
    void sinSesionResponde401ConProblemDetails() throws Exception {
        esProblema(mvc.perform(get("/api/ordenes")), 401, "no-autenticado", "/api/ordenes");
    }

    @Test
    void tokenAlteradoResponde401ConProblemDetails() throws Exception {
        esProblema(mvc.perform(get("/api/ordenes").header(HttpHeaders.AUTHORIZATION, "Bearer token.alterado.invalido")),
                401, "token-invalido", "/api/ordenes");
    }

    @Test
    void tokenDeUnUsuarioInexistenteResponde401ConProblemDetails() throws Exception {
        String huerfano = jwt.generateToken("no-existe-" + UUID.randomUUID() + "@example.com", "ROLE_ADMIN");
        esProblema(mvc.perform(get("/api/ordenes").header(HttpHeaders.AUTHORIZATION, "Bearer " + huerfano)),
                401, "token-invalido", "/api/ordenes");
    }

    @Test
    void clienteEnUnaOperacionDeAdministradorResponde403ConProblemDetails() throws Exception {
        String cliente = clienteRegistrado();
        esProblema(mvc.perform(get("/api/ordenes").header(HttpHeaders.AUTHORIZATION, cliente)),
                403, "acceso-denegado", "/api/ordenes");
    }

    @Test
    void clienteEnUnaRutaProtegidaPorUrlResponde403ConProblemDetails() throws Exception {
        String cliente = clienteRegistrado();
        esProblema(mvc.perform(get("/actuator/env").header(HttpHeaders.AUTHORIZATION, cliente)),
                403, "acceso-denegado", "/actuator/env");
    }

    @Test
    void pedidoSinTokenCsrfResponde403ConProblemDetails() throws Exception {
        esProblema(mvc.perform(post("/api/usuarios").contentType(MediaType.APPLICATION_JSON).content("{}")),
                403, "csrf-invalido", "/api/usuarios");
    }
}
