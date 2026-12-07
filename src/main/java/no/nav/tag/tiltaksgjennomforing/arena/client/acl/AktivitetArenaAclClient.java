package no.nav.tag.tiltaksgjennomforing.arena.client.acl;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import no.nav.tag.tiltaksgjennomforing.arena.configuration.AktivitetArenaAclProperties;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.UUID;

@Component
public class AktivitetArenaAclClient {
    private final String baseUrl;
    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public AktivitetArenaAclClient(
        AktivitetArenaAclProperties properties,
        @Qualifier("azureRestClient") RestClient azureRestClient,
        ObjectMapper objectMapper
    ) {
        this.baseUrl = properties.getUrl();
        this.restClient = azureRestClient;
        this.objectMapper = objectMapper;
    }

    public UUID getAktivitetsId(int deltakerId) {
        AktivitetArenaAclTranslationRequest request = new AktivitetArenaAclTranslationRequest(
            deltakerId,
            AktivitetArenaAclTranslationAktivitetKategori.TILTAKSAKTIVITET
        );

        ResponseEntity<String> response = restClient.post()
            .uri(baseUrl + "/api/translation/arenaid")
            .contentType(MediaType.APPLICATION_JSON)
            .body(request)
            .retrieve()
            .toEntity(String.class);

        if (response.getStatusCode() == HttpStatus.NOT_FOUND) {
            throw new RuntimeException("AktivitetsId ble ikke funnet for deltakerId: " + deltakerId);
        }

        if (!response.getStatusCode().is2xxSuccessful()) {
            throw new RuntimeException("Feil ved henting av aktivitetsId fra aktivitetsplanen. Status: " + response.getStatusCode());
        }

        String body = response.getBody();
        if (body == null) {
            throw new RuntimeException("Fikk ingen respons fra aktivitetsplanen");
        }

        try {
            return objectMapper.readValue(body, UUID.class);
        } catch (JacksonException e) {
            throw new RuntimeException("Svar fra aktivitetsplanen er ikke en gyldig UUID: " + body);
        }
    }
}
