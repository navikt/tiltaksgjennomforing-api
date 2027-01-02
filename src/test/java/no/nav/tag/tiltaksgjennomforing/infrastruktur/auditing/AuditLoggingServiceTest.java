package no.nav.tag.tiltaksgjennomforing.infrastruktur.auditing;

import no.nav.tag.tiltaksgjennomforing.SyntetiskFnr;

import no.nav.tag.tiltaksgjennomforing.autorisasjon.TokenUtils;
import no.nav.tag.tiltaksgjennomforing.autorisasjon.TokenUtils.BrukerOgIssuer;
import no.nav.tag.tiltaksgjennomforing.avtale.Avtale;
import no.nav.tag.tiltaksgjennomforing.avtale.TestData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Optional;

import static no.nav.tag.tiltaksgjennomforing.autorisasjon.TokenUtils.Issuer.ISSUER_AAD;
import static no.nav.tag.tiltaksgjennomforing.autorisasjon.TokenUtils.Issuer.ISSUER_TOKENX;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SyntetiskFnr
@ExtendWith(MockitoExtension.class)
class AuditLoggingServiceTest {

    @Mock
    private TokenUtils tokenUtils;
    @Mock
    private AuditLogger auditLogger;
    @InjectMocks
    private AuditLoggingService auditLoggingService;

    @BeforeEach
    void setUp() {
        var request = new MockHttpServletRequest("POST", "/avtaler/123/godkjenn");
        request.setAttribute("correlationId", "correlation-id");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void logg_oppslag_sender_audit_entry_for_veileder() {
        Avtale avtale = TestData.enAvtaleMedAltUtfylt();
        when(tokenUtils.hentBrukerOgIssuer()).thenReturn(Optional.of(new BrukerOgIssuer(ISSUER_AAD, "Z123456")));

        auditLoggingService.loggOppslag("Godkjenn avtale", EventType.UPDATE, avtale);

        var captor = ArgumentCaptor.forClass(AuditEntry.class);
        verify(auditLogger).logg(captor.capture());
        AuditEntry entry = captor.getValue();
        assertThat(entry.utførtAv()).isEqualTo("Z123456");
        assertThat(entry.oppslagPå()).isEqualTo(avtale.getDeltakerFnr().asString());
        assertThat(entry.entitetId()).isEqualTo("%s-%s".formatted(avtale.getId(), avtale.getSistEndret()));
        assertThat(entry.eventType()).isEqualTo(EventType.UPDATE);
        assertThat(entry.forespørselTillatt()).isTrue();
        assertThat(entry.requestMethod()).isEqualTo("POST");
    }

    @Test
    void logg_oppslag_sender_ikke_audit_entry_naar_deltaker_godkjenner_egen_avtale() {
        Avtale avtale = TestData.enAvtaleMedAltUtfylt();
        when(tokenUtils.hentBrukerOgIssuer())
            .thenReturn(Optional.of(new BrukerOgIssuer(ISSUER_TOKENX, avtale.getDeltakerFnr().asString())));

        auditLoggingService.loggOppslag("Godkjenn avtale", EventType.UPDATE, avtale);

        verify(auditLogger, never()).logg(any());
    }
}
