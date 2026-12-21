package no.nav.tag.tiltaksgjennomforing.avtale.transportlag;

import lombok.Builder;
import lombok.NonNull;
import no.nav.tag.tiltaksgjennomforing.avtale.Avslagsårsak;
import no.nav.tag.tiltaksgjennomforing.avtale.NavIdent;
import no.nav.tag.tiltaksgjennomforing.avtale.RefusjonStatus;
import no.nav.tag.tiltaksgjennomforing.avtale.TilskuddPeriode;
import no.nav.tag.tiltaksgjennomforing.avtale.TilskuddPeriodeStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

@Builder(toBuilder = true)
public record TilskuddPeriodeDTO(
    UUID id,
    Integer beløp,
    @NonNull
    LocalDate startDato,
    @NonNull
    LocalDate sluttDato,
    NavIdent godkjentAvNavIdent,
    Instant godkjentTidspunkt,
    /**
     * "Enhet" i denne konteksten er oppfølgingsenheten til deltaker;
     * og betegnes også som "kostnadssted" i feks besluttervisning.
     * <p>
     * Beslutter kan velge å endre kostnadssted per tilskuddsperiode.
     * <p>
     * <b>Eksempel:</b> 1702 (Nav Inn-Trøndelag)
     */
    String enhet,
    String enhetsnavn,
    Integer lonnstilskuddProsent,
    Set<Avslagsårsak> avslagsårsaker,
    String avslagsforklaring,
    NavIdent avslåttAvNavIdent,
    Instant avslåttTidspunkt,
    Integer løpenummer,
    TilskuddPeriodeStatus status,
    RefusjonStatus refusjonStatus,
    boolean aktiv,
    LocalDate kanBesluttesFom,
    boolean kanBehandles
) {
    private static final LocalDate JAN_2026 = LocalDate.of(2026, 1, 1);

    public TilskuddPeriodeDTO(TilskuddPeriode periode) {
        this(
            periode.getId(),
            periode.getBeløp(),
            periode.getStartDato(),
            periode.getSluttDato(),
            periode.getGodkjentAvNavIdent(),
            periode.getGodkjentTidspunkt(),
            periode.getEnhet(),
            periode.getEnhetsnavn(),
            periode.getLonnstilskuddProsent(),
            periode.getAvslagsårsaker(),
            periode.getAvslagsforklaring(),
            periode.getAvslåttAvNavIdent(),
            periode.getAvslåttTidspunkt(),
            periode.getLøpenummer(),
            periode.getStatus(),
            periode.getRefusjonStatus(),
            periode.isAktiv(),
            periode.kanBesluttesFom(),
            periode.kanBehandles()
        );
    }

    public TilskuddPeriodeDTO utenNavTilknytning() {
        return utenNavTilknytningBuilder().build();
    }

    public TilskuddPeriodeDTO utenBelopOgNavTilknytning() {
        return utenNavTilknytningBuilder().beløp(null).build();
    }

    private TilskuddPeriodeDTOBuilder utenNavTilknytningBuilder() {
        return this.toBuilder()
            .enhet(null)
            .enhetsnavn(null);
    }
}
