package no.nav.tag.tiltaksgjennomforing.enhet.veilarb;

import lombok.extern.slf4j.Slf4j;
import no.nav.tag.tiltaksgjennomforing.infrastruktur.cache.CacheConfig;
import no.nav.tag.tiltaksgjennomforing.logging.TeamLogs;
import no.nav.tag.tiltaksgjennomforing.utils.GraphqlUtils;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.MediaType;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Map;
import java.util.Optional;

@Slf4j
@Component
class AoOppfolgingskontorClient {
    private static final TeamLogs teamLogs = TeamLogs.getLogger(log);

    private static final String KONTOR_TILHORIGHET_QUERY = GraphqlUtils.lesQuery("graphql/kontorTilhorighet.graphql");

    private final RestClient restClient;
    private final AoOppfolgingskontorProperties properties;

    public AoOppfolgingskontorClient(
            @Qualifier("azureRestClient") RestClient azureRestClient,
            AoOppfolgingskontorProperties properties
    ) {
        this.restClient = azureRestClient;
        this.properties = properties;
    }

    @Retryable(delayString = "${tiltaksgjennomforing.retry.delay}", maxDelayString = "${tiltaksgjennomforing.retry.max-delay}", multiplier = 2, maxRetries = 2)
    @Cacheable(CacheConfig.AO_OPPFOLGINGSKONTOR_CACHE)
    public Optional<Oppfolgingskontor> hentOppfolgingskontor(HentOppfolgingskontorRequest request) {
        log.info("Henter oppfølgingskontor fra ao-oppfolgingskontor");

        GraphqlRequest body = new GraphqlRequest(KONTOR_TILHORIGHET_QUERY, Map.of("ident", request.fnr()));

        KontorTilhorighetGraphqlRespons respons = restClient.post()
            .uri(properties.getUrl() + "/graphql")
            .contentType(MediaType.APPLICATION_JSON)
            .accept(MediaType.APPLICATION_JSON)
            .body(body)
            .retrieve()
            .body(KontorTilhorighetGraphqlRespons.class);
        if (respons == null) {
            return Optional.empty();
        }
        if (respons.harFeil()) {
            teamLogs.error("GraphQL-feil fra ao-oppfolgingskontor ved henting av kontortilhørighet: {}", respons.errors());
            throw new IllegalStateException(
                "GraphQL-feil fra ao-oppfolgingskontor ved henting av kontortilhørighet (" + respons.errors().size() + " feil)"
            );
        }
        return respons.kontor();
    }
}
