package no.nav.tag.tiltaksgjennomforing.avtale;

import no.nav.tag.tiltaksgjennomforing.Miljø;
import no.nav.tag.tiltaksgjennomforing.SyntetiskFnr;
import no.nav.tag.tiltaksgjennomforing.avtale.transportlag.AvtaleDTO;
import no.nav.tag.tiltaksgjennomforing.enhet.Norg2Client;
import no.nav.tag.tiltaksgjennomforing.enhet.Norg2GeoResponse;
import no.nav.tag.tiltaksgjennomforing.enhet.Oppfølgingsstatus;
import no.nav.tag.tiltaksgjennomforing.enhet.veilarb.VeilarbService;
import no.nav.tag.tiltaksgjennomforing.exceptions.Feilkode;
import no.nav.tag.tiltaksgjennomforing.exceptions.KanIkkeOppheveException;
import no.nav.tag.tiltaksgjennomforing.exceptions.RessursFinnesIkkeException;
import no.nav.tag.tiltaksgjennomforing.exceptions.VarighetDatoErTilbakeITidException;
import no.nav.tag.tiltaksgjennomforing.orgenhet.EregService;
import no.nav.tag.tiltaksgjennomforing.orgenhet.Organisasjon;
import no.nav.tag.tiltaksgjennomforing.persondata.PersondataService;
import no.nav.tag.tiltaksgjennomforing.utils.Now;
import no.nav.team_tiltak.felles.persondata.pdl.domene.Diskresjonskode;
import no.nav.team_tiltak.felles.persondata.pdl.domene.Navn;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static java.util.Collections.emptyList;
import static no.nav.tag.tiltaksgjennomforing.AssertFeilkode.assertFeilkode;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SyntetiskFnr
@ActiveProfiles(Miljø.TEST)
@SpringBootTest
public class ArbeidsgiverTest {

    @MockitoBean
    private AvtaleRepository avtaleRepository;

    private final Pageable pageable = PageRequest.of(0, 100);

    @Test
    public void opphevGodkjenninger__kan_oppheve_ved_deltakergodkjenning() {
        Avtale avtale = TestData.enAvtaleMedAltUtfylt();
        avtale.getGjeldendeInnhold().setGodkjentAvDeltaker(Now.instant());
        Arbeidsgiver arbeidsgiver = TestData.enArbeidsgiver(avtale);
        arbeidsgiver.opphevGodkjenninger(avtale);
        assertThat(avtale.erGodkjentAvDeltaker()).isFalse();
    }

    @Test
    public void opphevGodkjenninger__kan_ikke_oppheve_veiledergodkjenning() {
        Avtale avtale = TestData.enAvtaleMedAltUtfylt();
        avtale.getGjeldendeInnhold().setGodkjentAvVeileder(Now.instant());
        Arbeidsgiver arbeidsgiver = TestData.enArbeidsgiver(avtale);
        assertThatThrownBy(() -> arbeidsgiver.opphevGodkjenninger(avtale)).isInstanceOf(KanIkkeOppheveException.class);
    }

    @Test
    public void oprettAvtale__setter_startverdier_på_avtale() {
        OpprettAvtale opprettAvtale = new OpprettAvtale(
            TestData.etFodselsnummer(),
            TestData.etBedriftNr(),
            Tiltakstype.ARBEIDSTRENING
        );

        PersondataService persondataService = mock(PersondataService.class);
        Norg2Client norg2Client = mock(Norg2Client.class);
        EregService eregService = mock(EregService.class);
        VeilarbService veilarboppfolgingService = mock(VeilarbService.class);

        Norg2GeoResponse navEnhet = new Norg2GeoResponse("Nav Grorud", "0411");
        when(norg2Client.hentGeografiskEnhet(any())).thenReturn(navEnhet);
        when(persondataService.hentNavn(any())).thenReturn(new Navn("Donald", "", "Duck"));
        when(persondataService.hentGeografiskTilknytning(any())).thenReturn(Optional.of("0904"));
        when(persondataService.hentDiskresjonskode(any(Fnr.class))).thenReturn(Diskresjonskode.UGRADERT);
        when(eregService.hentVirksomhet(any())).thenReturn(new Organisasjon(TestData.etBedriftNr(), "Arbeidsplass AS"));
        when(veilarboppfolgingService.hentOppfolging(any(Avtale.class))).thenReturn(new Oppfølgingsstatus(
            "0411",
            "Nav Oslo",
            null
        ));

        Map<BedriftNr, Collection<Tiltakstype>> tilgangerMap = Map.of(TestData.etBedriftNr(), Set.of(Tiltakstype.ARBEIDSTRENING));
        Arbeidsgiver arbeidsgiver = new Arbeidsgiver(
            TestData.etFodselsnummer(),
            TestData.enAltinnTilgangerDto(tilgangerMap),
            List.of(),
            persondataService,
            norg2Client,
            eregService,
            veilarboppfolgingService
        );

        Avtale avtale = arbeidsgiver.opprettAvtale(opprettAvtale);
        assertThat(avtale.getOpphav()).isEqualTo(Avtaleopphav.ARBEIDSGIVER);
        assertThat(avtale.getGjeldendeInnhold().getDeltakerFornavn()).isNotNull();
        assertThat(avtale.getGjeldendeInnhold().getDeltakerEtternavn()).isNotNull();
        assertThat(avtale.getEnhetGeografisk()).isEqualTo(navEnhet.getEnhetNr());
    }

    @Test
    public void endreAvtale_validererFraDato() {
        Avtale avtale = TestData.enArbeidstreningAvtaleOpprettetAvArbeidsgiverOgErUfordelt();
        Arbeidsgiver arbeidsgiver = new Arbeidsgiver(
            null,
            TestData.enAltinnTilgangerDto(Map.of()),
            null,
            null,
            null,
            null,
            null
        );
        assertThatThrownBy(
            () -> arbeidsgiver.avvisDatoerTilbakeITid(avtale, Now.localDate().minusDays(1), null)
        ).isInstanceOf(VarighetDatoErTilbakeITidException.class);
    }

    @Test
    public void endreAvtale_validererTilDato() {
        Avtale avtale = TestData.enArbeidstreningAvtaleOpprettetAvArbeidsgiverOgErUfordelt();
        Arbeidsgiver arbeidsgiver = new Arbeidsgiver(
            null,
            TestData.enAltinnTilgangerDto(Map.of()),
            null,
            null,
            null,
            null,
            null
        );
        assertThatThrownBy(
            () -> arbeidsgiver.avvisDatoerTilbakeITid(avtale, Now.localDate(), Now.localDate().minusDays(1))
        ).isInstanceOf(VarighetDatoErTilbakeITidException.class);
    }

    @Test
    public void opprettAvtale__feilmelding_ved_diskresjonskode_og_ikke_adressesperre_tilgang() {
        PersondataService persondataService = mock(PersondataService.class);
        when(persondataService.hentDiskresjonskode(any(Fnr.class))).thenReturn(Diskresjonskode.STRENGT_FORTROLIG);

        Map<BedriftNr, Collection<Tiltakstype>> tilgangerMap = Map.of(TestData.etBedriftNr(), Set.of(Tiltakstype.ARBEIDSTRENING));
        Arbeidsgiver arbeidsgiver = new Arbeidsgiver(
            null,
            TestData.enAltinnTilgangerDto(tilgangerMap),
            List.of(),
            persondataService,
            null,
            null,
            null
        );
        OpprettAvtale opprettAvtale = new OpprettAvtale(
            new Fnr("12345678910"),
            TestData.etBedriftNr(),
            Tiltakstype.ARBEIDSTRENING
        );
        assertFeilkode(
            Feilkode.IKKE_TILGANG_TIL_DELTAKER_ARBEIDSGIVER,
            () -> arbeidsgiver.opprettAvtale(opprettAvtale)
        );
    }

    @Test
    public void opprettAvtale__ingen_feilmelding_ved_diskresjonskode_og_ikke_adressesperre_tilgang() {
        // PDL Adressesperre og navn
        PersondataService persondataService = mock(PersondataService.class);
        when(persondataService.hentDiskresjonskode(any(Fnr.class))).thenReturn(Diskresjonskode.STRENGT_FORTROLIG);
        when(persondataService.hentNavn(any())).thenReturn(new Navn("Donald", "", "Duck"));

        Norg2Client norg2Client = mock(Norg2Client.class);

        EregService eregService = mock(EregService.class);
        when(eregService.hentVirksomhet(any())).thenReturn(new Organisasjon(TestData.etBedriftNr(), "Arbeidsplass AS"));

        VeilarbService veilarbService = mock(VeilarbService.class);
        when(veilarbService.hentOppfolging(any(Avtale.class))).thenReturn(new Oppfølgingsstatus(
            "0411",
            "Nav Oslo",
            null
        ));

        List<BedriftNr> adressesperreTilganger = List.of(TestData.etBedriftNr());
        Map<BedriftNr, Collection<Tiltakstype>> tilgangerMap = Map.of(TestData.etBedriftNr(), Set.of(Tiltakstype.ARBEIDSTRENING));
        Arbeidsgiver arbeidsgiver = new Arbeidsgiver(
            null,
            TestData.enAltinnTilgangerDto(tilgangerMap),
            adressesperreTilganger,
            persondataService,
            norg2Client,
            eregService,
            veilarbService
        );
        OpprettAvtale opprettAvtale = new OpprettAvtale(
            TestData.etFodselsnummer(),
            TestData.etBedriftNr(),
            Tiltakstype.ARBEIDSTRENING
        );
        arbeidsgiver.opprettAvtale(opprettAvtale);
    }

    @Test
    public void hentAvtale__feilmelding_uten_adressesperre_tilgang() {
        // Repository mock
        AvtaleRepository avtaleRepository = mock(AvtaleRepository.class);
        Avtale avtale = TestData.enAvtaleMedAltUtfylt();
        avtale.setBedriftNr(TestData.etBedriftNr());
        when(avtaleRepository.findById(avtale.getId())).thenReturn(Optional.of(avtale));

        // PDL Adressesperre og navn mock
        PersondataService persondataService = mock(PersondataService.class);
        when(persondataService.hentDiskresjonskode(any(Fnr.class))).thenReturn(Diskresjonskode.STRENGT_FORTROLIG);
        when(persondataService.hentDiskresjonskoder(any())).thenReturn(Map.of(
            avtale.getDeltakerFnr(),
            Diskresjonskode.STRENGT_FORTROLIG
        ));

        Map<BedriftNr, Collection<Tiltakstype>> tilgangerMap = Map.of(TestData.etBedriftNr(), Set.of(Tiltakstype.ARBEIDSTRENING));
        Arbeidsgiver arbeidsgiver = new Arbeidsgiver(
            null,
            TestData.enAltinnTilgangerDto(tilgangerMap),
            emptyList(),
            persondataService,
            null,
            null,
            null
        );
        assertFeilkode(
            Feilkode.IKKE_TILGANG_TIL_AVTALE,
            () -> arbeidsgiver.hentAvtale(avtaleRepository, avtale.getId())
        );
    }

    @Test
    public void hentAvtale__ikke_feilmelding_med_adressesperre_tilgang() {
        // PDL Adressesperre og navn mock
        PersondataService persondataService = mock(PersondataService.class);
        when(persondataService.hentDiskresjonskode(any(Fnr.class))).thenReturn(Diskresjonskode.STRENGT_FORTROLIG);
        // Repository mock
        AvtaleRepository avtaleRepository = mock(AvtaleRepository.class);
        Avtale avtale = TestData.enAvtaleMedAltUtfylt();
        avtale.setBedriftNr(TestData.etBedriftNr());
        when(avtaleRepository.findById(avtale.getId())).thenReturn(Optional.of(avtale));


        List<BedriftNr> adressesperreTilganger = List.of(TestData.etBedriftNr());
        Map<BedriftNr, Collection<Tiltakstype>> tilgangerMap = Map.of(TestData.etBedriftNr(), Set.of(Tiltakstype.ARBEIDSTRENING));
        Arbeidsgiver arbeidsgiver = new Arbeidsgiver(
            null,
            TestData.enAltinnTilgangerDto(tilgangerMap),
            adressesperreTilganger,
            persondataService,
            null,
            null,
            null
        );
        arbeidsgiver.hentAvtale(avtaleRepository, avtale.getId());
    }

    @Test
    public void hentAlleAvtalerMedMuligTilgang__får_ikke_adressesperre_avtaler() {
        // Repository mock
        AvtaleRepository avtaleRepository = mock(AvtaleRepository.class);
        Avtale avtale = TestData.enAvtaleMedAltUtfylt();
        avtale.setBedriftNr(TestData.etBedriftNr());

        when(avtaleRepository.findAllByBedriftNr(any(), any())).thenReturn(new PageImpl<>(List.of(avtale)));

        // PDL Adressesperre og navn mock
        PersondataService persondataService = mock(PersondataService.class);
        when(persondataService.hentDiskresjonskoder(any())).thenReturn(Map.of(
            avtale.getDeltakerFnr(),
            Diskresjonskode.STRENGT_FORTROLIG
        ));


        List<BedriftNr> adressesperreTilganger = List.of(TestData.etBedriftNr());
        Map<BedriftNr, Collection<Tiltakstype>> tilgangerMap = Map.of(TestData.etBedriftNr(), Set.of(Tiltakstype.ARBEIDSTRENING));
        Arbeidsgiver arbeidsgiverUtenAdressesperreTilgang = new Arbeidsgiver(
            null,
            TestData.enAltinnTilgangerDto(tilgangerMap),
            emptyList(),
            persondataService,
            null,
            null,
            null
        );
        Arbeidsgiver arbeidsgiverMedAdressesperreTilgang = new Arbeidsgiver(
            null,
            TestData.enAltinnTilgangerDto(tilgangerMap),
            adressesperreTilganger,
            persondataService,
            null,
            null,
            null
        );
        Page<BegrensetAvtale> begrensetAvtales = arbeidsgiverUtenAdressesperreTilgang.hentBegrensedeAvtalerMedLesetilgang(
            avtaleRepository,
            new AvtaleQueryParameter(),
            PageRequest.of(0, 100)
        );
        Page<BegrensetAvtale> begrensetAvtales2 = arbeidsgiverMedAdressesperreTilgang.hentBegrensedeAvtalerMedLesetilgang(
            avtaleRepository,
            new AvtaleQueryParameter(),
            PageRequest.of(0, 100)
        );
        assertThat(begrensetAvtales.getContent().size()).isEqualTo(0);
        assertThat(begrensetAvtales2.getContent().size()).isEqualTo(1);
    }

    @Test
    void oversikten_sjekker_adressesperre_nar_retten_mangler_i_minst_en_virksomhet() {
        Avtale avtaleMedRett = TestData.enAvtaleMedAltUtfylt();
        Avtale avtaleUtenRett = TestData.enAvtaleMedAltUtfylt();
        avtaleUtenRett.setBedriftNr(BedriftNr.av("999999998"));
        avtaleUtenRett.setDeltakerFnr(new Fnr("00000000000"));

        Map<BedriftNr, Collection<Tiltakstype>> tiltakstilganger = Map.of(
            avtaleMedRett.getBedriftNr(), Set.of(avtaleMedRett.getTiltakstype()),
            avtaleUtenRett.getBedriftNr(), Set.of(avtaleUtenRett.getTiltakstype())
        );
        when(avtaleRepository.findAllByBedriftNr(tiltakstilganger.keySet(), pageable))
            .thenReturn(new PageImpl<>(List.of(avtaleMedRett, avtaleUtenRett)));

        PersondataService persondataService = mock(PersondataService.class);
        when(persondataService.hentDiskresjonskoder(any()))
            .thenReturn(Map.of(avtaleUtenRett.getDeltakerFnr(), Diskresjonskode.UGRADERT));
        Arbeidsgiver arbeidsgiver = new Arbeidsgiver(
            TestData.etFodselsnummer(),
            TestData.enAltinnTilgangerDto(tiltakstilganger),
            List.of(avtaleMedRett.getBedriftNr()),
            persondataService,
            null,
            null,
            null
        );

        Page<BegrensetAvtale> oversikt = arbeidsgiver.hentBegrensedeAvtalerMedLesetilgang(
            avtaleRepository, new AvtaleQueryParameter(), pageable
        );

        verify(persondataService).hentDiskresjonskoder(argThat(fnrSet -> fnrSet.contains(avtaleUtenRett.getDeltakerFnr())));
        assertThat(oversikt.getContent()).hasSize(2);
    }

    @Test
    public void arbeidsgiver_skal_ikke_se_mentoravtaler_opprettet_av_arena_som_ikke_er_fylt_ut() {
        Avtale altFyltUtUtenomFamilieTilknytning = TestData.enMentorArenaAvtaleMedAltUtfylt();

        Avtale ingentingFyltUt = Avtale.opprett(
            new OpprettMentorAvtale(
                new Fnr("00000000000"),
                altFyltUtUtenomFamilieTilknytning.getMentorFnr(),
                TestData.etBedriftNr(),
                Tiltakstype.MENTOR,
                Avtalerolle.VEILEDER
            ), Avtaleopphav.ARENA, TestData.enNavIdent()
        );

        altFyltUtUtenomFamilieTilknytning.getGjeldendeInnhold().setHarFamilietilknytning(null);
        altFyltUtUtenomFamilieTilknytning.getGjeldendeInnhold().setFamilietilknytningForklaring(null);
        AvtaleQueryParameter avtalePredicate = new AvtaleQueryParameter();

        // Enkeltoppslag
        when(avtaleRepository.findById(eq(ingentingFyltUt.getId())))
            .thenReturn(Optional.of(ingentingFyltUt));
        when(avtaleRepository.findById(eq(altFyltUtUtenomFamilieTilknytning.getId())))
            .thenReturn(Optional.of(altFyltUtUtenomFamilieTilknytning));
        PersondataService persondataService = mock(PersondataService.class);
        when(persondataService.hentDiskresjonskode(any(Fnr.class))).thenReturn(Diskresjonskode.UGRADERT);

        Map<BedriftNr, Collection<Tiltakstype>> tilgangerMap = Map.of(
            TestData.etBedriftNr(),
            Set.of(Tiltakstype.MENTOR),
            new BedriftNr("999999999"),
            Set.of(Tiltakstype.MENTOR)
        );
        Arbeidsgiver arbeidsgiver = new Arbeidsgiver(
            null,
            TestData.enAltinnTilgangerDto(tilgangerMap),
            List.of(),
            persondataService,
            null,
            null,
            null
        );

        assertThrows(
            RessursFinnesIkkeException.class,
            () -> arbeidsgiver.hentAvtale(avtaleRepository, ingentingFyltUt.getId())
        );
        assertEquals(
            new AvtaleDTO(altFyltUtUtenomFamilieTilknytning),
            arbeidsgiver.hentAvtale(avtaleRepository, altFyltUtUtenomFamilieTilknytning.getId())
        );

        // Listeoppslag
        when(avtaleRepository.findAllByBedriftNr(any(), eq(pageable))).thenReturn(new PageImpl<>(List.of(
            ingentingFyltUt,
            altFyltUtUtenomFamilieTilknytning
        )));
        List<BegrensetAvtale> avtalerMinimal = arbeidsgiver
            .hentBegrensedeAvtalerMedLesetilgang(avtaleRepository, avtalePredicate, pageable)
            .getContent();

        assertThat(avtalerMinimal).hasSize(1);
        assertThat(avtalerMinimal.getFirst().id()).isEqualTo(altFyltUtUtenomFamilieTilknytning.getId());

        // Når arbeidsgiver huker av for familietilknytning så skal arbeidsgiver fortsatt kunne se avtalen
        altFyltUtUtenomFamilieTilknytning.getGjeldendeInnhold().setHarFamilietilknytning(true);
        altFyltUtUtenomFamilieTilknytning.getGjeldendeInnhold().setFamilietilknytningForklaring(null);

        assertEquals(
            new AvtaleDTO(altFyltUtUtenomFamilieTilknytning),
            arbeidsgiver.hentAvtale(avtaleRepository, altFyltUtUtenomFamilieTilknytning.getId())
        );

        // Når alt er fylt inn skal arbeidsgiver fortsatt kunne se avtalen
        altFyltUtUtenomFamilieTilknytning.getGjeldendeInnhold().setHarFamilietilknytning(true);
        altFyltUtUtenomFamilieTilknytning.getGjeldendeInnhold().setFamilietilknytningForklaring("Noe forklaring");

        assertEquals(
            new AvtaleDTO(altFyltUtUtenomFamilieTilknytning),
            arbeidsgiver.hentAvtale(avtaleRepository, altFyltUtUtenomFamilieTilknytning.getId())
        );
    }

}
