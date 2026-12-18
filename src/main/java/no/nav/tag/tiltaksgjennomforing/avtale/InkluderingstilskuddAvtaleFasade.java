package no.nav.tag.tiltaksgjennomforing.avtale;

import no.nav.tag.tiltaksgjennomforing.avtale.events.InkluderingstilskuddEndret;
import no.nav.tag.tiltaksgjennomforing.avtale.transportlag.EndreInkluderingstilskuddDTO;
import no.nav.tag.tiltaksgjennomforing.exceptions.Feilkode;
import no.nav.tag.tiltaksgjennomforing.exceptions.FeilkodeException;
import no.nav.tag.tiltaksgjennomforing.featuretoggles.FeatureToggleHolder;
import no.nav.tag.tiltaksgjennomforing.tilskuddsperiode.beregning.GenererTilskuddsperioder;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

import static no.nav.tag.tiltaksgjennomforing.featuretoggles.FeatureToggle.NY_INKLUDERINGSTILSKUDD;

public class InkluderingstilskuddAvtaleFasade {

    private final Avtale avtale;

    InkluderingstilskuddAvtaleFasade(Avtale avtale) {
        avtale.krevEnAvTiltakstyper(Tiltakstype.INKLUDERINGSTILSKUDD);
        this.avtale = avtale;
    }

    @Deprecated(since = "Bruk nye metoder for å legge til, redigere eller slette utgifter")
    public void endre(EndreInkluderingstilskuddDTO endreInkluderingstilskudd, NavIdent utfortAv) {
        avtale.sjekkAtIkkeAvtaleErAnnullert();

        Boolean nyInkluderingstilskudd = FeatureToggleHolder.get().isEnabled(NY_INKLUDERINGSTILSKUDD);
        if (nyInkluderingstilskudd) {
            throw new UnsupportedOperationException("Bruk nye metoder for å legge til, redigere eller slette utgifter");
        }
        if (!avtale.erGodkjentAvVeileder()) {
            throw new FeilkodeException(Feilkode.KAN_IKKE_ENDRE_INKLUDERINGSTILSKUDD_IKKE_INNGAATT_AVTALE);
        }
        if (endreInkluderingstilskudd.erTom()) {
            throw new FeilkodeException(Feilkode.KAN_IKKE_ENDRE_INKLUDERINGSTILSKUDD_TOM_LISTE);
        }
        if (endreInkluderingstilskudd.harMangler(false)) {
            throw new FeilkodeException(Feilkode.KAN_IKKE_ENDRE_INKLUDERINGSTILSKUDD_MANGLER_DATA);
        }
        if (endreInkluderingstilskudd.overskriderMaksbelop(avtale)) {
            throw new FeilkodeException(Feilkode.INKLUDERINGSTILSKUDD_SUM_FOR_HØY);
        }
        // Sjekk at det er like mange utgifter på forrige versjon som det er id'er i request. Hvis ikke er ikke frontend i sync
        if (!endreInkluderingstilskudd.harAlleTidligereUtgifter(avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift())) {
            throw new FeilkodeException(Feilkode.KAN_IKKE_ENDRE_INKLUDERINGSTILSKUDD_TOM_LISTE);
        }
        AvtaleInnhold nyVersjon = avtale.nyGodkjentVersjon(AvtaleInnholdType.ENDRE_INKLUDERINGSTILSKUDD);

        List<Inkluderingstilskuddsutgift> nyeInkluderingstilskuddsutgifter = endreInkluderingstilskudd.getInkluderingstilskuddsutgift()
            .stream()
            .filter(e -> e.id() == null)
            .map(Inkluderingstilskuddsutgift::new)
            .toList();

        nyVersjon.getInkluderingstilskuddsutgift().addAll(nyeInkluderingstilskuddsutgifter);
        nyVersjon.getInkluderingstilskuddsutgift().forEach(i -> i.setAvtaleInnhold(nyVersjon));
        avtale.utforEndring(new InkluderingstilskuddEndret(avtale, utfortAv));
    }

    public void leggeTil(
        List<Inkluderingstilskuddsutgift> nyeInkluderingstilskuddsutgifter,
        NavIdent utfortAv
    ) {
        avtale.sjekkAtIkkeAvtaleErAnnullert();

        if (!avtale.erGodkjentAvVeileder()) {
            throw new FeilkodeException(Feilkode.KAN_IKKE_ENDRE_INKLUDERINGSTILSKUDD_IKKE_INNGAATT_AVTALE);
        }
        if (nyeInkluderingstilskuddsutgifter.isEmpty()) {
            throw new FeilkodeException(Feilkode.KAN_IKKE_ENDRE_INKLUDERINGSTILSKUDD_TOM_LISTE);
        }

        AvtaleInnhold nyVersjon = avtale.nyGodkjentVersjon(AvtaleInnholdType.LEGG_TIL_INKLUDERINGSTILSKUDD);
        nyVersjon.getInkluderingstilskuddsutgift().addAll(nyeInkluderingstilskuddsutgifter);
        nyVersjon.getInkluderingstilskuddsutgift().forEach(i -> i.setAvtaleInnhold(nyVersjon));

        List<TilskuddPeriode> nyeTilskuddsperioder = avtale.beregningStrategi().genererTilskuddsperioder(
            GenererTilskuddsperioder.fra(nyeInkluderingstilskuddsutgifter)
        );
        avtale.getTilskuddPeriode().addAll(nyeTilskuddsperioder);

        if (nyVersjon.overskriderInkluderingstilskuddMaksbelop()) {
            throw new FeilkodeException(Feilkode.INKLUDERINGSTILSKUDD_SUM_FOR_HØY);
        }
        avtale.utforEndring(new InkluderingstilskuddEndret(avtale, utfortAv));
    }

    public void slette(
        List<Inkluderingstilskuddsutgift> utgifterSomSkalSlettes,
        NavIdent utfortAv
    ) {
        avtale.sjekkAtIkkeAvtaleErAnnullert();

        if (!avtale.erGodkjentAvVeileder()) {
            throw new FeilkodeException(Feilkode.KAN_IKKE_ENDRE_INKLUDERINGSTILSKUDD_IKKE_INNGAATT_AVTALE);
        }
        if (utgifterSomSkalSlettes.isEmpty()) {
            throw new FeilkodeException(Feilkode.KAN_IKKE_ENDRE_INKLUDERINGSTILSKUDD_TOM_LISTE);
        }

        List<TilskuddPeriode> fjernedePerioder = utledPerioderSomKanSlettes(utgifterSomSkalSlettes);
        fjernedePerioder.forEach(this::slettDekativerEllerAnnullerTilskuddsperiode);

        AvtaleInnhold nyVersjon = avtale.nyGodkjentVersjon(AvtaleInnholdType.SLETT_INKLUDERINGSTILSKUDD);
        nyVersjon.getInkluderingstilskuddsutgift().removeIf(utgift -> fjernedePerioder.contains(utgift.getTilskuddperiode()));
        avtale.utforEndring(new InkluderingstilskuddEndret(avtale, utfortAv));
    }

    public void rediger(
        UUID id,
        Inkluderingstilskuddsutgift redigertUtgift,
        NavIdent utfortAv
    ) {
        avtale.sjekkAtIkkeAvtaleErAnnullert();

        if (Objects.isNull(redigertUtgift)) {
            throw new FeilkodeException(Feilkode.KAN_IKKE_ENDRE_INKLUDERINGSTILSKUDD_TOM_LISTE);
        }
        if (!avtale.erGodkjentAvVeileder()) {
            throw new FeilkodeException(Feilkode.KAN_IKKE_ENDRE_INKLUDERINGSTILSKUDD_IKKE_INNGAATT_AVTALE);
        }

        Inkluderingstilskuddsutgift utgfitSomSkalRedigiers = avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift()
            .stream()
            .filter(utgift -> utgift.getId().equals(id))
            .findFirst()
            .orElseThrow(() -> new FeilkodeException(Feilkode.KAN_IKKE_ENDRE_INKLUDERINGSTILSKUDD_TOM_LISTE));

        TilskuddPeriode periodeSomSkalSlettes = utgfitSomSkalRedigiers.getTilskuddperiode();
        if (!kanEndreTilskuddsperiode(periodeSomSkalSlettes)) {
            throw new FeilkodeException(Feilkode.INKLUDERINGSTILSKUDD_KAN_IKKE_REDIGERE_UTGIFT);
        }

        slettDekativerEllerAnnullerTilskuddsperiode(periodeSomSkalSlettes);

        TilskuddPeriode nyTilskuddsperioder = avtale.beregningStrategi()
            .genererTilskuddsperioder(GenererTilskuddsperioder.fra(List.of(redigertUtgift)))
            .stream()
            .findFirst()
            .orElseThrow(() -> new FeilkodeException(Feilkode.INKLUDERINGSTILSKUDD_KAN_IKKE_REDIGERE_UTGIFT));

        if (periodeSomSkalSlettes.getStatus().erAvslatt()) {
            nyTilskuddsperioder.setLøpenummer(periodeSomSkalSlettes.getLøpenummer());
        }

        AvtaleInnhold nyVersjon = avtale.nyGodkjentVersjon(AvtaleInnholdType.REDIGER_INKLUDERINGSTILSKUDD);

        redigertUtgift.setId(null); // Generer ny id for utgiften
        redigertUtgift.setTilskuddperiode(nyTilskuddsperioder);
        redigertUtgift.setAvtaleInnhold(nyVersjon);

        nyVersjon.getInkluderingstilskuddsutgift().removeIf(utgift -> utgift.getTilskuddperiode() == periodeSomSkalSlettes);
        nyVersjon.getInkluderingstilskuddsutgift().add(redigertUtgift);
        avtale.getTilskuddPeriode().add(nyTilskuddsperioder);

        if (nyVersjon.overskriderInkluderingstilskuddMaksbelop()) {
            throw new FeilkodeException(Feilkode.INKLUDERINGSTILSKUDD_SUM_FOR_HØY);
        }

        avtale.utforEndring(new InkluderingstilskuddEndret(avtale, utfortAv));
    }

    private List<TilskuddPeriode> utledPerioderSomKanSlettes(List<Inkluderingstilskuddsutgift> utgifter) {
        List<TilskuddPeriode> fjernedePerioder = utgifter.stream()
            .map(Inkluderingstilskuddsutgift::getTilskuddperiode)
            .filter(Objects::nonNull)
            .toList();

        boolean kanAllePerioderSlettes = fjernedePerioder.stream().allMatch(this::kanEndreTilskuddsperiode);
        if (fjernedePerioder.isEmpty() || !kanAllePerioderSlettes) {
            throw new FeilkodeException(Feilkode.INKLUDERINGSTILSKUDD_KAN_IKKE_SLETTE_UTGIFT);
        }

        return fjernedePerioder;
    }

    private boolean kanEndreTilskuddsperiode(TilskuddPeriode tp) {
        return tp != null &&
            tp.getStatus() != null &&
            tp.getStatus().erUbehandletEllerGodkjentEllerAvslatt() &&
            !tp.erRefusjonGodkjent() &&
            !tp.erUtbetalt() &&
            !tp.erUtetalingFailet();
    }

    private void slettDekativerEllerAnnullerTilskuddsperiode(TilskuddPeriode tp) {
        avtale.getTilskuddPeriode().remove(tp);
        if (tp.getStatus().erGodkjent()) {
            tp.annuller();
        } else if (tp.getStatus().erUbehandlet()) {
            tp.setAktiv(false);
            tp.slett();
        } else {
            tp.setAktiv(false);
        }
        avtale.getTilskuddPeriode().add(tp);
    }
}
