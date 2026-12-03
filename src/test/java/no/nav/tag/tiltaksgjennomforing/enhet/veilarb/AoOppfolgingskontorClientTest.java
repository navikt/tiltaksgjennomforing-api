package no.nav.tag.tiltaksgjennomforing.enhet.veilarb;

import com.github.tomakehurst.wiremock.client.WireMock;
import no.nav.tag.tiltaksgjennomforing.IntegrasjonerMockServer;
import no.nav.tag.tiltaksgjennomforing.Miljø;
import no.nav.tag.tiltaksgjennomforing.infrastruktur.cache.CacheConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.client.HttpServerErrorException;

import java.util.Objects;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@ActiveProfiles({Miljø.TEST, Miljø.WIREMOCK})
@DirtiesContext
class AoOppfolgingskontorClientTest {

    @Autowired
    private AoOppfolgingskontorClient aoOppfolgingskontorClient;

    @Autowired
    private IntegrasjonerMockServer integrasjonerMockServer;

    @Autowired
    private CacheManager cacheManager;

    @BeforeEach
    void setup() {
        integrasjonerMockServer.getServer().resetAll();
        Objects.requireNonNull(cacheManager.getCache(CacheConfig.AO_OPPFOLGINGSKONTOR_CACHE)).clear();
    }

    @Test
    void ikke_funnet_gir_tom_optional() {
        integrasjonerMockServer.getServer()
            .stubFor(WireMock.post(WireMock.urlEqualTo("/graphql"))
                .atPriority(0)
                .willReturn(WireMock.okJson("""
                    {"data":{"kontorTilhorighet":null}}
                    """)));

        assertEquals(
                Optional.empty(),
                aoOppfolgingskontorClient.hentOppfolgingskontor(new HentOppfolgingskontorRequest("22222222222"))
        );
    }

    @Test
    void graphql_feil_kaster_exception() {
        integrasjonerMockServer.getServer()
            .stubFor(WireMock.post(WireMock.urlEqualTo("/graphql"))
                .atPriority(0)
                .willReturn(WireMock.okJson("""
                    {"errors":[{"message":"Ikke tilgang"}]}
                    """)));

        assertThrows(
                IllegalStateException.class,
                () -> aoOppfolgingskontorClient.hentOppfolgingskontor(new HentOppfolgingskontorRequest("22222222222"))
        );
    }

    @Test
    void retryable_test() {
        integrasjonerMockServer.getServer()
            .stubFor(WireMock.post(WireMock.urlEqualTo("/graphql"))
                .atPriority(0)
                .willReturn(WireMock.aResponse().withStatus(500)));

        assertThrows(
                HttpServerErrorException.class,
                () -> aoOppfolgingskontorClient.hentOppfolgingskontor(new HentOppfolgingskontorRequest("22222222222"))
        );

        integrasjonerMockServer.getServer().verify(3, WireMock.postRequestedFor(WireMock.urlEqualTo("/graphql")));
    }

    @Test
    void cacheable_test() {
        integrasjonerMockServer.getServer()
            .stubFor(WireMock.post(WireMock.urlEqualTo("/graphql"))
                .atPriority(0)
                .willReturn(WireMock.okJson("""
                    {
                      "data": {
                        "kontorTilhorighet": {
                          "kontorId": "0906",
                          "kontorNavn": "Nav Test",
                          "kontorType": "ARBEIDSOPPFOLGING"
                        }
                      }
                    }
                    """)));

        aoOppfolgingskontorClient.hentOppfolgingskontor(new HentOppfolgingskontorRequest("22222222222"));
        Optional<Oppfolgingskontor> kontor = aoOppfolgingskontorClient.hentOppfolgingskontor(new HentOppfolgingskontorRequest("22222222222"));

        assertEquals("0906", kontor.orElseThrow().kontorId());
        integrasjonerMockServer.getServer().verify(1, WireMock.postRequestedFor(WireMock.urlEqualTo("/graphql")));
    }
}
