package no.nav.tag.tiltaksgjennomforing.infrastruktur;

import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.web.client.RestClient;

public final class RestClientBuilders {

    private RestClientBuilders() {
    }

    /**
     * Spring Framework 7's {@code JdkClientHttpRequestFactory} (default siden verken
     * Apache HttpClient5 eller Jetty er på classpath) slår på automatisk
     * gzip/deflate-dekomprimering. Enkelte interne Nav-tjenester (bl.a.
     * arbeidsgiver-altinn-tilganger) svarer med {@code Content-Encoding: gzip} uten at
     * body faktisk er gzippet på veien (proxy/sidecar), noe som gir
     * {@code java.util.zip.ZipException: incorrect header check}. Skrur derfor av
     * klient-side dekomprimering for å gjenopprette oppførselen fra Spring Boot 3.
     */
    public static RestClient.Builder utenKomprimering(RestClient.Builder restClientBuilder) {
        return restClientBuilder.requestFactory(
            ClientHttpRequestFactoryBuilder.jdk()
                .withCustomizer(factory -> factory.enableCompression(false))
                .build()
        );
    }
}
