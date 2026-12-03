package no.nav.tag.tiltaksgjennomforing.pdfgen;

import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import no.nav.tag.tiltaksgjennomforing.avtale.Avtalerolle;
import no.nav.tag.tiltaksgjennomforing.avtale.transportlag.AvtaleDTO;
import no.nav.tag.tiltaksgjennomforing.journalfoering.AvtaleTilJournalfoering;
import no.nav.tag.tiltaksgjennomforing.journalfoering.AvtaleTilJournalfoeringMapper;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Service
@Slf4j
public class PdfgenService {
    private final RestClient restClient;
    private final PdfgenProperties pdfgenProperties;
    private final MeterRegistry meterRegistry;

    public PdfgenService(
        @Qualifier("noAuthRestClient") RestClient noAuthRestClient,
        PdfgenProperties pdfgenProperties,
        MeterRegistry meterRegistry
    ) {
        this.restClient = noAuthRestClient;
        this.pdfgenProperties = pdfgenProperties;
        this.meterRegistry = meterRegistry;
    }

    public byte[] avtalePdf(AvtaleDTO avtale, Avtalerolle avtalerolle) {
        var avtaleTilJournalfoering = AvtaleTilJournalfoeringMapper.tilJournalfoering(avtale.gjeldendeInnhold(), avtale, avtalerolle);
        try {
            String url = pdfgenProperties.getUri() + "/tiltak-avtale/" + avtale.tiltakstype().name().toLowerCase().replace("_", "-");
            byte[] bytes = restClient.post()
                .uri(url)
                .contentType(MediaType.APPLICATION_JSON)
                .body(avtaleTilJournalfoering)
                .retrieve()
                .body(byte[].class);
            meterRegistry.counter("tiltaksgjennomforing.pdf.ok", "avtalerolle", avtalerolle.name()).increment();
            return bytes;
        } catch (RestClientException e) {
            log.error("Feil ved kall til pdfgen for henting av PDF", e);
            meterRegistry.counter("tiltaksgjennomforing.pdf.feil", "avtalerolle", avtalerolle.name()).increment();
            throw e;
        }
    }
}
