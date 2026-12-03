package no.nav.tag.tiltaksgjennomforing.arena.client.ords;

import no.nav.tag.tiltaksgjennomforing.arena.configuration.ArenaOrdsProperties;
import no.nav.tag.tiltaksgjennomforing.utils.Now;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ArenaOrdsTokenClientTest {

    private static final String BASE_URL = "https://arena-ords.example";
    private static final String EXPECTED_BASIC_AUTH = "Basic " + Base64.getEncoder()
        .encodeToString("test-client:test-secret".getBytes(StandardCharsets.UTF_8));

    private MockRestServiceServer server;
    private ArenaOrdsTokenClient tokenClient;

    @BeforeEach
    void setUp() {
        Now.fixedDate(LocalDate.of(2026, 6, 1));
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();

        ArenaOrdsProperties properties = new ArenaOrdsProperties();
        properties.setUrl(BASE_URL);
        properties.setClientId("test-client");
        properties.setClientSecret("test-secret");

        tokenClient = new ArenaOrdsTokenClient(properties, builder.build());
    }

    @AfterEach
    void tearDown() {
        Now.resetClock();
    }

    @Test
    void henter_og_cacher_token_med_basic_auth() {
        expectTokenFetch("cached-token", 3600);

        assertThat(tokenClient.getToken()).isEqualTo("cached-token");
        assertThat(tokenClient.getToken()).isEqualTo("cached-token");
        server.verify();
    }

    @Test
    void henter_nytt_token_nar_utlopt() {
        expectTokenFetch("first-token", 60);
        expectTokenFetch("second-token", 3600);

        assertThat(tokenClient.getToken()).isEqualTo("first-token");

        Now.fixedDate(LocalDate.of(2026, 6, 2));
        assertThat(tokenClient.getToken()).isEqualTo("second-token");
        server.verify();
    }

    private void expectTokenFetch(String accessToken, long expiresIn) {
        server.expect(requestTo(BASE_URL + "/arena/api/oauth/token"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(header(HttpHeaders.AUTHORIZATION, EXPECTED_BASIC_AUTH))
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_FORM_URLENCODED))
            .andExpect(content().string("grant_type=client_credentials"))
            .andRespond(withSuccess("""
                {
                  "access_token": "%s",
                  "token_type": "Bearer",
                  "expires_in": %d
                }
                """.formatted(accessToken, expiresIn), MediaType.APPLICATION_JSON));
    }
}
