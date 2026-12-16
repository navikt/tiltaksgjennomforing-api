package no.nav.tag.tiltaksgjennomforing.arena.client.hendelse;

import no.nav.tag.tiltaksgjennomforing.arena.configuration.HendelseAktivitetsplanProperties;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.Map;
import java.util.UUID;

@Component
public class HendelseAktivitetsplanClient {
    private final String baseUrl;
    private final RestClient restClient;

    public HendelseAktivitetsplanClient(
        HendelseAktivitetsplanProperties properties,
        @Qualifier("azureRestClient") RestClient azureRestClient
    ) {
        this.baseUrl = properties.getUrl();
        this.restClient = azureRestClient;
    }

    public void putAktivitetsplanId(UUID avtaleId, UUID aktivitetsplanId) {
        putAktivitetsplanId(avtaleId, aktivitetsplanId, false);
    }

    public void putAktivitetsplanId(UUID avtaleId, UUID aktivitetsplanId, boolean resendSisteMelding) {
        HendelseAktivitetsplanIdRequest request = new HendelseAktivitetsplanIdRequest(
            aktivitetsplanId,
            resendSisteMelding
        );

        try {
            restClient.put()
                .uri(baseUrl + "/tiltak-hendelse-aktivitetsplan/api/avtale/{avtaleId}/aktivitetsplan-id", Map.of("avtaleId", avtaleId.toString()))
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .toBodilessEntity();
        } catch (RestClientException e) {
            throw new RuntimeException(
                "Klarte ikke å oppdatere aktivitetsplan id i tiltak-hendelse-aktivitetsplan for avtale: " + avtaleId,
                e
            );
        }
    }

    public void postSendSisteMelding(UUID avtaleId) {
        try {
            restClient.post()
                .uri(baseUrl + "/tiltak-hendelse-aktivitetsplan/api/avtale/{avtaleId}/send-siste-melding", Map.of("avtaleId", avtaleId.toString()))
                .contentType(MediaType.APPLICATION_JSON)
                .retrieve()
                .toBodilessEntity();
        } catch (RestClientException e) {
            throw new RuntimeException(
                "Feil ved ny sending av aktivitetsplanmelding for avtale: " + avtaleId,
                e
            );
        }
    }
}
