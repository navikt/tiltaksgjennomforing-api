package no.nav.tag.tiltaksgjennomforing.infrastruktur.auditing;

import lombok.extern.slf4j.Slf4j;
import no.nav.tag.tiltaksgjennomforing.exceptions.IkkeTilgangTilAvtaleException;
import no.nav.tag.tiltaksgjennomforing.exceptions.IkkeTilgangTilDeltakerException;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.AfterThrowing;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.jetbrains.annotations.NotNull;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Aspect
@Component
@Slf4j
public class AuditLoggingAspect {

    private final Set<Utfall> feilUtfall = Set.of(Utfall.ALLE, Utfall.FEIL);
    private final Set<Utfall> suksessUtfall = Set.of(Utfall.ALLE, Utfall.SUKSESS);

    public AuditLoggingAspect(AuditLoggingService auditLoggingService) {
        this.auditLoggingService = auditLoggingService;
    }

    private final AuditLoggingService auditLoggingService;

    /**
     * Denne "handleren" kjøres etter at en controller-metode er ferdigkjørt, og brukes for å se om verdien som returneres
     * er en eller flere avtaler som kan logges. Hvis det er tilfellet, logges det et audit-event for hver unike kombinasjon
     * av deltaker/bedrift.
     *
     * @param joinPoint            Dette er punktet som denne handleren "henger" på. Brukes for å hente ut annotasjonsbeskrivelsen
     * @param resultatFraEndepunkt Objektet som ble returnert av controller-metoden
     */
    @AfterReturning(value = "@annotation(no.nav.tag.tiltaksgjennomforing.infrastruktur.auditing.AuditLogging)", returning = "resultatFraEndepunkt")
    public void postProcess(JoinPoint joinPoint, Object resultatFraEndepunkt) {
        try {
            AuditLogging annotasjon = hentAuditLoggingAnnotasjon(joinPoint);

            if (!suksessUtfall.contains(annotasjon.utfallSomLogges())) {
                return;
            }

            auditLoggingService.logg(
                    annotasjon.value(),
                    annotasjon.type(),
                    true,
                    hentEntiteterSomKanAuditlogges(resultatFraEndepunkt)
            );
        } catch (Exception ex) {
            log.error("{}: Logging feilet", this.getClass().getName(), ex);
        }
    }

    @AfterThrowing(value = "@annotation(no.nav.tag.tiltaksgjennomforing.infrastruktur.auditing.AuditLogging)", throwing = "ex")
    public void afterThrowing(JoinPoint joinPoint, Exception ex) {
        try {
            AuditLogging annotasjon = hentAuditLoggingAnnotasjon(joinPoint);

            if (!feilUtfall.contains(annotasjon.utfallSomLogges())) {
                return;
            }

            if (ex instanceof IkkeTilgangTilDeltakerException ikkeTilgangTilDeltakerException) {
                auditLoggingService.logg(
                        annotasjon.value(),
                        annotasjon.type(),
                        false,
                        Set.of(
                                AuditElement.fraException(ikkeTilgangTilDeltakerException)
                        ));
            } else if (ex instanceof IkkeTilgangTilAvtaleException ikkeTilgangTilAvtaleException) {
                auditLoggingService.logg(annotasjon.value(), annotasjon.type(), false,
                        hentOppslagsdata(List.of(ikkeTilgangTilAvtaleException.getAvtale())));
            }
        } catch (Exception e) {
            log.error("{}: Logging feilet", this.getClass().getName(), ex);
        }
    }

    /**
     * På grunn av at Collection, HashMap og ResponseEntity er generics, er vi nødt til å kverne igjennom mange
     * instanceof-sjekker for å finne ut om responsen fra controller-metoden som wrappes av Auditlogging-annotasjonen
     * faktisk inneholder en "auditerbar" avtale.
     * <p>
     * Hvis returverdien er en ResponseEntity eller HashMap, så "unboxer" vi disse og kaller funksjonen igjen.
     * I tilfellet hvor objektet er et HashMap prøver vi å hente ut avtaler fra "avtaler"-nøkkelen.
     */
    private Set<AuditElement> hentEntiteterSomKanAuditlogges(Object resultatobjekt) {
        if (resultatobjekt instanceof ResponseEntity<?> responseEntity) {
            // Rekursivt kall for å "unboxe" ResponseEntity
            return hentEntiteterSomKanAuditlogges(responseEntity.getBody());
        } else if (resultatobjekt instanceof Map<?, ?> hashmap) {
            // Rekursivt kall for å "unboxe" HashMap (vil sannsynligvis da treffe Collection-branchen under)
            return hentEntiteterSomKanAuditlogges(hashmap.get("avtaler"));
        }

        var entiteter = new ArrayList<AuditerbarEntitet>();
        if (resultatobjekt instanceof Collection<?> avtaler) {
            avtaler.forEach(avtale -> {
                if (avtale instanceof AuditerbarEntitet ae) {
                    entiteter.add(ae);
                }
            });
            if (avtaler.size() != entiteter.size()) {
                log.error("AuditLoggingAspect fant en respons som ikke inneholdt avtaler: {}",
                        avtaler.stream().findFirst().map(Object::getClass).map(Class::getName).orElse("null"));
            }
        } else if (resultatobjekt instanceof AuditerbarEntitet ae) {
            // Responsen var en enkelt auditentitet
            entiteter.add(ae);
        } else {
            log.error("AuditLoggingAspect støtter ikke denne typen responsobjekt: {}", resultatobjekt.getClass().getName());
        }
        return hentOppslagsdata(entiteter);
    }

    private static AuditLogging hentAuditLoggingAnnotasjon(JoinPoint joinPoint) {
        MethodSignature methodSignature = (MethodSignature) joinPoint.getSignature();
        return methodSignature.getMethod().getAnnotation(AuditLogging.class);
    }

    /**
     * Konverterer auditerbare avtaler til et FnrOgBedrift-sett for å sikre at vi får ut unike
     * oppslag (hvis vi ikke gjør dette vil man feks logge oppslag mot samme deltaker i to avtaler dobbelt).
     */
    private static @NotNull Set<AuditElement> hentOppslagsdata(Collection<AuditerbarEntitet> result) {
        return result.stream().map(AuditElement::of).collect(Collectors.toSet());
    }
}
