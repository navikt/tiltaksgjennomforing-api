package no.nav.tag.tiltaksgjennomforing.tilskuddsperiode;


import lombok.extern.slf4j.Slf4j;
import no.nav.tag.tiltaksgjennomforing.Miljø;
import no.nav.tag.tiltaksgjennomforing.avtale.events.TilskuddsperiodeAnnullert;
import no.nav.tag.tiltaksgjennomforing.avtale.events.TilskuddsperiodeForkortet;
import no.nav.tag.tiltaksgjennomforing.avtale.events.TilskuddsperiodeGodkjent;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Slf4j
@Component
@Profile({ Miljø.LOCAL })
public class TilskuddsperiodeFakeKafkaProducer {
    private final RestClient restClient;
    private final String url;

    public TilskuddsperiodeFakeKafkaProducer(@Qualifier("noAuthRestClient") RestClient noAuthRestClient, @Value("${tiltaksgjennomforing.kafka.fake-url}") String url) {
        this.restClient = noAuthRestClient;
        this.url = url;
    }

    @TransactionalEventListener
    public void tilskuddsperiodeGodkjent(TilskuddsperiodeGodkjent event) {
        TilskuddsperiodeGodkjentMelding melding = TilskuddsperiodeGodkjentMelding.create(event.getAvtale(), event.getTilskuddsperiode(), event.getResendingsnummer());
        try {
            restClient.post().uri(url + "/tilskuddsperiode-godkjent").body(melding).retrieve().toBodilessEntity();
        } catch (RestClientException e) {
            log.warn("Feil ved kall til tiltak-refusjon-api", e);
        }
    }

    @TransactionalEventListener
    public void tilskuddsperiodeAnnullert(TilskuddsperiodeAnnullert event) {
        TilskuddsperiodeAnnullertMelding melding = new TilskuddsperiodeAnnullertMelding(event.getTilskuddsperiode().getId(), TilskuddsperiodeAnnullertÅrsak.AVTALE_ANNULLERT);
        try {
            restClient.post().uri(url + "/tilskuddsperiode-annullert").body(melding).retrieve().toBodilessEntity();
        } catch (RestClientException e) {
            log.warn("Feil ved kall til tiltak-refusjon-api", e);
        }
    }

    @TransactionalEventListener
    public void tilskuddsperiodeForkortet(TilskuddsperiodeForkortet event) {
        TilskuddsperiodeForkortetMelding melding = new TilskuddsperiodeForkortetMelding(event.getTilskuddsperiode().getId(), event.getTilskuddsperiode().getBeløp(), event.getTilskuddsperiode().getSluttDato());
        try {
            restClient.post().uri(url + "/tilskuddsperiode-forkortet").body(melding).retrieve().toBodilessEntity();
        } catch (RestClientException e) {
            log.warn("Feil ved kall til tiltak-refusjon-api", e);
        }
    }
}
