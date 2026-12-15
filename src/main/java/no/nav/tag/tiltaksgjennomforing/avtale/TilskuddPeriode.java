package no.nav.tag.tiltaksgjennomforing.avtale;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.Convert;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;
import lombok.ToString;
import no.nav.tag.tiltaksgjennomforing.avtale.events.TilskuddsperiodeAnnullert;
import no.nav.tag.tiltaksgjennomforing.avtale.events.TilskuddsperiodeForkortet;
import no.nav.tag.tiltaksgjennomforing.exceptions.Feilkode;
import no.nav.tag.tiltaksgjennomforing.exceptions.FeilkodeException;
import no.nav.tag.tiltaksgjennomforing.utils.Now;
import no.nav.tag.tiltaksgjennomforing.utils.Periode;
import org.apache.commons.lang3.builder.CompareToBuilder;
import org.jetbrains.annotations.NotNull;

import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;

@Entity
@Data
@Slf4j
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@EqualsAndHashCode
public class TilskuddPeriode implements Comparable<TilskuddPeriode> {
    private static final LocalDate JAN_2027 = LocalDate.of(2027, 1, 1);

    @Id
    private UUID id = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY) // Unngå rekursiv query-loop (avtale.gjeldendetilskudd->tilskudd.avtale->...)
    @JoinColumn(name = "avtale_id")
    @JsonIgnore
    @ToString.Exclude
    private Avtale avtale;

    private Integer beløp;
    @NonNull
    private LocalDate startDato;
    @NonNull
    private LocalDate sluttDato;

    @Convert(converter = NavIdentConverter.class)
    private NavIdent godkjentAvNavIdent;

    private Instant godkjentTidspunkt;

    /**
     * "Enhet" i denne konteksten er oppfølgingsenheten til deltaker;
     * og betegnes også som "kostnadssted" i feks besluttervisning.
     * <p>
     * Beslutter kan velge å endre kostnadssted per tilskuddsperiode.
     * <p>
     * <b>Eksempel:</b> 1702 (Nav Inn-Trøndelag)
     */
    private String enhet;
    private String enhetsnavn;

    private Integer lonnstilskuddProsent;

    @Enumerated(EnumType.STRING)
    @ElementCollection(fetch = FetchType.LAZY)
    private Set<Avslagsårsak> avslagsårsaker = EnumSet.noneOf(Avslagsårsak.class);

    private String avslagsforklaring;
    @Convert(converter = NavIdentConverter.class)
    private NavIdent avslåttAvNavIdent;
    private Instant avslåttTidspunkt;
    private Integer løpenummer = 1;

    @Enumerated(EnumType.STRING)
    private TilskuddPeriodeStatus status = TilskuddPeriodeStatus.UBEHANDLET;

    @Enumerated(EnumType.STRING)
    private RefusjonStatus refusjonStatus = null;

    private boolean aktiv = true;

    public static UtledGjeldendeTilskuddsperiode utledGjeldendeTilskuddsperiode(Avtale avtale) {
        TreeSet<TilskuddPeriode> aktiveTilskuddsperioder = avtale.getTilskuddPeriode().stream()
            .filter(TilskuddPeriode::isAktiv)
            .collect(Collectors.toCollection(TreeSet::new));

        if (aktiveTilskuddsperioder.isEmpty()) {
            return UtledGjeldendeTilskuddsperiode.empty(
                UtledGjeldendeTilskuddsperiode.Forklaring.INGEN_AKTIVE_TILSKUDDSPERIODER
            );
        }

        Optional<TilskuddPeriode> førsteAvslått = aktiveTilskuddsperioder.stream()
            .filter(tilskuddPeriode -> tilskuddPeriode.getStatus() == TilskuddPeriodeStatus.AVSLÅTT)
            .findFirst();

        if (førsteAvslått.isPresent()) {
            return new UtledGjeldendeTilskuddsperiode(
                førsteAvslått.get(),
                UtledGjeldendeTilskuddsperiode.Forklaring.FORSTE_AVSLATTE_TILSKUDDSPERIODE
            );
        }

        Optional<TilskuddPeriode> forsteSomKanBehandles = aktiveTilskuddsperioder.stream()
            .filter(TilskuddPeriode::kanBehandles)
            .findFirst();

        if (forsteSomKanBehandles.isPresent()) {
            return new UtledGjeldendeTilskuddsperiode(
                forsteSomKanBehandles.get(),
                UtledGjeldendeTilskuddsperiode.Forklaring.FORSTE_TILSKUDDSPERIODE_SOM_KAN_BEHANDLES
            );
        }

        Optional<TilskuddPeriode> sisteGodkjente = aktiveTilskuddsperioder.descendingSet().stream()
            .filter(tp -> tp.getStatus() == TilskuddPeriodeStatus.GODKJENT)
            .findFirst();

        if (sisteGodkjente.isPresent()) {
            return new UtledGjeldendeTilskuddsperiode(
                sisteGodkjente.get(),
                UtledGjeldendeTilskuddsperiode.Forklaring.SISTE_GODKJENTE_TILSKUDDSPERIODE
            );
        }

        return new UtledGjeldendeTilskuddsperiode(
            aktiveTilskuddsperioder.getFirst(),
            UtledGjeldendeTilskuddsperiode.Forklaring.FORSTE_AKTIVE_TILSKUDDSPERIODE
        );
    }

    public TilskuddPeriode(Integer beløp, @NonNull LocalDate start, @NonNull LocalDate slutt) {
        this.beløp = beløp;
        this.startDato = start;
        this.sluttDato = slutt;
    }

    public TilskuddPeriode(Integer beløp, @NonNull LocalDate start, @NonNull LocalDate slutt, Integer lonnstilskuddProsent) {
        this.beløp = beløp;
        this.startDato = start;
        this.sluttDato = slutt;
        this.lonnstilskuddProsent = lonnstilskuddProsent;
    }

    public TilskuddPeriode deaktiverOgLagNyUbehandlet() {
        this.aktiv = false;
        TilskuddPeriode kopi = new TilskuddPeriode();
        kopi.id = UUID.randomUUID();
        kopi.løpenummer = this.løpenummer;
        kopi.beløp = this.beløp;
        kopi.lonnstilskuddProsent = this.lonnstilskuddProsent;
        kopi.startDato = this.startDato;
        kopi.sluttDato = this.sluttDato;
        kopi.avtale = this.avtale;
        kopi.aktiv = true;
        kopi.status = TilskuddPeriodeStatus.UBEHANDLET;
        kopi.enhet = this.enhet;
        kopi.enhetsnavn = this.enhetsnavn;
        return kopi;
    }

    private void sjekkOmKanBehandles() {
        if (status != TilskuddPeriodeStatus.UBEHANDLET) {
            throw new FeilkodeException(Feilkode.TILSKUDDSPERIODE_ER_ALLEREDE_BEHANDLET);
        }
        if (Now.localDate().isBefore(kanBesluttesFom())
            || getBeløp() == null) {
            // beløp kan være null når vi fortsatt ikke har sats for en VTAO-avtale
            throw new FeilkodeException(Feilkode.TILSKUDDSPERIODE_BEHANDLE_FOR_TIDLIG);
        }
        if (avtale.getKreverOppfolgingFrist() != null && startDato.isAfter(avtale.getKreverOppfolgingFrist())) {
            throw new FeilkodeException(Feilkode.KREVER_OPPFØLGING_AV_VTAO);
        }
    }

    private LocalDate kanBesluttesTidligstInnenforAarUtenVedtattBudsjett() {
        var startDatoMinus3Mnd = startDato.minusMonths(3);
        return startDatoMinus3Mnd.isBefore(TilskuddPeriode.JAN_2027) ? TilskuddPeriode.JAN_2027 : startDatoMinus3Mnd;
    }
    private boolean harIkkeBudsjettForPerioden() {
        return startDato.isAfter(JAN_2027.minusDays(1));
    }

    @JsonProperty
    public LocalDate kanBesluttesFom() {

        // TODO: Må oppdateres før årsskifte 2026/2027
        if (harIkkeBudsjettForPerioden()) {
            // Er perioden i et år som ikke har vedtatt budsjett kan man heller ikke godkjenne før det nye året starter
            // (feks kan man ikke godkjenne januar-perioden i oktober)
            return kanBesluttesTidligstInnenforAarUtenVedtattBudsjett();
        }
        if (løpenummer == 1) {
            // Første tilskuddsperiode må godkjennes for at avtale skal kunne inngås, og kan derfor godkjennes tidligere,
            // men ikke før budsjett er vedtatt for perioden
            return LocalDate.MIN;
        }
        return startDato.minusMonths(3);
    }

    void godkjenn(NavIdent beslutter) {
        sjekkOmKanBehandles();

        setGodkjentTidspunkt(Now.instant());
        setGodkjentAvNavIdent(beslutter);
        setStatus(TilskuddPeriodeStatus.GODKJENT);
    }

    void avslå(NavIdent beslutter, EnumSet<Avslagsårsak> avslagsårsaker, String avslagsforklaring) {
        sjekkOmKanBehandles();
        if (avslagsforklaring.isBlank()) {
            throw new FeilkodeException(Feilkode.TILSKUDDSPERIODE_AVSLAGSFORKLARING_PAAKREVD);
        }
        if (avslagsårsaker.isEmpty()) {
            throw new FeilkodeException(Feilkode.TILSKUDDSPERIODE_INGEN_AVSLAGSAARSAKER);
        }

        setAvslåttTidspunkt(Now.instant());
        setAvslåttAvNavIdent(beslutter);
        this.avslagsårsaker.addAll(avslagsårsaker);
        setAvslagsforklaring(avslagsforklaring);
        setStatus(TilskuddPeriodeStatus.AVSLÅTT);
    }

    @JsonProperty
    public boolean kanBehandles() {
        try {
            sjekkOmKanBehandles();
            return true;
        } catch (FeilkodeException e) {
            return false;
        }
    }

    @Override
    public int compareTo(@NotNull TilskuddPeriode o) {
        CompareToBuilder builder = new CompareToBuilder()
            .append(
                Optional.ofNullable(this.getAvtale()).map(Avtale::getId).orElse(null),
                Optional.ofNullable(o.getAvtale()).map(Avtale::getId).orElse(null)
            )
            .append(this.getLøpenummer(), o.getLøpenummer())
            .append(this.getStartDato(), o.getStartDato())
            .append(this.getSluttDato(), o.getSluttDato())
            .append(this.isAktiv(), o.isAktiv())
            .append(this.getStatus(), o.getStatus())
            .append(this.getRefusjonStatus(), o.getRefusjonStatus())
            .append(this.getBeløp(), o.getBeløp())
            .append(this.getGodkjentTidspunkt(), o.getGodkjentTidspunkt())
            .append(this.getEnhet(), o.getEnhet())
            .append(this.getEnhetsnavn(), o.getEnhetsnavn())
            .append(this.getLonnstilskuddProsent(), o.getLonnstilskuddProsent())
            .append(this.getGodkjentAvNavIdent(), o.getGodkjentAvNavIdent());

        if (TilskuddPeriodeStatus.AVSLÅTT.equals(this.getStatus()) && TilskuddPeriodeStatus.AVSLÅTT.equals(o.getStatus())) {
            builder
                .append(this.getAvslåttTidspunkt(), o.getAvslåttTidspunkt())
                .append(this.getAvslagsforklaring(), o.getAvslagsforklaring())
                .append(this.getAvslagsårsaker(), o.getAvslagsårsaker())
                .append(this.getAvslåttAvNavIdent(), o.getAvslåttAvNavIdent());
        }

        return builder.toComparison();
    }

    public boolean erUtetalingFailet() {
        return refusjonStatus == RefusjonStatus.UTBETALING_FEILET;
    }

    public boolean erUtbetalt() {
        return refusjonStatus == RefusjonStatus.UTBETALT || refusjonStatus == RefusjonStatus.KORRIGERT;
    }

    public boolean erRefusjonGodkjent() {
        return refusjonStatus == RefusjonStatus.SENDT_KRAV || refusjonStatus == RefusjonStatus.GODKJENT_MINUSBELØP || refusjonStatus == RefusjonStatus.GODKJENT_NULLBELØP;
    }

    public void annuller() {
        setStatus(TilskuddPeriodeStatus.ANNULLERT);
        if (refusjonStatus == RefusjonStatus.UTGÅTT) {
            log.atWarn()
                .addKeyValue("avtaleId", avtale.getId().toString())
                .log("Sender ikke annulleringsmelding for tilskuddsperiode {} med utgått refusjon.", id);
        } else {
            avtale.registrerHendelse(new TilskuddsperiodeAnnullert(avtale, this));
        }
    }

    public void slett() {
        setStatus(TilskuddPeriodeStatus.SLETTET);
        log.atInfo()
            .addKeyValue("avtaleId", avtale.getId().toString())
            .log("Sletter tilskuddsperiode {} med utgått refusjon.", id);
    }

    public void forkort(LocalDate nySluttDato) {
        setSluttDato(nySluttDato);
        if (status == TilskuddPeriodeStatus.GODKJENT) {
            avtale.registrerHendelse(new TilskuddsperiodeForkortet(avtale, this));
        }
    }

    public void forkort(LocalDate nySluttDato, Integer nyttBeløp) {
        setSluttDato(nySluttDato);
        setBeløp(nyttBeløp);
        if (status == TilskuddPeriodeStatus.GODKJENT) {
            avtale.registrerHendelse(new TilskuddsperiodeForkortet(avtale, this));
        }
    }

    public Periode getPeriode() {
        return Periode.av(startDato, sluttDato);
    }

}
