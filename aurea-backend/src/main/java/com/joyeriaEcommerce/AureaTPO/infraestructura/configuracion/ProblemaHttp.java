package com.joyeriaEcommerce.AureaTPO.infraestructura.configuracion;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.springframework.http.MediaType;

/**
 * Escribe los errores de seguridad (401 y 403) en formato Problem Details (RFC 9457) desde los filtros de
 * Spring Security, donde todavía no actúa el {@code @RestControllerAdvice}. Usa el mismo formato que
 * {@code ApiExceptionHandler}: type, title, status, detail, instance y las extensiones mensaje y errores.
 */
public final class ProblemaHttp {

    private static final String TYPE_BASE = "https://aurea.local/problemas/";

    private ProblemaHttp() {
    }

    public static void escribir(HttpServletRequest request, HttpServletResponse response, int status,
                                String slug, String titulo, String detalle) throws IOException {
        if (response.isCommitted()) {
            return;
        }
        response.setStatus(status);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        String json = "{\"type\":\"" + TYPE_BASE + slug + "\""
                + ",\"title\":\"" + escapar(titulo) + "\""
                + ",\"status\":" + status
                + ",\"detail\":\"" + escapar(detalle) + "\""
                + ",\"instance\":\"" + escapar(String.valueOf(request.getRequestURI())) + "\""
                + ",\"timestamp\":\"" + Instant.now() + "\""
                + ",\"mensaje\":\"" + escapar(detalle) + "\""
                + ",\"errores\":{}}";
        response.getWriter().write(json);
    }

    static String escapar(String texto) {
        StringBuilder sb = new StringBuilder(texto.length());
        for (char c : texto.toCharArray()) {
            if (c == '"' || c == '\\') {
                sb.append('\\').append(c);
            } else if (c < 0x20) {
                sb.append(String.format("\\u%04x", (int) c));
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
