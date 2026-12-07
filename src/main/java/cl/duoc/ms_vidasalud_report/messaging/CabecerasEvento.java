package cl.duoc.ms_vidasalud_report.messaging;

import org.apache.kafka.common.header.Header;
import org.apache.kafka.common.header.Headers;

import java.nio.charset.StandardCharsets;
import java.util.Objects;

/**
 * Headers que ms-vidasalud-appointments agrega a cada record de {@code appointments.events}
 * (contrato en {@code infra/docs/eventos-v1.md}). Cualquiera puede faltar: los eventos publicados antes de
 * que existieran no traen ninguno, y entonces vale lo que diga el payload.
 */
public record CabecerasEvento(String eventId, String eventType, String eventVersion, String traceId, String source) {

    public static CabecerasEvento de(Headers headers) {
        return new CabecerasEvento(
                texto(headers, "eventId"),
                texto(headers, "eventType"),
                texto(headers, "eventVersion"),
                texto(headers, "traceId"),
                texto(headers, "source"));
    }

    /** El traceId del header si viene; si no, el del payload. */
    public String traceIdO(String delPayload) {
        return traceId != null ? traceId : delPayload;
    }

    /**
     * Describe la primera diferencia entre los headers y el payload, o {@code null} si coinciden.
     * Un header ausente no se compara.
     */
    public String diferenciaCon(String eventIdPayload, String typePayload) {
        if (eventId != null && !Objects.equals(eventId, eventIdPayload)) {
            return "el header eventId (%s) no coincide con el payload (%s)".formatted(eventId, eventIdPayload);
        }
        if (eventType != null && !Objects.equals(eventType, typePayload)) {
            return "el header eventType (%s) no coincide con el payload (%s)".formatted(eventType, typePayload);
        }
        return null;
    }

    private static String texto(Headers headers, String nombre) {
        Header header = headers == null ? null : headers.lastHeader(nombre);
        return header == null || header.value() == null ? null : new String(header.value(), StandardCharsets.UTF_8);
    }
}
