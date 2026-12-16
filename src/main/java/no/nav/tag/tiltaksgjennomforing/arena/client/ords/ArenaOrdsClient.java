package no.nav.tag.tiltaksgjennomforing.arena.client.ords;

import no.nav.tag.tiltaksgjennomforing.arena.configuration.ArenaOrdsProperties;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Optional;

@Component
public class ArenaOrdsClient {
    private final String baseUrl;
    private final RestClient restClient;
    private final ArenaOrdsTokenClient tokenClient;

    public ArenaOrdsClient(
        ArenaOrdsProperties properties,
        ArenaOrdsTokenClient arenaOrdsTokenClient,
        @Qualifier("noAuthRestClient") RestClient noAuthRestClient
    ) {
        this.baseUrl = properties.getUrl();
        this.restClient = noAuthRestClient;
        this.tokenClient = arenaOrdsTokenClient;
    }

    public Optional<ArenaOrdsFnrResponse> getFnr(int personId) {
        ArenaOrdsFnrRequest request = new ArenaOrdsFnrRequest(List.of(new ArenaOrdsFnrRequest.Person(personId)));

        ResponseEntity<ArenaOrdsFnrResponse> response = restClient.post()
            .uri(baseUrl + "/arena/api/v1/person/identListe")
            .contentType(MediaType.APPLICATION_JSON)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenClient.getToken())
            .body(request)
            .retrieve()
            .toEntity(ArenaOrdsFnrResponse.class);

        if (!response.getStatusCode().is2xxSuccessful()) {
            throw new RuntimeException("Feil ved henting av fnr fra Arena ORDS. Status: " + response.getStatusCode());
        }

        if (response.getStatusCode().isSameCodeAs(HttpStatus.NO_CONTENT)) {
            return Optional.empty();
        }

        ArenaOrdsFnrResponse body = response.getBody();
        if (body == null || body.personListe() == null || body.personListe().isEmpty()) {
            return Optional.empty();
        }

        return Optional.of(body);
    }

    public Optional<ArenaOrdsArbeidsgiverResponse> getArbeidsgiver(int arbeidsgiverId) {
        ResponseEntity<ArenaOrdsArbeidsgiverResponse> response = restClient.get()
            .uri(baseUrl + "/arena/api/v1/arbeidsgiver/ident")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenClient.getToken())
            .header("arbgivId", String.valueOf(arbeidsgiverId))
            .retrieve()
            .toEntity(ArenaOrdsArbeidsgiverResponse.class);

        if (!response.getStatusCode().is2xxSuccessful()) {
            throw new RuntimeException("Feil ved henting av arbeidsgiver fra Arena ORDS. Status: " + response.getStatusCode());
        }

        if (response.getStatusCode().isSameCodeAs(HttpStatus.NO_CONTENT)) {
            return Optional.empty();
        }

        ArenaOrdsArbeidsgiverResponse body = response.getBody();
        if (body == null) {
            return Optional.empty();
        }

        return Optional.of(body);
    }
}
