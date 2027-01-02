package no.nav.tag.tiltaksgjennomforing.infrastruktur.auditing;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import no.nav.tag.tiltaksgjennomforing.autorisasjon.TokenUtils;
import no.nav.tag.tiltaksgjennomforing.avtale.Fnr;
import no.nav.tag.tiltaksgjennomforing.utils.Now;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.net.URI;
import java.util.Set;

@Slf4j
@Component
@RequiredArgsConstructor
public class AuditLoggingService {

    private final TokenUtils tokenUtils;
    private final AuditLogger auditLogger;

    public void loggOppslag(String beskrivelse, EventType eventType, AuditerbarEntitet entitet) {
        try {
            logg(beskrivelse, eventType, true, Set.of(AuditElement.of(entitet)));
        } catch (Exception ex) {
            log.error("{}: Logging feilet", this.getClass().getName(), ex);
        }
    }

    void logg(String apiBeskrivelse, EventType eventType, boolean allowed, Set<AuditElement> auditelementer) {
        try {
            HttpServletRequest request = ((ServletRequestAttributes) RequestContextHolder.currentRequestAttributes()).getRequest();
            String innloggetBrukerId = tokenUtils.hentBrukerOgIssuer().map(TokenUtils.BrukerOgIssuer::getBrukerIdent).orElse(null);
            // Logger kun oppslag dersom en innlogget bruker utførte oppslaget
            if (innloggetBrukerId != null) {
                var uri = URI.create(request.getRequestURI());
                var utførtTid = Now.instant();

                var innloggetBrukerErPrivatperson = Fnr.erGyldigFnr(innloggetBrukerId);
                auditelementer.forEach(auditelement -> {
                    // Vi er ikke interessert i oppslag som bruker gjør på seg selv
                    if (auditelement.deltakerFnr().asString().equals(innloggetBrukerId)) {
                        return;
                    }
                    auditLogger.logg(
                            new AuditEntry(
                                    "tiltaksgjennomforing-api",
                                    // ArcSight vil ikke ha oppslag som er utført av en privatperson; oppslaget må derfor være "utført av" en bedrift
                                    innloggetBrukerErPrivatperson ? auditelement.bedriftNr().asString() : innloggetBrukerId,
                                    auditelement.deltakerFnr().asString(),
                                    auditelement.id() == null && auditelement.sistEndret() == null ? null :
                                            "%s-%s".formatted(auditelement.id(), auditelement.sistEndret()),
                                    eventType,
                                    allowed,
                                    utførtTid,
                                    apiBeskrivelse,
                                    uri,
                                    request.getMethod(),
                                    request.getAttribute("correlationId").toString()
                            )
                    );
                });
            }
        } catch (Exception ex) {
            log.error("{}: Logging feilet", this.getClass().getName(), ex);
        }
    }
}
