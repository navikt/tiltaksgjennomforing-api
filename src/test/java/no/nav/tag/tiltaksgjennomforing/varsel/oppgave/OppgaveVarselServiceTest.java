package no.nav.tag.tiltaksgjennomforing.varsel.oppgave;

import no.nav.tag.tiltaksgjennomforing.avtale.Avtale;
import no.nav.tag.tiltaksgjennomforing.avtale.Tiltakstype;
import no.nav.tag.tiltaksgjennomforing.exceptions.GosysFeilException;
import no.nav.tag.tiltaksgjennomforing.persondata.aktorId.AktorId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.time.LocalDate;
import java.util.UUID;

import static java.lang.String.format;
import static no.nav.tag.tiltaksgjennomforing.avtale.Tiltakstype.VARIG_LONNSTILSKUDD;
import static no.nav.tag.tiltaksgjennomforing.varsel.oppgave.GosysVarselService.GOSYS_OPPRETTET_AVTALE_BESKRIVELSE;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

public class OppgaveVarselServiceTest {

    private final URI uri = URI.create("https://oppgave.example/api/v1/oppgaver");
    private final OppgaveProperties oppgaveProperties = new OppgaveProperties();

    private MockRestServiceServer server;
    private OppgaveVarselService oppgaveVarselService;

    @BeforeEach
    public void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        oppgaveProperties.setOppgaveUri(uri);
        oppgaveVarselService = new OppgaveVarselService(oppgaveProperties, builder.build());
    }

    @ParameterizedTest
    @EnumSource(Tiltakstype.class)
    public void oppretterOppgaveRequestForTiltak(Tiltakstype tiltakstype) {
        Avtale avtale = new Avtale();
        avtale.setTiltakstype(tiltakstype);
        avtale.setId(UUID.randomUUID());
        avtale.setEnhetOppfolging("1234");

        server.expect(requestTo(uri))
            .andExpect(method(HttpMethod.POST))
            .andExpect(header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE))
            .andExpect(header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE))
            .andExpect(header("X-Correlation-ID", notNullValue()))
            .andExpect(jsonPath("$.aktivDato").value(LocalDate.now().toString()))
            .andExpect(jsonPath("$.aktoerId").value("aktørId"))
            .andExpect(jsonPath("$.behandlingstema").value(tiltakstype.getBehandlingstema()))
            .andExpect(jsonPath("$.beskrivelse").value(containsString(tiltakstype.getBeskrivelse())))
            .andExpect(jsonPath("$.beskrivelse").value(containsString("Avtale er opprettet av arbeidsgiver på tiltak ")))
            .andExpect(jsonPath("$.behandlingstype").value("ae0034"))
            .andExpect(jsonPath("$.oppgavetype").value("VURD_HENV"))
            .andExpect(jsonPath("$.prioritet").value("NORM"))
            .andExpect(jsonPath("$.tema").value("TIL"))
            .andExpect(jsonPath("$.tildeltEnhetsnr").value("1234"))
            .andRespond(withSuccess("{\"id\":\"oppgaveId\"}", MediaType.APPLICATION_JSON));

        oppgaveVarselService.opprettOppgave(new OppgaveRequest(
                AktorId.av("aktørId"),
                GosysTema.TILTAK,
                GosysBehandlingstype.SOKNAD,
                avtale.getTiltakstype(),
                format(GOSYS_OPPRETTET_AVTALE_BESKRIVELSE, avtale.getTiltakstype().getBeskrivelse()),
                avtale.getEnhetOppfolging()
        ));
        server.verify();
    }

    @Test
    public void oppretterOppgaveRequestFeiler() {
        server.expect(requestTo(uri))
            .andExpect(method(HttpMethod.POST))
            .andRespond(withServerError());

        Avtale avtale = new Avtale();
        avtale.setTiltakstype(VARIG_LONNSTILSKUDD);
        avtale.setId(UUID.randomUUID());

        assertThrows(GosysFeilException.class, () ->
            oppgaveVarselService.opprettOppgave(new OppgaveRequest(
                AktorId.av("aktørId"),
                GosysTema.TILTAK,
                GosysBehandlingstype.INGEN,
                Tiltakstype.INKLUDERINGSTILSKUDD,
                "",
                null
            ))
        );
        server.verify();
    }
}
