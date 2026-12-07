package cl.duoc.ms_vidasalud_report.messaging;

import cl.duoc.ms_vidasalud_report.exception.EventoInvalidoException;
import cl.duoc.ms_vidasalud_report.messaging.dto.DatosEventoAtencion;
import cl.duoc.ms_vidasalud_report.messaging.dto.EventoAtencion;
import cl.duoc.ms_vidasalud_report.service.ProyeccionService;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class EventosAtencionConsumerTest {

    private static final String TOPICO = "appointments.events";
    private static ValidatorFactory validatorFactory;

    @Mock ProyeccionService proyeccionService;
    EventosAtencionConsumer consumer;

    @BeforeAll
    static void crearValidador() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
    }

    @AfterAll
    static void cerrarValidador() {
        validatorFactory.close();
    }

    @BeforeEach
    void crearConsumer() {
        Validator validator = validatorFactory.getValidator();
        consumer = new EventosAtencionConsumer(proyeccionService, validator);
    }

    @Test
    void eventoInvalidoLanzaExcepcionConElDetalleYNoLlamaAlServicio() {
        var evento = new EventoAtencion(1, " ", EventoAtencion.TYPE_CREADA, Instant.parse("2026-11-10T12:00:00Z"),
                null, null,
                new DatosEventoAtencion(null, "Dental", null, null, "", null, null));

        assertThatThrownBy(() -> consumer.consumir(registro(evento)))
                .isInstanceOf(EventoInvalidoException.class)
                .hasMessageContaining("eventId")
                .hasMessageContaining("payload.atencionId")
                .hasMessageContaining("payload.estado");
        verifyNoInteractions(proyeccionService);
    }

    @Test
    void eventoSinPayloadEsInvalido() {
        var evento = new EventoAtencion(1, "ev-1", EventoAtencion.TYPE_CREADA,
                Instant.parse("2026-11-10T12:00:00Z"), null, null, null);

        assertThatThrownBy(() -> consumer.consumir(registro(evento)))
                .isInstanceOf(EventoInvalidoException.class)
                .hasMessageContaining("payload");
        verifyNoInteractions(proyeccionService);
    }

    @Test
    void mensajeVacioEsInvalido() {
        assertThatThrownBy(() -> consumer.consumir(registro(null)))
                .isInstanceOf(EventoInvalidoException.class);
        verifyNoInteractions(proyeccionService);
    }

    @Test
    void eventoValidoSeDelegaAlServicio() {
        var evento = new EventoAtencion(1, "ev-1", EventoAtencion.TYPE_CREADA,
                Instant.parse("2026-11-10T12:00:00Z"), "atencion-7", "trace-1",
                new DatosEventoAtencion(7L, "Dental", "Box 3", null, "SOLICITADA", null, null));

        consumer.consumir(registro(evento));

        verify(proyeccionService).aplicar(evento);
    }

    @Test
    void conHeadersQueCoincidenSeDelegaYElTraceIdDelHeaderVaAlMdc() {
        var evento = eventoValido();
        var registro = registro(evento, "eventId", "ev-1", "eventType", EventoAtencion.TYPE_CREADA,
                "traceId", "trace-header");
        String[] traceIdDuranteElProceso = new String[1];
        org.mockito.Mockito.doAnswer(inv -> {
            traceIdDuranteElProceso[0] = org.slf4j.MDC.get("traceId");
            return null;
        }).when(proyeccionService).aplicar(evento);

        consumer.consumir(registro);

        verify(proyeccionService).aplicar(evento);
        assertThat(traceIdDuranteElProceso[0]).isEqualTo("trace-header");
        assertThat(org.slf4j.MDC.get("traceId")).isNull();
    }

    @Test
    void headerEventIdDistintoDelPayloadEsInvalido() {
        var registro = registro(eventoValido(), "eventId", "otro-id");

        assertThatThrownBy(() -> consumer.consumir(registro))
                .isInstanceOf(EventoInvalidoException.class)
                .hasMessageContaining("header eventId");
        verifyNoInteractions(proyeccionService);
    }

    @Test
    void headerEventTypeDistintoDelPayloadEsInvalido() {
        var registro = registro(eventoValido(), "eventType", EventoAtencion.TYPE_ESTADO_CAMBIADO);

        assertThatThrownBy(() -> consumer.consumir(registro))
                .isInstanceOf(EventoInvalidoException.class)
                .hasMessageContaining("header eventType");
        verifyNoInteractions(proyeccionService);
    }

    private static EventoAtencion eventoValido() {
        return new EventoAtencion(1, "ev-1", EventoAtencion.TYPE_CREADA,
                Instant.parse("2026-11-10T12:00:00Z"), "atencion-7", "trace-1",
                new DatosEventoAtencion(7L, "Dental", "Box 3", null, "SOLICITADA", null, null));
    }

    private static ConsumerRecord<String, EventoAtencion> registro(EventoAtencion evento, String... headers) {
        var registro = new ConsumerRecord<>(TOPICO, 1, 42L, "7", evento);
        for (int i = 0; i < headers.length; i += 2) {
            registro.headers().add(headers[i], headers[i + 1].getBytes(StandardCharsets.UTF_8));
        }
        return registro;
    }
}
