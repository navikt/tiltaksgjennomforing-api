package no.nav.tag.tiltaksgjennomforing.arena.client.ords;

import no.nav.tag.tiltaksgjennomforing.arena.configuration.ArenaOrdsProperties;
import no.nav.tag.tiltaksgjennomforing.utils.Now;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.Base64;

@Component
public class ArenaOrdsTokenClient {

    private static final long expireEarlySeconds = 30L;

    private final RestClient restClient;
    private final String clientId;
    private final String clientSecret;
    private final String baseUrl;

    private CachedOrdsToken cachedToken;

    public ArenaOrdsTokenClient(
        ArenaOrdsProperties properties,
        @Qualifier("noAuthRestClient") RestClient noAuthRestClient
    ) {
        this.baseUrl = properties.getUrl();
        this.clientId = properties.getClientId();
        this.clientSecret = properties.getClientSecret();
        this.restClient = noAuthRestClient;
    }

    public String getToken() {
        if (isMissingOrExpired(cachedToken)) {
            cachedToken = new CachedOrdsToken(fetchToken());
        }

        return cachedToken.getToken().accessToken();
    }

    private CachedOrdsToken.OrdsToken fetchToken() {
        String request = "grant_type=client_credentials";
        String auth = clientId + ":" + clientSecret;

        return restClient.post()
            .uri(baseUrl + "/arena/api/oauth/token")
            .contentType(MediaType.APPLICATION_FORM_URLENCODED)
            .header(HttpHeaders.AUTHORIZATION, "Basic " + Base64.getEncoder().encodeToString(auth.getBytes()))
            .body(request)
            .retrieve()
            .body(CachedOrdsToken.OrdsToken.class);
    }

    private static boolean isMissingOrExpired(CachedOrdsToken token) {
        if (token == null) {
            return true;
        }

        Instant expiresAt = token.getCachedAt()
            .plusSeconds(token.getToken().expiresIn())
            .minusSeconds(expireEarlySeconds);

        return Now.instant().isAfter(expiresAt);
    }


}
