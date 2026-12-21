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

import java.time.Instant;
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

        assertThatThrownBy(() -> avtale.somInkluderingstilskudd().endre(endreDto, TestData.enNavIdent()))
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

        avtale.somInkluderingstilskudd().endre(endreDto, TestData.enNavIdent());

        assertThat(avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift()).hasSize(4);
    }

    @Test
    public void leggeTilInkluderingstilskudd_verifisere_endring_etter_godkjenning() {
        Avtale avtale = godkjentInkluderingstilskuddAvtale();
        Inkluderingstilskuddsutgift nyUtgift = new Inkluderingstilskuddsutgift(
            TestData.enInkluderingstilskuddsutgiftDto(13337, InkluderingstilskuddsutgiftType.PROGRAMVARE)
        );

        avtale.somInkluderingstilskudd().leggeTil(nyUtgift, TestData.enNavIdent());

        assertThat(avtale.getTilskuddPeriode())
            .extracting(TilskuddPeriode::getLøpenummer)
            .containsExactlyInAnyOrder(1, 2, 3, 4);
        assertThat(avtale.getTilskuddPeriode())
            .filteredOn(periode -> periode.getLøpenummer() == 4)
            .singleElement()
            .extracting(TilskuddPeriode::getBeløp)
            .isEqualTo(13337);
        assertThat(avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift())
            .hasSize(4)
            .allSatisfy(utgift -> assertThat(utgift.getAvtaleInnhold()).isSameAs(avtale.getGjeldendeInnhold()));
    }

    @Test
    public void leggeTilInkluderingstilskudd_nye_utgifter_faar_tilskuddsperioder() {
        Avtale avtale = godkjentInkluderingstilskuddAvtale();
        InkluderingstilskuddsutgiftDTO nyUtgiftDto = TestData.enInkluderingstilskuddsutgiftDto(
            4200,
            InkluderingstilskuddsutgiftType.TILRETTELEGGINGSBEHOV
        );

        avtale.somInkluderingstilskudd().leggeTil(new Inkluderingstilskuddsutgift(nyUtgiftDto), TestData.enNavIdent());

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
    public void leggeTilInkluderingstilskudd_kan_legge_til_utgift_naar_avtalen_har_null_utgifter() {
        Avtale avtale = godkjentInkluderingstilskuddAvtale();
        List<Inkluderingstilskuddsutgift> alleUtgifter = List.copyOf(avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift());
        avtale.somInkluderingstilskudd().slette(alleUtgifter, TestData.enNavIdent());
        assertThat(avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift()).isEmpty();

        Inkluderingstilskuddsutgift nyUtgift = new Inkluderingstilskuddsutgift(
            TestData.enInkluderingstilskuddsutgiftDto(5500, InkluderingstilskuddsutgiftType.PROGRAMVARE)
        );

        avtale.somInkluderingstilskudd().leggeTil(nyUtgift, TestData.enNavIdent());

        assertThat(avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift())
            .singleElement()
            .satisfies(utgift -> {
                assertThat(utgift.getAvtaleInnhold()).isSameAs(avtale.getGjeldendeInnhold());
                assertThat(utgift.getTilskuddperiode()).isNotNull();
                assertThat(utgift.getTilskuddperiode().getBeløp()).isEqualTo(5500);
                assertThat(utgift.getTilskuddperiode().getStatus()).isEqualTo(TilskuddPeriodeStatus.UBEHANDLET);
                assertThat(avtale.getTilskuddPeriode()).contains(utgift.getTilskuddperiode());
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
            () -> avtale.somInkluderingstilskudd().slette(List.of(utgiftUtenPeriode), TestData.enNavIdent())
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

        avtale.somInkluderingstilskudd().slette(List.of(utgiftSomFjernes), TestData.enNavIdent());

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

        avtale.somInkluderingstilskudd().slette(List.of(utgiftSomFjernes), TestData.enNavIdent());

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

        avtale.somInkluderingstilskudd().slette(List.of(avslattUtgift), TestData.enNavIdent());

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
            () -> avtale.somInkluderingstilskudd().slette(List.of(utgiftSomFjernes), TestData.enNavIdent())
        );

        assertThat(avtale.getGjeldendeInnhold()).isSameAs(forrigeVersjon);
        assertThat(avtale.getGjeldendeInnhold().getVersjon()).isEqualTo(versjonFør);
        assertThat(avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift()).contains(utgiftSomFjernes);
        assertThat(periode.getStatus()).isEqualTo(TilskuddPeriodeStatus.GODKJENT);
    }

    @Test
    public void redigerInkluderingstilskudd_utgift_med_ubehandlet_tilskuddsperiode_sletter_gammel_og_oppretter_ny_periode() {
        Avtale avtale = godkjentInkluderingstilskuddAvtale();
        AvtaleInnhold forrigeVersjon = avtale.getGjeldendeInnhold();
        Inkluderingstilskuddsutgift utgiftSomRedigeres = forrigeVersjon.getInkluderingstilskuddsutgift().getFirst();
        TilskuddPeriode gammelPeriode = utgiftSomRedigeres.getTilskuddperiode();
        Inkluderingstilskuddsutgift redigertUtgift = new Inkluderingstilskuddsutgift(
            TestData.enInkluderingstilskuddsutgiftDto(9999, InkluderingstilskuddsutgiftType.PROGRAMVARE)
        );

        avtale.somInkluderingstilskudd().rediger(utgiftSomRedigeres.getId(), redigertUtgift, TestData.enNavIdent());

        TilskuddPeriode nyPeriode = redigertUtgift.getTilskuddperiode();

        assertThat(avtale.getGjeldendeInnhold().getVersjon()).isEqualTo(forrigeVersjon.getVersjon() + 1);
        assertThat(avtale.getGjeldendeInnhold().getInnholdType()).isEqualTo(AvtaleInnholdType.REDIGER_INKLUDERINGSTILSKUDD);
        assertThat(forrigeVersjon.getInkluderingstilskuddsutgift())
            .hasSize(3)
            .contains(utgiftSomRedigeres);
        assertThat(avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift())
            .hasSize(3)
            .contains(redigertUtgift)
            .noneMatch(utgift -> utgift.getTilskuddperiode() == gammelPeriode)
            .allSatisfy(utgift -> assertThat(utgift.getAvtaleInnhold()).isSameAs(avtale.getGjeldendeInnhold()));
        assertThat(gammelPeriode.getStatus()).isEqualTo(TilskuddPeriodeStatus.SLETTET);
        assertThat(gammelPeriode.isAktiv()).isFalse();
        assertThat(nyPeriode)
            .isNotNull()
            .isNotSameAs(gammelPeriode)
            .isIn(avtale.getTilskuddPeriode());
        assertThat(nyPeriode.getStatus()).isEqualTo(TilskuddPeriodeStatus.UBEHANDLET);
        assertThat(nyPeriode.isAktiv()).isTrue();
        assertThat(nyPeriode.getBeløp()).isEqualTo(9999);
        assertThat(nyPeriode.getLøpenummer()).isEqualTo(4);
    }

    @Test
    public void redigerInkluderingstilskudd_utgift_med_godkjent_tilskuddsperiode_annullerer_gammel_og_oppretter_ny_periode() {
        Avtale avtale = godkjentInkluderingstilskuddAvtale();
        AvtaleInnhold forrigeVersjon = avtale.getGjeldendeInnhold();
        Inkluderingstilskuddsutgift utgiftSomRedigeres = forrigeVersjon.getInkluderingstilskuddsutgift().getFirst();
        TilskuddPeriode gammelPeriode = utgiftSomRedigeres.getTilskuddperiode();
        gammelPeriode.setStatus(TilskuddPeriodeStatus.GODKJENT);
        Inkluderingstilskuddsutgift redigertUtgift = new Inkluderingstilskuddsutgift(
            TestData.enInkluderingstilskuddsutgiftDto(8500, InkluderingstilskuddsutgiftType.UTSTYR)
        );

        avtale.somInkluderingstilskudd().rediger(utgiftSomRedigeres.getId(), redigertUtgift, TestData.enNavIdent());

        TilskuddPeriode nyPeriode = redigertUtgift.getTilskuddperiode();

        assertThat(avtale.getGjeldendeInnhold().getVersjon()).isEqualTo(forrigeVersjon.getVersjon() + 1);
        assertThat(forrigeVersjon.getInkluderingstilskuddsutgift()).hasSize(3).contains(utgiftSomRedigeres);
        assertThat(avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift())
            .hasSize(3)
            .contains(redigertUtgift)
            .noneMatch(utgift -> utgift.getTilskuddperiode() == gammelPeriode);
        assertThat(gammelPeriode.getStatus()).isEqualTo(TilskuddPeriodeStatus.ANNULLERT);
        assertThat(nyPeriode.getStatus()).isEqualTo(TilskuddPeriodeStatus.UBEHANDLET);
        assertThat(nyPeriode.isAktiv()).isTrue();
        assertThat(nyPeriode.getBeløp()).isEqualTo(8500);
        assertThat(nyPeriode.getLøpenummer()).isNotEqualTo(gammelPeriode.getLøpenummer());
    }

    @Test
    public void redigerInkluderingstilskudd_utgift_med_avslaatt_tilskuddsperiode_deaktiverer_gammel_og_beholder_lopenummer() {
        Avtale avtale = godkjentInkluderingstilskuddAvtale();
        AvtaleInnhold forrigeVersjon = avtale.getGjeldendeInnhold();
        Inkluderingstilskuddsutgift utgiftSomRedigeres = forrigeVersjon.getInkluderingstilskuddsutgift().getFirst();
        TilskuddPeriode avslattPeriode = utgiftSomRedigeres.getTilskuddperiode();
        avslattPeriode.setStatus(TilskuddPeriodeStatus.AVSLÅTT);
        int gammeltLopenummer = avslattPeriode.getLøpenummer();
        Inkluderingstilskuddsutgift redigertUtgift = new Inkluderingstilskuddsutgift(
            TestData.enInkluderingstilskuddsutgiftDto(5000, InkluderingstilskuddsutgiftType.OPPLÆRING)
        );

        avtale.somInkluderingstilskudd().rediger(utgiftSomRedigeres.getId(), redigertUtgift, TestData.enNavIdent());

        TilskuddPeriode nyPeriode = redigertUtgift.getTilskuddperiode();

        assertThat(avtale.getGjeldendeInnhold().getVersjon()).isEqualTo(forrigeVersjon.getVersjon() + 1);
        assertThat(avslattPeriode.getStatus()).isEqualTo(TilskuddPeriodeStatus.AVSLÅTT);
        assertThat(avslattPeriode.isAktiv()).isFalse();
        assertThat(nyPeriode)
            .isNotSameAs(avslattPeriode)
            .isIn(avtale.getTilskuddPeriode());
        assertThat(nyPeriode.getStatus()).isEqualTo(TilskuddPeriodeStatus.UBEHANDLET);
        assertThat(nyPeriode.isAktiv()).isTrue();
        assertThat(nyPeriode.getBeløp()).isEqualTo(5000);
        assertThat(nyPeriode.getLøpenummer()).isEqualTo(gammeltLopenummer);
    }

    @Test
    public void redigerInkluderingstilskudd_kaster_feil_naar_sum_overskrider_maksbelop() {
        Avtale avtale = godkjentInkluderingstilskuddAvtale();
        Inkluderingstilskuddsutgift utgiftSomRedigeres = avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift().getFirst();
        Inkluderingstilskuddsutgift forHoyUtgift = new Inkluderingstilskuddsutgift(
            TestData.enInkluderingstilskuddsutgiftDto(200_000, InkluderingstilskuddsutgiftType.PROGRAMVARE)
        );

        assertFeilkode(
            Feilkode.INKLUDERINGSTILSKUDD_SUM_FOR_HØY,
            () -> avtale.somInkluderingstilskudd().rediger(utgiftSomRedigeres.getId(), forHoyUtgift, TestData.enNavIdent())
        );
    }

    @Test
    public void redigerInkluderingstilskudd_kaster_feil_for_ukjent_utgift_id() {
        Avtale avtale = godkjentInkluderingstilskuddAvtale();
        AvtaleInnhold forrigeVersjon = avtale.getGjeldendeInnhold();
        Inkluderingstilskuddsutgift redigertUtgift = new Inkluderingstilskuddsutgift(
            TestData.enInkluderingstilskuddsutgiftDto(5000, InkluderingstilskuddsutgiftType.PROGRAMVARE)
        );

        assertFeilkode(
            Feilkode.KAN_IKKE_ENDRE_INKLUDERINGSTILSKUDD_TOM_LISTE,
            () -> avtale.somInkluderingstilskudd().rediger(UUID.randomUUID(), redigertUtgift, TestData.enNavIdent())
        );

        assertThat(avtale.getGjeldendeInnhold()).isSameAs(forrigeVersjon);
    }

    @ParameterizedTest
    @EnumSource(
        value = RefusjonStatus.class,
        names = {"SENDT_KRAV", "GODKJENT_MINUSBELØP", "GODKJENT_NULLBELØP", "UTBETALT", "KORRIGERT", "UTBETALING_FEILET"}
    )
    public void redigerInkluderingstilskudd_kaster_feil_uten_ny_versjon_naar_tilskuddsperiode_har_godkjent_eller_utbetalt_refusjon(
        RefusjonStatus refusjonStatus
    ) {
        Avtale avtale = godkjentInkluderingstilskuddAvtale();
        AvtaleInnhold forrigeVersjon = avtale.getGjeldendeInnhold();
        int versjonFør = forrigeVersjon.getVersjon();
        Inkluderingstilskuddsutgift utgiftSomRedigeres = forrigeVersjon.getInkluderingstilskuddsutgift().getFirst();
        TilskuddPeriode periode = utgiftSomRedigeres.getTilskuddperiode();
        periode.setStatus(TilskuddPeriodeStatus.GODKJENT);
        periode.setRefusjonStatus(refusjonStatus);
        Inkluderingstilskuddsutgift redigertUtgift = new Inkluderingstilskuddsutgift(
            TestData.enInkluderingstilskuddsutgiftDto(5000, InkluderingstilskuddsutgiftType.PROGRAMVARE)
        );

        assertFeilkode(
            Feilkode.INKLUDERINGSTILSKUDD_KAN_IKKE_REDIGERE_UTGIFT,
            () -> avtale.somInkluderingstilskudd().rediger(utgiftSomRedigeres.getId(), redigertUtgift, TestData.enNavIdent())
        );

        assertThat(avtale.getGjeldendeInnhold()).isSameAs(forrigeVersjon);
        assertThat(avtale.getGjeldendeInnhold().getVersjon()).isEqualTo(versjonFør);
        assertThat(avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift()).contains(utgiftSomRedigeres);
        assertThat(periode.getStatus()).isEqualTo(TilskuddPeriodeStatus.GODKJENT);
    }

    @Test
    public void veileder_endreInkluderingstilskudd_uten_id_legger_til_ny_utgift() {
        Avtale avtale = godkjentInkluderingstilskuddAvtale();
        Veileder veileder = TestData.enVeileder(avtale);
        InkluderingstilskuddsutgiftDTO nyUtgiftDto = TestData.enInkluderingstilskuddsutgiftDto(
            5000,
            InkluderingstilskuddsutgiftType.PROGRAMVARE
        );

        veileder.endreInkluderingstilskudd(nyUtgiftDto, avtale);

        assertThat(avtale.getGjeldendeInnhold().getInnholdType()).isEqualTo(AvtaleInnholdType.LEGG_TIL_INKLUDERINGSTILSKUDD);
        assertThat(avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift()).hasSize(4);
    }

    @Test
    public void endreInkluderingstilskudd_beholder_tidspunktLagtTil_for_eksisterende_utgifter() {
        Avtale avtale = godkjentInkluderingstilskuddAvtale();
        Veileder veileder = TestData.enVeileder(avtale);
        List<Inkluderingstilskuddsutgift> eksisterendeUtgifter = avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift();
        List<Instant> opprinneligeTidspunkt = eksisterendeUtgifter.stream().map(Inkluderingstilskuddsutgift::getTidspunktLagtTil).toList();
        List<List<Object>> opprinneligeBeløpOgTyper = eksisterendeUtgifter.stream()
            .map(utgift -> List.<Object>of(utgift.getBeløp(), utgift.getType()))
            .toList();

        InkluderingstilskuddsutgiftDTO nyUtgiftDto = TestData.enInkluderingstilskuddsutgiftDto(
            1000,
            InkluderingstilskuddsutgiftType.TILTAKSPLASS
        );
        Now.fixedDate(LocalDate.of(2027, 1, 2));
        Instant nyttTidspunkt = Now.instant();
        veileder.endreInkluderingstilskudd(nyUtgiftDto, avtale);

        List<Inkluderingstilskuddsutgift> utgifterEtterEndring = avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift();
        assertThat(utgifterEtterEndring).hasSize(4);
        assertThat(utgifterEtterEndring.subList(0, 3))
            .extracting(utgift -> List.<Object>of(utgift.getBeløp(), utgift.getType()))
            .containsExactlyElementsOf(opprinneligeBeløpOgTyper);
        assertThat(utgifterEtterEndring.subList(0, 3))
            .extracting(Inkluderingstilskuddsutgift::getTidspunktLagtTil)
            .containsExactlyElementsOf(opprinneligeTidspunkt);
        assertThat(utgifterEtterEndring.get(3).getTidspunktLagtTil()).isEqualTo(nyttTidspunkt);
    }

    @Test
    public void veileder_endreInkluderingstilskudd_med_eksisterende_id_redigerer_utgift() {
        Avtale avtale = godkjentInkluderingstilskuddAvtale();
        Veileder veileder = TestData.enVeileder(avtale);
        Inkluderingstilskuddsutgift eksisterende = avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift().getFirst();
        InkluderingstilskuddsutgiftDTO baseDto = TestData.enInkluderingstilskuddsutgiftDto(
            7777,
            InkluderingstilskuddsutgiftType.UTSTYR
        );
        InkluderingstilskuddsutgiftDTO redigertDto = new InkluderingstilskuddsutgiftDTO(
            eksisterende.getId(),
            baseDto.navn(),
            baseDto.beløp(),
            baseDto.beskrivelse(),
            baseDto.type(),
            baseDto.startdato(),
            baseDto.sluttdato()
        );

        veileder.endreInkluderingstilskudd(redigertDto, avtale);

        assertThat(avtale.getGjeldendeInnhold().getInnholdType()).isEqualTo(AvtaleInnholdType.REDIGER_INKLUDERINGSTILSKUDD);
        assertThat(avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift())
            .hasSize(3)
            .anySatisfy(utgift -> {
                assertThat(utgift.getBeløp()).isEqualTo(7777);
                assertThat(utgift.getTilskuddperiode().getBeløp()).isEqualTo(7777);
            });
    }

    @Test
    public void veileder_endreInkluderingstilskudd_med_ukjent_id_kaster_feil() {
        Avtale avtale = godkjentInkluderingstilskuddAvtale();
        Veileder veileder = TestData.enVeileder(avtale);
        InkluderingstilskuddsutgiftDTO baseDto = TestData.enInkluderingstilskuddsutgiftDto(
            5000,
            InkluderingstilskuddsutgiftType.PROGRAMVARE
        );
        InkluderingstilskuddsutgiftDTO ukjentIdDto = new InkluderingstilskuddsutgiftDTO(
            UUID.randomUUID(),
            baseDto.navn(),
            baseDto.beløp(),
            baseDto.beskrivelse(),
            baseDto.type(),
            baseDto.startdato(),
            baseDto.sluttdato()
        );

        assertFeilkode(
            Feilkode.INKLUDERINGSTILSKUDD_KAN_IKKE_REDIGERE_UTGIFT,
            () -> veileder.endreInkluderingstilskudd(ukjentIdDto, avtale)
        );
    }

    @Test
    public void somInkluderingstilskudd_kaster_feil_for_feil_tiltakstype() {
        Avtale avtale = TestData.enArbeidstreningAvtale();

        assertFeilkode(Feilkode.KAN_IKKE_ENDRE_FEIL_TILTAKSTYPE, avtale::somInkluderingstilskudd);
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
