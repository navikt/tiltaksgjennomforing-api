package no.nav.tag.tiltaksgjennomforing.avtale;

import no.nav.tag.tiltaksgjennomforing.SyntetiskFnr;
import no.nav.tag.tiltaksgjennomforing.avtale.transportlag.EndreInkluderingstilskuddDTO;
import no.nav.tag.tiltaksgjennomforing.avtale.transportlag.InkluderingstilskuddsutgiftDTO;
import no.nav.tag.tiltaksgjennomforing.exceptions.Feilkode;
import no.nav.tag.tiltaksgjennomforing.featuretoggles.FeatureToggle;
import no.nav.tag.tiltaksgjennomforing.featuretoggles.FeatureToggleHolder;
import no.nav.tag.tiltaksgjennomforing.featuretoggles.FeatureToggleService;
import no.nav.tag.tiltaksgjennomforing.utils.Now;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static no.nav.tag.tiltaksgjennomforing.AssertFeilkode.assertFeilkode;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@SyntetiskFnr
public class InkluderingstilskuddTest {
    private FeatureToggleService featureToggleService;

    @BeforeEach
    public void setup() {
        Now.fixedDate(LocalDate.of(2027, 1, 1));
        featureToggleService = mock(FeatureToggleService.class);
        when(featureToggleService.isEnabled(FeatureToggle.NY_INKLUDERINGSTILSKUDD)).thenReturn(true);
        new FeatureToggleHolder(featureToggleService);
    }

    @AfterEach
    public void tearDown() {
        FeatureToggleHolder.reset();
        Now.resetClock();
    }

    @Test
    public void endreInkluderingstilskudd_verifisere_enkel_endring() {
        Avtale avtale = TestData.enInkluderingstilskuddAvtale();
        avtale.endreAvtale(TestData.endringPåAlleInkluderingstilskuddFelter(), Avtalerolle.VEILEDER);

        assertThat(avtale.getTilskuddPeriode())
            .extracting(TilskuddPeriode::getLøpenummer, TilskuddPeriode::getBeløp)
            .containsExactlyInAnyOrder(tuple(1, 13337), tuple(2, 25697), tuple(3, 7195));
    }

    @Test
    public void endreAvtale_med_uendrede_utgifter_skal_koble_utgiftene_til_avtalens_tilskuddsperioder() {
        Avtale avtale = TestData.enInkluderingstilskuddAvtale();
        avtale.endreAvtale(TestData.endringPåAlleInkluderingstilskuddFelter(), Avtalerolle.VEILEDER);

        assertThat(avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift())
            .allSatisfy(utgift -> assertThat(avtale.getTilskuddPeriode()).contains(utgift.getTilskuddperiode()));
    }

    @Test
    public void endreInkluderingstilskudd_kaster_feil_naar_ny_inkluderingstilskudd_er_paa() {
        Avtale avtale = godkjentInkluderingstilskuddAvtale();
        List<InkluderingstilskuddsutgiftDTO> eksisterendeUtgifter = InkluderingstilskuddsutgiftDTO.map(
            avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift()
        );
        EndreInkluderingstilskuddDTO endreDto = TestData.endringMedNyeInkluderingstilskudd(eksisterendeUtgifter);

        assertThatThrownBy(() -> avtale.endreInkluderingstilskudd(endreDto, TestData.enNavIdent()))
            .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    public void endreInkluderingstilskudd_fungerer_naar_ny_inkluderingstilskudd_er_av() {
        when(featureToggleService.isEnabled(FeatureToggle.NY_INKLUDERINGSTILSKUDD)).thenReturn(false);
        Avtale avtale = godkjentInkluderingstilskuddAvtale();
        List<InkluderingstilskuddsutgiftDTO> eksisterendeUtgifter = InkluderingstilskuddsutgiftDTO.map(
            avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift()
        );
        EndreInkluderingstilskuddDTO endreDto = TestData.endringMedNyeInkluderingstilskudd(eksisterendeUtgifter);

        avtale.endreInkluderingstilskudd(endreDto, TestData.enNavIdent());

        assertThat(avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift()).hasSize(4);
    }

    @Test
    public void leggeTilInkluderingstilskudd_verifisere_endring_etter_godkjenning() {
        Avtale avtale = godkjentInkluderingstilskuddAvtale();
        Inkluderingstilskuddsutgift nyUtgift = new Inkluderingstilskuddsutgift(
            TestData.enInkluderingstilskuddsutgiftDto(13337, InkluderingstilskuddsutgiftType.PROGRAMVARE)
        );

        avtale.leggeTilInkluderingstilskudd(List.of(nyUtgift), TestData.enNavIdent());

        assertThat(avtale.getTilskuddPeriode())
            .extracting(TilskuddPeriode::getLøpenummer)
            .containsExactlyInAnyOrder(1, 2, 3, 4);
        assertThat(avtale.getTilskuddPeriode())
            .filteredOn(periode -> periode.getLøpenummer() == 4)
            .singleElement()
            .extracting(TilskuddPeriode::getBeløp)
            .isEqualTo(13337);
        assertThat(avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift()).hasSize(4);
    }

    @Test
    public void leggeTilInkluderingstilskudd_nye_utgifter_faar_tilskuddsperioder() {
        Avtale avtale = godkjentInkluderingstilskuddAvtale();
        InkluderingstilskuddsutgiftDTO nyUtgiftDto = TestData.enInkluderingstilskuddsutgiftDto(
            4200,
            InkluderingstilskuddsutgiftType.TILRETTELEGGINGSBEHOV
        );

        avtale.leggeTilInkluderingstilskudd(List.of(new Inkluderingstilskuddsutgift(nyUtgiftDto)), TestData.enNavIdent());

        assertThat(avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift())
            .hasSize(4)
            .allSatisfy(utgift -> {
                assertThat(utgift.getTilskuddperiode()).isNotNull();
                assertThat(avtale.getTilskuddPeriode()).contains(utgift.getTilskuddperiode());
            });
        assertThat(avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift())
            .filteredOn(utgift -> utgift.getType() == InkluderingstilskuddsutgiftType.TILRETTELEGGINGSBEHOV)
            .singleElement()
            .extracting(Inkluderingstilskuddsutgift::getTilskuddperiode)
            .satisfies(periode -> {
                assertThat(periode.getBeløp()).isEqualTo(4200);
                assertThat(periode.getStartDato()).isEqualTo(nyUtgiftDto.startdato());
                assertThat(periode.getSluttDato()).isEqualTo(nyUtgiftDto.sluttdato());
                assertThat(periode.getStatus()).isEqualTo(TilskuddPeriodeStatus.UBEHANDLET);
            });
    }

    @Test
    public void sletteInkluderingstilskudd_kaster_feil_for_utgift_uten_tilskuddsperiode() {
        Avtale avtale = godkjentInkluderingstilskuddAvtale();
        AvtaleInnhold forrigeVersjon = avtale.getGjeldendeInnhold();
        Inkluderingstilskuddsutgift utgiftUtenPeriode = forrigeVersjon.getInkluderingstilskuddsutgift().getFirst();
        utgiftUtenPeriode.setTilskuddperiode(null);

        assertFeilkode(
            Feilkode.INKLUDERINGSTILSKUDD_KAN_IKKE_SLETTE_UTGIFT,
            () -> avtale.sletteInkluderingstilskudd(List.of(utgiftUtenPeriode), TestData.enNavIdent())
        );

        assertThat(avtale.getGjeldendeInnhold()).isSameAs(forrigeVersjon);
        assertThat(avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift())
            .hasSize(3)
            .contains(utgiftUtenPeriode);
    }

    @Test
    public void sletteInkluderingstilskudd_utgift_med_godkjent_tilskuddsperiode_annullerer_periode_og_beholder_i_forrige_versjon() {
        Avtale avtale = godkjentInkluderingstilskuddAvtale();
        AvtaleInnhold forrigeVersjon = avtale.getGjeldendeInnhold();
        Inkluderingstilskuddsutgift utgiftSomFjernes = forrigeVersjon.getInkluderingstilskuddsutgift().getFirst();
        TilskuddPeriode godkjentPeriode = utgiftSomFjernes.getTilskuddperiode();
        godkjentPeriode.setStatus(TilskuddPeriodeStatus.GODKJENT);

        avtale.sletteInkluderingstilskudd(List.of(utgiftSomFjernes), TestData.enNavIdent());

        assertThat(avtale.getGjeldendeInnhold().getVersjon()).isEqualTo(forrigeVersjon.getVersjon() + 1);
        assertThat(forrigeVersjon.getInkluderingstilskuddsutgift())
            .hasSize(3)
            .contains(utgiftSomFjernes);
        assertThat(avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift())
            .hasSize(2)
            .noneMatch(utgift -> utgift.getTilskuddperiode() == godkjentPeriode);
        assertThat(avtale.getTilskuddPeriode())
            .hasSize(3)
            .contains(godkjentPeriode);
        assertThat(godkjentPeriode.getStatus()).isEqualTo(TilskuddPeriodeStatus.ANNULLERT);
    }

    @Test
    public void sletteInkluderingstilskudd_utgift_med_ubehandlet_tilskuddsperiode_sletter_periode_og_beholder_i_forrige_versjon() {
        Avtale avtale = godkjentInkluderingstilskuddAvtale();
        AvtaleInnhold forrigeVersjon = avtale.getGjeldendeInnhold();
        Inkluderingstilskuddsutgift utgiftSomFjernes = forrigeVersjon.getInkluderingstilskuddsutgift().getFirst();
        TilskuddPeriode ubehandletPeriode = utgiftSomFjernes.getTilskuddperiode();
        assertThat(ubehandletPeriode.getStatus()).isEqualTo(TilskuddPeriodeStatus.UBEHANDLET);

        avtale.sletteInkluderingstilskudd(List.of(utgiftSomFjernes), TestData.enNavIdent());

        assertThat(avtale.getGjeldendeInnhold().getVersjon()).isEqualTo(forrigeVersjon.getVersjon() + 1);
        assertThat(forrigeVersjon.getInkluderingstilskuddsutgift())
            .hasSize(3)
            .contains(utgiftSomFjernes);
        assertThat(avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift())
            .hasSize(2)
            .noneMatch(utgift -> utgift.getTilskuddperiode() == ubehandletPeriode);
        assertThat(avtale.getTilskuddPeriode())
            .hasSize(3)
            .contains(ubehandletPeriode);
        assertThat(ubehandletPeriode.getStatus()).isEqualTo(TilskuddPeriodeStatus.SLETTET);
        assertThat(ubehandletPeriode.isAktiv()).isFalse();
        assertThat(avtale.getGjeldendeTilskuddsperiode()).isNotEqualTo(ubehandletPeriode);
    }

    @Test
    public void sletteInkluderingstilskudd_utgift_med_avslaatt_tilskuddsperiode_deaktiverer_periode_og_fjerner_utgift_i_ny_versjon() {
        Avtale avtale = godkjentInkluderingstilskuddAvtale();
        AvtaleInnhold forrigeVersjon = avtale.getGjeldendeInnhold();
        Inkluderingstilskuddsutgift avslattUtgift = forrigeVersjon.getInkluderingstilskuddsutgift().getFirst();
        TilskuddPeriode avslattPeriode = avslattUtgift.getTilskuddperiode();
        avslattPeriode.setStatus(TilskuddPeriodeStatus.AVSLÅTT);

        avtale.sletteInkluderingstilskudd(List.of(avslattUtgift), TestData.enNavIdent());

        assertThat(avtale.getGjeldendeInnhold().getVersjon()).isEqualTo(forrigeVersjon.getVersjon() + 1);
        assertThat(forrigeVersjon.getInkluderingstilskuddsutgift())
            .hasSize(3)
            .contains(avslattUtgift);
        assertThat(avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift())
            .hasSize(2)
            .noneMatch(utgift -> utgift.getTilskuddperiode() == avslattPeriode);
        assertThat(avtale.getTilskuddPeriode())
            .hasSize(3)
            .contains(avslattPeriode);
        assertThat(avslattPeriode.getStatus()).isEqualTo(TilskuddPeriodeStatus.AVSLÅTT);
        assertThat(avslattPeriode.isAktiv()).isFalse();
        assertThat(avtale.getGjeldendeTilskuddsperiode()).isNotEqualTo(avslattPeriode);
    }

    @Test
    public void reaktiverTilskuddsperiodeOgSendTilbakeTilBeslutter_erstatter_periode_for_avslaatt_utgift_uten_ny_versjon() {
        Avtale avtale = godkjentInkluderingstilskuddAvtale();
        AvtaleInnhold forrigeVersjon = avtale.getGjeldendeInnhold();
        Inkluderingstilskuddsutgift avslattUtgift = forrigeVersjon.getInkluderingstilskuddsutgift().getFirst();
        TilskuddPeriode avslattPeriode = avslattUtgift.getTilskuddperiode();
        avslattPeriode.setStatus(TilskuddPeriodeStatus.AVSLÅTT);

        avtale.reaktiverTilskuddsperiodeOgSendTilbakeTilBeslutter();

        TilskuddPeriode nyPeriode = avslattUtgift.getTilskuddperiode();

        assertThat(avtale.getGjeldendeInnhold()).isSameAs(forrigeVersjon);
        assertThat(avtale.getGjeldendeInnhold().getVersjon()).isEqualTo(forrigeVersjon.getVersjon());
        assertThat(avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift())
            .hasSize(3)
            .contains(avslattUtgift)
            .noneMatch(utgift -> utgift.getTilskuddperiode() == avslattPeriode);
        assertThat(avslattPeriode.getStatus()).isEqualTo(TilskuddPeriodeStatus.AVSLÅTT);
        assertThat(avslattPeriode.isAktiv()).isFalse();
        assertThat(nyPeriode)
            .isNotSameAs(avslattPeriode)
            .isIn(avtale.getTilskuddPeriode());
        assertThat(nyPeriode.getStatus()).isEqualTo(TilskuddPeriodeStatus.UBEHANDLET);
        assertThat(nyPeriode.isAktiv()).isTrue();
        assertThat(nyPeriode.getStartDato()).isEqualTo(avslattPeriode.getStartDato());
        assertThat(nyPeriode.getSluttDato()).isEqualTo(avslattPeriode.getSluttDato());
    }

    @Test
    public void reaktiverTilskuddsperiodeOgSendTilbakeTilBeslutter_haandterer_flere_avslaatte_utgifter_uten_ny_versjon() {
        Avtale avtale = godkjentInkluderingstilskuddAvtale();
        AvtaleInnhold forrigeVersjon = avtale.getGjeldendeInnhold();
        List<Inkluderingstilskuddsutgift> avslatteUtgifter = forrigeVersjon.getInkluderingstilskuddsutgift().subList(0, 2);
        List<TilskuddPeriode> avslattePerioder = avslatteUtgifter.stream()
            .map(Inkluderingstilskuddsutgift::getTilskuddperiode)
            .toList();
        avslattePerioder.forEach(periode -> periode.setStatus(TilskuddPeriodeStatus.AVSLÅTT));

        avtale.reaktiverTilskuddsperiodeOgSendTilbakeTilBeslutter();

        assertThat(avtale.getGjeldendeInnhold()).isSameAs(forrigeVersjon);
        assertThat(avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift())
            .hasSize(3)
            .containsAll(avslatteUtgifter)
            .noneMatch(utgift -> avslattePerioder.contains(utgift.getTilskuddperiode()));
        assertThat(avslattePerioder).allSatisfy(periode -> {
            assertThat(periode.getStatus()).isEqualTo(TilskuddPeriodeStatus.AVSLÅTT);
            assertThat(periode.isAktiv()).isFalse();
        });
        assertThat(avslatteUtgifter)
            .extracting(Inkluderingstilskuddsutgift::getTilskuddperiode)
            .allSatisfy(periode -> {
                assertThat(periode.getStatus()).isEqualTo(TilskuddPeriodeStatus.UBEHANDLET);
                assertThat(periode.isAktiv()).isTrue();
            });
    }

    @ParameterizedTest
    @EnumSource(
        value = RefusjonStatus.class,
        names = {"SENDT_KRAV", "GODKJENT_MINUSBELØP", "GODKJENT_NULLBELØP", "UTBETALT", "KORRIGERT", "UTBETALING_FEILET"}
    )
    public void sletteInkluderingstilskudd_kaster_feil_uten_ny_versjon_naar_tilskuddsperiode_har_godkjent_eller_utbetalt_refusjon(
        RefusjonStatus refusjonStatus
    ) {
        Avtale avtale = godkjentInkluderingstilskuddAvtale();
        AvtaleInnhold forrigeVersjon = avtale.getGjeldendeInnhold();
        int versjonFør = forrigeVersjon.getVersjon();
        Inkluderingstilskuddsutgift utgiftSomFjernes = forrigeVersjon.getInkluderingstilskuddsutgift().getFirst();
        TilskuddPeriode periode = utgiftSomFjernes.getTilskuddperiode();
        periode.setStatus(TilskuddPeriodeStatus.GODKJENT);
        periode.setRefusjonStatus(refusjonStatus);

        assertFeilkode(
            Feilkode.INKLUDERINGSTILSKUDD_KAN_IKKE_SLETTE_UTGIFT,
            () -> avtale.sletteInkluderingstilskudd(List.of(utgiftSomFjernes), TestData.enNavIdent())
        );

        assertThat(avtale.getGjeldendeInnhold()).isSameAs(forrigeVersjon);
        assertThat(avtale.getGjeldendeInnhold().getVersjon()).isEqualTo(versjonFør);
        assertThat(avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift()).contains(utgiftSomFjernes);
        assertThat(periode.getStatus()).isEqualTo(TilskuddPeriodeStatus.GODKJENT);
    }

    private Avtale godkjentInkluderingstilskuddAvtale() {
        Avtale avtale = TestData.enInkluderingstilskuddAvtale();
        avtale.godkjennForArbeidsgiver(TestData.enArbeidsgiver().getIdentifikator());
        avtale.godkjennForVeilederOgDeltaker(TestData.enNavIdent(), TestData.enGodkjentPaVegneGrunn());
        // Testen lagrer ikke til database, så id må settes manuelt på eksisterende utgifter
        avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift().forEach(utgift -> utgift.setId(UUID.randomUUID()));
        return avtale;
    }
}
