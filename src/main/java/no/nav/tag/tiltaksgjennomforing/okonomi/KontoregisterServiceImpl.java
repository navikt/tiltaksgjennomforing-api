package no.nav.tag.tiltaksgjennomforing.okonomi;

import lombok.extern.slf4j.Slf4j;
import no.nav.tag.tiltaksgjennomforing.exceptions.KontoregisterFantIkkeBedriftFeilException;
import no.nav.tag.tiltaksgjennomforing.exceptions.KontoregisterFeilException;
import no.nav.tag.tiltaksgjennomforing.infrastruktur.CorrelationIdSupplier;
import no.nav.tag.tiltaksgjennomforing.utils.ConditionalOnPropertyNotEmpty;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClient;

import java.util.Map;

import static org.springframework.http.HttpStatus.NOT_FOUND;

@Component
@Slf4j
@ConditionalOnPropertyNotEmpty("tiltaksgjennomforing.kontoregister.realClient")
public class KontoregisterServiceImpl implements KontoregisterService {

    private final RestClient azureRestClient;
    private final String baseUrl;
    private final String navConsumerId;

    public KontoregisterServiceImpl(
        @Qualifier("azureRestClient") RestClient azureRestClient,
        KontoregisterProperties kontoregisterProperties
    ) {
        this.azureRestClient = azureRestClient;
        this.baseUrl = kontoregisterProperties.getUri();
        this.navConsumerId = kontoregisterProperties.getConsumerId();
    }

    public String hentKontonummer(String bedriftNr) {
        try {
            ResponseEntity<KontoregisterResponse> response = azureRestClient.get()
                .uri(baseUrl + "/{bedriftNr}", Map.of("bedriftNr", bedriftNr))
                .header("Nav-consumer-Id", navConsumerId)
                .header("Nav-Call-Id", CorrelationIdSupplier.get())
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .retrieve()
                .toEntity(KontoregisterResponse.class);
            return response.getBody().getKontonr();

        } catch (RestClientException exception) {
            if (exception instanceof HttpClientErrorException hcee && hcee.getStatusCode().isSameCodeAs(NOT_FOUND)) {
                throw new KontoregisterFantIkkeBedriftFeilException();
            }
            log.error(
                "Feil fra kontoregister for bedriftNr={}",
                bedriftNr,
                exception
            );
            throw new KontoregisterFeilException();
        }
    }

}
