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
    public void endreInkluderingstilskudd_verifisere_endring_etter_godkjenning() {
        Avtale avtale = TestData.enInkluderingstilskuddAvtale();
        avtale.godkjennForArbeidsgiver(TestData.enArbeidsgiver().getIdentifikator());
        avtale.godkjennForVeilederOgDeltaker(TestData.enNavIdent(), TestData.enGodkjentPaVegneGrunn());
        // Testen lagrer ikke til database, så id må settes manuelt på eksisterende utgifter
        avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift().forEach(utgift -> utgift.setId(UUID.randomUUID()));
        List<InkluderingstilskuddsutgiftDTO> eksisterendeUtgifter = InkluderingstilskuddsutgiftDTO.map(avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift());

        EndreInkluderingstilskuddDTO endreInkluderingstilskudd = TestData.endringMedNyeInkluderingstilskudd(eksisterendeUtgifter);
        avtale.endreInkluderingstilskudd(endreInkluderingstilskudd, TestData.enNavIdent());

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
    public void endreInkluderingstilskudd_avvises_for_avtale_godkjent_før_ny_inkluderingstilskudd() {
        when(featureToggleService.isEnabled(FeatureToggle.NY_INKLUDERINGSTILSKUDD)).thenReturn(false);
        Avtale avtale = TestData.enInkluderingstilskuddAvtale();
        avtale.godkjennForArbeidsgiver(TestData.enArbeidsgiver().getIdentifikator());
        avtale.godkjennForVeilederOgDeltaker(TestData.enNavIdent(), TestData.enGodkjentPaVegneGrunn());
        avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift().forEach(utgift -> utgift.setId(UUID.randomUUID()));
        List<InkluderingstilskuddsutgiftDTO> eksisterendeUtgifter = InkluderingstilskuddsutgiftDTO.map(avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift());

        when(featureToggleService.isEnabled(FeatureToggle.NY_INKLUDERINGSTILSKUDD)).thenReturn(true);
        EndreInkluderingstilskuddDTO endreInkluderingstilskudd = TestData.endringMedNyeInkluderingstilskudd(eksisterendeUtgifter);

        assertFeilkode(
            Feilkode.KAN_IKKE_ENDRE_INKLUDERINGSTILSKUDD_MANGLER_DATA,
            () -> avtale.endreInkluderingstilskudd(endreInkluderingstilskudd, TestData.enNavIdent())
        );
    }

    @Test
    public void endreInkluderingstilskudd_fjerner_ikke_utgift_uten_tilskuddsperiode() {
        Avtale avtale = godkjentInkluderingstilskuddAvtale();
        List<Inkluderingstilskuddsutgift> utgifter = avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift();
        Inkluderingstilskuddsutgift utgiftUtenPeriode = utgifter.getFirst();
        utgiftUtenPeriode.setTilskuddperiode(null);

        EndreInkluderingstilskuddDTO endreDto = new EndreInkluderingstilskuddDTO();
        endreDto.setInkluderingstilskuddsutgift(
            InkluderingstilskuddsutgiftDTO.map(utgifter.subList(1, utgifter.size()))
        );

        avtale.endreInkluderingstilskudd(endreDto, TestData.enNavIdent());

        assertThat(avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift())
            .hasSize(3)
            .anySatisfy(utgift -> {
                assertThat(utgift.getType()).isEqualTo(utgiftUtenPeriode.getType());
                assertThat(utgift.getBeløp()).isEqualTo(utgiftUtenPeriode.getBeløp());
                assertThat(utgift.getTilskuddperiode()).isNull();
            });
    }

    @Test
    public void endreInkluderingstilskudd_nye_utgifter_faar_tilskuddsperioder() {
        Avtale avtale = godkjentInkluderingstilskuddAvtale();
        List<InkluderingstilskuddsutgiftDTO> eksisterendeUtgifter = InkluderingstilskuddsutgiftDTO.map(
            avtale.getGjeldendeInnhold().getInkluderingstilskuddsutgift()
        );
        InkluderingstilskuddsutgiftDTO nyUtgiftDto = TestData.enInkluderingstilskuddsutgiftDto(
            4200,
            InkluderingstilskuddsutgiftType.TILRETTELEGGINGSBEHOV
        );

        EndreInkluderingstilskuddDTO endreDto = new EndreInkluderingstilskuddDTO();
        endreDto.getInkluderingstilskuddsutgift().addAll(eksisterendeUtgifter);
        endreDto.getInkluderingstilskuddsutgift().add(nyUtgiftDto);

        avtale.endreInkluderingstilskudd(endreDto, TestData.enNavIdent());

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
    public void endreInkluderingstilskudd_fjerning_av_utgift_med_godkjent_tilskuddsperiode_annullerer_periode_og_beholder_i_forrige_versjon() {
        Avtale avtale = godkjentInkluderingstilskuddAvtale();
        AvtaleInnhold forrigeVersjon = avtale.getGjeldendeInnhold();
        List<Inkluderingstilskuddsutgift> utgifter = forrigeVersjon.getInkluderingstilskuddsutgift();
        Inkluderingstilskuddsutgift utgiftSomFjernes = utgifter.getFirst();
        TilskuddPeriode godkjentPeriode = utgiftSomFjernes.getTilskuddperiode();
        godkjentPeriode.setStatus(TilskuddPeriodeStatus.GODKJENT);

        EndreInkluderingstilskuddDTO endreDto = new EndreInkluderingstilskuddDTO();
        endreDto.setInkluderingstilskuddsutgift(
            InkluderingstilskuddsutgiftDTO.map(utgifter.subList(1, utgifter.size()))
        );

        avtale.endreInkluderingstilskudd(endreDto, TestData.enNavIdent());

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
    public void endreInkluderingstilskudd_fjerning_av_utgift_med_ubehandlet_tilskuddsperiode_annullerer_periode_og_beholder_i_forrige_versjon() {
        Avtale avtale = godkjentInkluderingstilskuddAvtale();
        AvtaleInnhold forrigeVersjon = avtale.getGjeldendeInnhold();
        List<Inkluderingstilskuddsutgift> utgifter = forrigeVersjon.getInkluderingstilskuddsutgift();
        Inkluderingstilskuddsutgift utgiftSomFjernes = utgifter.getFirst();
        TilskuddPeriode ubehandletPeriode = utgiftSomFjernes.getTilskuddperiode();
        assertThat(ubehandletPeriode.getStatus()).isEqualTo(TilskuddPeriodeStatus.UBEHANDLET);

        EndreInkluderingstilskuddDTO endreDto = new EndreInkluderingstilskuddDTO();
        endreDto.setInkluderingstilskuddsutgift(
            InkluderingstilskuddsutgiftDTO.map(utgifter.subList(1, utgifter.size()))
        );

        avtale.endreInkluderingstilskudd(endreDto, TestData.enNavIdent());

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
        assertThat(ubehandletPeriode.getStatus()).isEqualTo(TilskuddPeriodeStatus.ANNULLERT);
        assertThat(avtale.getGjeldendeTilskuddsperiode()).isNotEqualTo(ubehandletPeriode);
    }

    @Test
    public void endreInkluderingstilskudd_fjerner_utgift_med_avslaatt_tilskuddsperiode_i_ny_versjon() {
        Avtale avtale = godkjentInkluderingstilskuddAvtale();
        AvtaleInnhold forrigeVersjon = avtale.getGjeldendeInnhold();
        List<Inkluderingstilskuddsutgift> utgifter = forrigeVersjon.getInkluderingstilskuddsutgift();
        Inkluderingstilskuddsutgift avslattUtgift = utgifter.getFirst();
        TilskuddPeriode avslattPeriode = avslattUtgift.getTilskuddperiode();
        avslattPeriode.setStatus(TilskuddPeriodeStatus.AVSLÅTT);

        EndreInkluderingstilskuddDTO endreDto = new EndreInkluderingstilskuddDTO();
        endreDto.setInkluderingstilskuddsutgift(
            InkluderingstilskuddsutgiftDTO.map(utgifter)
        );

        avtale.endreInkluderingstilskudd(endreDto, TestData.enNavIdent());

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

    @ParameterizedTest
    @EnumSource(
        value = RefusjonStatus.class,
        names = {"SENDT_KRAV", "GODKJENT_MINUSBELØP", "GODKJENT_NULLBELØP", "UTBETALT", "KORRIGERT", "UTBETALING_FEILET"}
    )
    public void endreInkluderingstilskudd_kaster_feil_uten_ny_versjon_naar_tilskuddsperiode_har_godkjent_eller_utbetalt_refusjon(
        RefusjonStatus refusjonStatus
    ) {
        Avtale avtale = godkjentInkluderingstilskuddAvtale();
        AvtaleInnhold forrigeVersjon = avtale.getGjeldendeInnhold();
        int versjonFør = forrigeVersjon.getVersjon();
        List<Inkluderingstilskuddsutgift> utgifter = forrigeVersjon.getInkluderingstilskuddsutgift();
        Inkluderingstilskuddsutgift utgiftSomFjernes = utgifter.getFirst();
        TilskuddPeriode periode = utgiftSomFjernes.getTilskuddperiode();
        periode.setStatus(TilskuddPeriodeStatus.GODKJENT);
        periode.setRefusjonStatus(refusjonStatus);

        EndreInkluderingstilskuddDTO endreDto = new EndreInkluderingstilskuddDTO();
        endreDto.setInkluderingstilskuddsutgift(
            InkluderingstilskuddsutgiftDTO.map(utgifter.subList(1, utgifter.size()))
        );

        assertFeilkode(
            Feilkode.INKLUDERINGSTILSKUDD_KAN_IKKE_SLETTE_UTGIFT,
            () -> avtale.endreInkluderingstilskudd(endreDto, TestData.enNavIdent())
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
