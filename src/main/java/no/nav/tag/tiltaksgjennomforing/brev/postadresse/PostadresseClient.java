package no.nav.tag.tiltaksgjennomforing.brev.postadresse;

import lombok.extern.slf4j.Slf4j;
import no.nav.tag.tiltaksgjennomforing.avtale.Fnr;
import no.nav.tag.tiltaksgjennomforing.brev.postadresse.exception.RegoppslagSecurityException;
import no.nav.tag.tiltaksgjennomforing.brev.postadresse.exception.RegoppslagTechnicalException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestClient;

import java.util.Optional;

import static java.lang.String.format;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

/**
 * <a href="https://regoppslag.intern.dev.nav.no/swagger-ui/index.html#/Postadresse/postadresse">Regoppslag postadresse API</a>
 * Slack: #team_dokumentløsninger
 * **/
@Slf4j
@Component
public class PostadresseClient {
	private final RestClient azureRestClient;
	private final String baseUrlForRegoppslagAPI;

	public PostadresseClient(
		@Qualifier("azureRestClient") RestClient azureRestClient,
		RegoppslagProperties regoppslagProperties
	) {
		this.azureRestClient = azureRestClient;
		this.baseUrlForRegoppslagAPI = regoppslagProperties.getUri().toString();
	}

	public boolean sjekkOmPersonErRegistrertMedAdresse(Fnr fnr) {
		return hentPostadresseHvisTilgjengelig(fnr).isPresent();
	}

	Optional<PostadresseResponse> hentPostadresseHvisTilgjengelig(Fnr fnr) {
		try {
			PostadresseResponse response = azureRestClient.post()
				.uri(baseUrlForRegoppslagAPI + "/postadresse")
				.contentType(MediaType.APPLICATION_JSON)
				.body(PostadresseRequest.builder().ident(fnr.asString()).build())
				.retrieve()
				.body(PostadresseResponse.class);
			if (response == null || response.adresse() == null) {
				log.info("Fant ikke respons/adresse fra Regoppslag. Returnerer Optional.empty().");
				return Optional.empty();
			}
			return Optional.of(response);
		} catch (RestClientResponseException exception) {
			if (exception.getStatusCode().is5xxServerError()) {
				throw new RegoppslagTechnicalException(format("Kall mot Regoppslag feilet teknisk. status=%s", exception.getStatusCode()), exception);
			}
			if (exception.getStatusCode() == UNAUTHORIZED) {
				throw new RegoppslagSecurityException("Kall mot Regoppslag feilet. Ingen tilgang");
			}
			log.warn("Fant ikke gyldig adresse fra Regoppslag. Returnerer Optional.empty(). status={}", exception.getStatusCode());
			return Optional.empty();
		} catch (RestClientException exception) {
			throw new RegoppslagTechnicalException(format("Kall mot Regoppslag feilet teknisk. feil=%s", exception.getMessage()), exception);
		}
	}
}
