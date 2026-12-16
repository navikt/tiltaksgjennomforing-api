package no.nav.tag.tiltaksgjennomforing.orgenhet;

import no.nav.tag.tiltaksgjennomforing.avtale.BedriftNr;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClient;

import java.util.Map;

@Service
public class EregService {
    private final String baseUrl;
    private final RestClient restClient;

    public EregService(EregProperties eregProperties, @Qualifier("noAuthRestClient") RestClient noAuthRestClient) {
        this.baseUrl = eregProperties.getUri().toString();
        this.restClient = noAuthRestClient;
    }

    public Organisasjon hentVirksomhet(BedriftNr bedriftNr) {
        try {
            EregEnhet eregEnhet = restClient.get()
                .uri(baseUrl + "/{bedriftNr}", Map.of("bedriftNr", bedriftNr.asString()))
                .retrieve()
                .body(EregEnhet.class);
            if ("JuridiskEnhet".equals(eregEnhet.type())) {
                throw new EnhetErJuridiskException();
            }
            if ("Organisasjonsledd".equals(eregEnhet.type())) {
                throw new EnhetErOrganisasjonsleddException();
            }
            if (!eregEnhet.erAktiv()) {
                throw new EnhetErSlettetException();
            }
            return eregEnhet.konverterTilDomeneObjekt();
        } catch (RestClientException e) {
            throw new EnhetFinnesIkkeException();
        }
    }
}
