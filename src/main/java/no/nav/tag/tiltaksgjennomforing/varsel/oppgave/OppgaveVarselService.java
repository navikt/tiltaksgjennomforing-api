package no.nav.tag.tiltaksgjennomforing.varsel.oppgave;

import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import no.nav.tag.tiltaksgjennomforing.exceptions.GosysFeilException;
import no.nav.tag.tiltaksgjennomforing.infrastruktur.CorrelationIdSupplier;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
class OppgaveVarselService {

    private static final String CORR_ID = "X-Correlation-ID";
    private final URI uri;
    private final RestClient azureRestClient;

    public OppgaveVarselService(
        OppgaveProperties props,
        @Qualifier("azureRestClient") RestClient azureRestClient
    ) {
        uri = UriComponentsBuilder.fromUri(props.getOppgaveUri()).build().toUri();
        this.azureRestClient = azureRestClient;
    }

    public void opprettOppgave(OppgaveRequest oppgaveRequest) {
        OppgaveResponse oppgaveResponse;

        try {
            oppgaveResponse = azureRestClient.post()
                .uri(uri)
                .accept(MediaType.APPLICATION_JSON)
                .contentType(MediaType.APPLICATION_JSON)
                .header(CORR_ID, Optional.ofNullable(CorrelationIdSupplier.get()).orElse(UUID.randomUUID().toString()))
                .body(oppgaveRequest)
                .retrieve()
                .body(OppgaveResponse.class);
        } catch (Exception e2) {
            log.error("Klarte ikke opprette Oppgave i Gosys", e2);
            throw new GosysFeilException();
        }
        log.info("Opprettet Oppgave i Gosys. OppgaveId={}", oppgaveResponse.getId());
    }

    @Data
    static class OppgaveResponse {
        private String id;
    }
}
