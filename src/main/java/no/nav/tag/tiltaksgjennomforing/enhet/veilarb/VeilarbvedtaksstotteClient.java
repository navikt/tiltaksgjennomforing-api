package no.nav.tag.tiltaksgjennomforing.enhet.veilarb;

import lombok.extern.slf4j.Slf4j;
import no.nav.tag.tiltaksgjennomforing.infrastruktur.cache.CacheConfig;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.MediaType;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Optional;

@Slf4j
@Component
class VeilarbvedtaksstotteClient {
    private final RestClient restClient;
    private final VeilarbvedtaksstotteProperties properties;

    public VeilarbvedtaksstotteClient(
            @Qualifier("azureRestClient") RestClient azureRestClient,
            VeilarbvedtaksstotteProperties properties
    ) {
        this.restClient = azureRestClient;
        this.properties = properties;
    }

    @Retryable(delayString = "${tiltaksgjennomforing.retry.delay}", maxDelayString = "${tiltaksgjennomforing.retry.max-delay}", multiplier = 2, maxRetries = 2)
    @Cacheable(CacheConfig.VEILARBVEDTAKSSTOTTE_CACHE)
    public Optional<Gjeldende14aVedtakRespons> hentGjeldende14aVedtak(Gjeldende14aVedtakRequest request) {
        Gjeldende14aVedtakRespons respons = restClient.post()
            .uri(properties.getUrl() + "/veilarbvedtaksstotte/api/ekstern/hent-gjeldende-14a-vedtak")
            .contentType(MediaType.APPLICATION_JSON)
            .accept(MediaType.APPLICATION_JSON)
            .body(request)
            .retrieve()
            .body(Gjeldende14aVedtakRespons.class);

        return Optional.ofNullable(respons);
    }
}
