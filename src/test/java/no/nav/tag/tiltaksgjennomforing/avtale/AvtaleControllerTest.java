package no.nav.tag.tiltaksgjennomforing.avtale;

import no.nav.tag.tiltaksgjennomforing.Miljø;
import no.nav.tag.tiltaksgjennomforing.SyntetiskFnr;
import no.nav.tag.tiltaksgjennomforing.autorisasjon.Avslagskode;
import no.nav.tag.tiltaksgjennomforing.autorisasjon.InnloggingService;
import no.nav.tag.tiltaksgjennomforing.autorisasjon.Tilgang;
import no.nav.tag.tiltaksgjennomforing.autorisasjon.abac.TilgangskontrollService;
import no.nav.tag.tiltaksgjennomforing.autorisasjon.altinntilgangsstyring.AltinnTilgangerDto;
import no.nav.tag.tiltaksgjennomforing.avtale.transportlag.AvtaleDTO;
import no.nav.tag.tiltaksgjennomforing.brev.PostutsendelseService;
import no.nav.tag.tiltaksgjennomforing.enhet.Innsatsgruppe;
import no.nav.tag.tiltaksgjennomforing.enhet.Norg2Client;
import no.nav.tag.tiltaksgjennomforing.enhet.Norg2GeoResponse;
import no.nav.tag.tiltaksgjennomforing.enhet.Oppfølgingsstatus;
import no.nav.tag.tiltaksgjennomforing.enhet.veilarb.VeilarbService;
import no.nav.tag.tiltaksgjennomforing.exceptions.Feilkode;
import no.nav.tag.tiltaksgjennomforing.exceptions.FeilkodeException;
import no.nav.tag.tiltaksgjennomforing.exceptions.IkkeTilgangTilAvtaleException;
import no.nav.tag.tiltaksgjennomforing.exceptions.IkkeTilgangTilDeltakerException;
import no.nav.tag.tiltaksgjennomforing.exceptions.Kode6SperretForOpprettelseOgEndringException;
import no.nav.tag.tiltaksgjennomforing.exceptions.KontoregisterFeilException;
import no.nav.tag.tiltaksgjennomforing.exceptions.RessursFinnesIkkeException;
import no.nav.tag.tiltaksgjennomforing.exceptions.SamtidigeEndringerException;
import no.nav.tag.tiltaksgjennomforing.exceptions.TilgangskontrollException;
import no.nav.tag.tiltaksgjennomforing.exceptions.TiltaksgjennomforingException;
import no.nav.tag.tiltaksgjennomforing.featuretoggles.FeatureToggle;
import no.nav.tag.tiltaksgjennomforing.featuretoggles.FeatureToggleService;
import no.nav.tag.tiltaksgjennomforing.featuretoggles.enhet.NavEnhet;
import no.nav.tag.tiltaksgjennomforing.okonomi.KontoregisterService;
import no.nav.tag.tiltaksgjennomforing.orgenhet.EregService;
import no.nav.tag.tiltaksgjennomforing.orgenhet.Organisasjon;
import no.nav.tag.tiltaksgjennomforing.persondata.PersondataService;
import no.nav.tag.tiltaksgjennomforing.utils.Now;
import no.nav.team_tiltak.felles.persondata.pdl.domene.Diskresjonskode;
import no.nav.team_tiltak.felles.persondata.pdl.domene.Navn;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.data.domain.Example;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static no.nav.tag.tiltaksgjennomforing.avtale.TestData.enArbeidstreningAvtale;
import static no.nav.tag.tiltaksgjennomforing.avtale.TestData.enNavIdent;
import static no.nav.tag.tiltaksgjennomforing.AssertFeilkode.assertFeilkode;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyString;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SyntetiskFnr
@SpringBootTest
@ActiveProfiles(Miljø.TEST)
@AutoConfigureMockMvc
public class AvtaleControllerTest {

    @MockitoBean
    VeilarbService veilarbService;
    @MockitoBean
    Norg2Client norg2Client;
    @Autowired
    private AvtaleController avtaleController;
    @Autowired
    private ObjectMapper objectMapper;
    @MockitoBean
    private AvtaleRepository avtaleRepository;
    @MockitoBean
    private TilgangskontrollService tilgangskontrollService;
    @MockitoBean
    private InnloggingService innloggingService;
    @MockitoBean
    private EregService eregService;
    @MockitoBean
    private PersondataService persondataService;
    @MockitoBean
    private KontoregisterService kontoregisterService;
    @MockitoBean
    private FeatureToggleService featureToggleServiceMock;
    @MockitoBean
    private PostutsendelseService postutsendelseService;

    private Pageable pageable = PageRequest.of(0, 100);
    private final AltinnTilgangerDto altinn3Organisasjoner = TestData.enAltinnTilgangerDto(Map.of());

    private static List<Avtale> lagListeMedAvtaler(Avtale avtale, int antall) {
        List<Avtale> avtaler = new ArrayList<>();
        for (int i = 0; i <= antall; i++) {
            avtaler.add(avtale);
        }
        return avtaler;
    }

    private static OpprettAvtale lagOpprettAvtale() {
        Fnr deltakerFnr = new Fnr("00000000000");
        BedriftNr bedriftNr = new BedriftNr("12345678");
        return new OpprettAvtale(deltakerFnr, bedriftNr, Tiltakstype.ARBEIDSTRENING);
    }

    @Test
    public void hentSkalKasteResourceNotFoundExceptionHvisAvtaleIkkeFins() {
        Avtale avtale = TestData.enArbeidstreningAvtale();
        Veileder veileder = TestData.enVeileder(avtale);
        værInnloggetSom(veileder);
        when(avtaleRepository.findById(avtale.getId())).thenReturn(Optional.empty());
        assertThatThrownBy(
                () -> avtaleController.hent(avtale.getId(), Avtalerolle.VEILEDER, null)
        ).isExactlyInstanceOf(RessursFinnesIkkeException.class);
    }

    @Test
    public void hentSkalKasteExceptionHvisInnloggetNavAnsattIkkeHarTilgang() {
        Avtale avtale = TestData.enArbeidstreningAvtale();
        Veileder veileder =
            new Veileder(
                new NavIdent("Z333333"),
                null,
                tilgangskontrollService,
                persondataService,
                norg2Client,
                Collections.emptySet(),
                TestData.INGEN_AD_GRUPPER,
                veilarbService,
                featureToggleServiceMock,
                mock(EregService.class),
                postutsendelseService
            );
        værInnloggetSom(
            veileder
        );
        when(avtaleRepository.findById(avtale.getId())).thenReturn(Optional.of(avtale));
        when(tilgangskontrollService.hentSkrivetilgang(
            veileder,
            avtale.getDeltakerFnr())
        ).thenReturn(new Tilgang.Avvis(Avslagskode.IKKE_TILGANG_FRA_ABAC, "Ukjent tilgang"));
        assertThatThrownBy(
                () -> avtaleController.hent(avtale.getId(), Avtalerolle.VEILEDER, null)
        ).isExactlyInstanceOf(IkkeTilgangTilAvtaleException.class);
    }

    @Disabled("må skrives om")
    @Test
    public void hentAvtalerOpprettetAvVeileder_skal_returnere_tom_liste_dersom_veileder_ikke_har_tilgang() {
        NavIdent veilederNavIdent = new NavIdent("Z222222");
        Avtale avtaleForVeilederSomSøkesEtter = Avtale.opprett(lagOpprettAvtale(), Avtaleopphav.VEILEDER, veilederNavIdent);
        NavIdent identTilInnloggetVeileder = new NavIdent("Z333333");
        Veileder veileder = new Veileder(
                identTilInnloggetVeileder,
                null,
                tilgangskontrollService,
                persondataService,
                norg2Client,
                Collections.emptySet(),
                TestData.INGEN_AD_GRUPPER,
            veilarbService,
                featureToggleServiceMock,
                mock(EregService.class),
                postutsendelseService
        );
        værInnloggetSom(veileder);
        Avtale exampleAvtale = Avtale.builder()
                .veilederNavIdent(new NavIdent("Z222222"))
                .build();
        when(
                avtaleRepository.findAll(eq(Example.of(exampleAvtale)), eq(pageable))
        ).thenReturn(new PageImpl<>(List.of(avtaleForVeilederSomSøkesEtter)));

        when(tilgangskontrollService.harSkrivetilgangTilKandidat(
                eq(veileder),
                any(Fnr.class)
        )).thenReturn(false);
        AvtaleQueryParameter avtalePredicate = new AvtaleQueryParameter();

        Page<BegrensetAvtale> avtalerPageResponse = veileder.hentBegrensedeAvtalerMedLesetilgang(
                avtaleRepository,
                avtalePredicate.setVeilederNavIdent(veilederNavIdent),
                pageable
        );

        List<UUID> avtaleIder = avtalerPageResponse.getContent()
            .stream()
            .map(BegrensetAvtale::id)
            .toList();

        assertThat(avtaleIder).doesNotContain(avtaleForVeilederSomSøkesEtter.getId());
    }

    @Disabled("må skrives om")
    @Test
    public void hentAvtaleOpprettetAvInnloggetVeileder_pa_avtaleNr() {
        NavIdent navIdent = new NavIdent("Z123456");
        Veileder veileder = new Veileder(
                navIdent,
                null,
                tilgangskontrollService,
                persondataService,
                norg2Client,
                Collections.emptySet(),
                TestData.INGEN_AD_GRUPPER,
            veilarbService,
                featureToggleServiceMock,
                mock(EregService.class),
                postutsendelseService
        );
        værInnloggetSom(veileder);

        Avtale enArbeidstreningsAvtale = TestData.enArbeidstreningAvtale();
        enArbeidstreningsAvtale.setAvtaleNr(TestData.ET_AVTALENR);

        Avtale exampleAvtale = Avtale.builder()
                .avtaleNr(TestData.ET_AVTALENR)
                .build();
        when(
                avtaleRepository.findAll(eq(Example.of(exampleAvtale)), eq(pageable))
        ).thenReturn(new PageImpl<>(List.of(enArbeidstreningsAvtale)));
        when(tilgangskontrollService.harSkrivetilgangTilKandidat(eq(veileder), any(Fnr.class))).thenReturn(true);

        Page<BegrensetAvtale> avtalerPageResponse = veileder.hentBegrensedeAvtalerMedLesetilgang(
                avtaleRepository,
                new AvtaleQueryParameter().setAvtaleNr(TestData.ET_AVTALENR),
                pageable
        );

        List<BegrensetAvtale> avtaler = avtalerPageResponse.getContent();
        assertThat(avtaler).isNotNull();
        assertThat(avtaler.stream().filter(avtaleMinimalListevisning -> avtaleMinimalListevisning.tiltakstype() == Tiltakstype.ARBEIDSTRENING).toList()).isNotNull();
    }

    @Test
    public void mentorGodkjennTaushetserklæring_når_innlogget_er_ikke_Mentor() {
        Avtale enMentorAvtale = TestData.enMentorAvtaleUsignert();
        NavIdent navIdent = new NavIdent("Z123456");
        Veileder veileder = new Veileder(
                navIdent,
                null,
                tilgangskontrollService,
                persondataService,
                norg2Client,
                Collections.emptySet(),
                TestData.INGEN_AD_GRUPPER,
            veilarbService,
                featureToggleServiceMock,
                mock(EregService.class),
                postutsendelseService
        );
        værInnloggetSom(veileder);

        assertThatThrownBy(() ->
                avtaleController.mentorGodkjennTaushetserklæring(enMentorAvtale.getId(), Avtalerolle.DELTAKER, Now.instant())).isExactlyInstanceOf(TiltaksgjennomforingException.class);
    }

    @Test
    public void mentorGodkjennTaushetserklæring_når_innlogget_er__Mentor() {
        Avtale enMentorAvtale = TestData.enMentorAvtaleUsignert();
        Mentor mentor = new Mentor(enMentorAvtale.getMentorFnr());
        værInnloggetSom(mentor);

        when(avtaleRepository.findById(enMentorAvtale.getId())).thenReturn(Optional.of(enMentorAvtale));

        avtaleController.mentorGodkjennTaushetserklæring(enMentorAvtale.getId(), Avtalerolle.DELTAKER, Now.instant());
    }

    @Test
    public void hentSkalKasteExceptionHvisInnloggetSelvbetjeningBrukerIkkeHarTilgang() {
        when(persondataService.hentDiskresjonskode(any(Fnr.class))).thenReturn(Diskresjonskode.UGRADERT);
        Avtale avtale = TestData.enArbeidstreningAvtale();
        værInnloggetSom(
            new Arbeidsgiver(
                Fnr.generer(1956, 7, 8),
                altinn3Organisasjoner,
                List.of(),
                persondataService,
                null,
                null,
                null
            )
        );
        when(avtaleRepository.findById(avtale.getId())).thenReturn(Optional.of(avtale));
        assertThatThrownBy(
            () -> avtaleController.hent(avtale.getId(), Avtalerolle.ARBEIDSGIVER, null)
        ).isExactlyInstanceOf(IkkeTilgangTilAvtaleException.class);
    }

    @Test
    public void opprettAvtaleSkalReturnereCreatedOgOpprettetLokasjon() {
        Avtale avtale = TestData.enArbeidstreningAvtale();

        EregService eregService  = mock(EregService.class);

        NavIdent navIdent = new NavIdent("Z123456");
        NavEnhet navEnhet = TestData.ENHET_OPPFØLGING;
        OpprettAvtale opprettAvtale = new OpprettAvtale(
                avtale.getDeltakerFnr(),
                avtale.getBedriftNr(),
                Tiltakstype.ARBEIDSTRENING
        );
        var veileder = new Veileder(
                navIdent,
                null,
                tilgangskontrollService,
                persondataService,
                norg2Client,
                Set.of(navEnhet),
                TestData.INGEN_AD_GRUPPER,
            veilarbService,
                featureToggleServiceMock,
                eregService,
                postutsendelseService
        );

        værInnloggetSom(veileder);
        when(eregService.hentVirksomhet(any())).thenReturn(new Organisasjon(TestData.etBedriftNr(), "Arbeidsplass AS"));
        when(avtaleRepository.save(any(Avtale.class))).thenReturn(avtale);
        when(
                eregService.hentVirksomhet(avtale.getBedriftNr())).thenReturn(
                new Organisasjon(
                        avtale.getBedriftNr(),
                        avtale.getGjeldendeInnhold().getBedriftNavn()
                )
        );
        when(tilgangskontrollService.harSkrivetilgangTilKandidat(eq(veileder), any())).thenReturn(true);
        when(persondataService.hentDiskresjonskode(any(Fnr.class))).thenReturn(Diskresjonskode.UGRADERT);
        when(persondataService.hentNavn(any(Fnr.class))).thenReturn(Navn.TOMT_NAVN);
        when(norg2Client.hentGeografiskEnhet(any()))
                .thenReturn(
                        new Norg2GeoResponse(
                                TestData.ENHET_GEOGRAFISK.getNavn(),
                                TestData.ENHET_GEOGRAFISK.getVerdi()
                        )
                );
        when(veilarbService.hentOgSjekkOppfolgingstatus(any()))
                .thenReturn(
                        new Oppfølgingsstatus(
                                "0906",
                                "Nav Oslo",
                                Innsatsgruppe.TRENGER_VEILEDNING
                        )
                );
        when(featureToggleServiceMock.kanOppretteTiltak(any(), any())).thenCallRealMethod();
        when(featureToggleServiceMock.kanOppretteAvtale(any())).thenCallRealMethod();
        when(featureToggleServiceMock.harEnhetTilgangPaTiltak(any(), any())).thenCallRealMethod();

        ResponseEntity svar = avtaleController.opprettAvtaleSomVeileder(opprettAvtale);
        assertThat(svar.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(svar.getHeaders().getLocation().getPath()).isEqualTo("/avtaler/" + avtale.getId());
    }

    @Test
    public void endreAvtaleSkalReturnereNotFoundHvisDenIkkeFins() {
        Avtale avtale = TestData.enArbeidstreningAvtale();
        værInnloggetSom(TestData.enVeileder(avtale));
        when(avtaleRepository.findById(avtale.getId())).thenReturn(Optional.empty());
        assertThatThrownBy(
                () -> avtaleController.endreAvtale(
                        avtale.getId(),
                        TestData.ingenEndring(),
                        Avtalerolle.VEILEDER,
                        avtale.getSistEndret()
                )
        ).isExactlyInstanceOf(RessursFinnesIkkeException.class);
    }

    @Test
    public void endreAvtaleSkalReturnereOkHvisInnloggetPersonErVeileder() {
        Avtale avtale = TestData.enArbeidstreningAvtale();
        Veileder veileder = TestData.enVeileder(avtale);
        værInnloggetSom(veileder);
        when(avtaleRepository.findById(avtale.getId())).thenReturn(Optional.of(avtale));
        when(avtaleRepository.save(avtale)).thenReturn(avtale);
        ResponseEntity svar = avtaleController.endreAvtale(
                avtale.getId(),
                TestData.ingenEndring(),
                Avtalerolle.VEILEDER,
                avtale.getSistEndret()
        );
        assertThat(svar.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    public void endreAvtaleSkalReturnereForbiddenHvisInnloggetPersonIkkeHarTilgang() {
        Avtale avtale = TestData.enArbeidstreningAvtale();
        værInnloggetSom(TestData.enArbeidsgiver());
        when(avtaleRepository.findById(avtale.getId())).thenReturn(Optional.of(avtale));
        assertThatThrownBy(
                () -> avtaleController.endreAvtale(
                        avtale.getId(),
                        TestData.ingenEndring(),
                        Avtalerolle.ARBEIDSGIVER,
                        avtale.getSistEndret()
                )
        ).isInstanceOf(IkkeTilgangTilAvtaleException.class);
    }

    @Test
    public void hentAlleAvtalerInnloggetBrukerHarTilgangTilSkalIkkeReturnereAvtalerManIkkeHarTilgangTil() {
        Avtale avtaleMedTilgang = TestData.enArbeidstreningAvtale();
        Avtale avtaleUtenTilgang = Avtale.opprett(
                new OpprettAvtale(new Fnr("05466399770"), new BedriftNr("111222333"), Tiltakstype.ARBEIDSTRENING),
                Avtaleopphav.VEILEDER,
                new NavIdent("X643564")
        );
        Deltaker deltaker = TestData.enDeltaker(avtaleMedTilgang);
        værInnloggetSom(deltaker);
        List<Avtale> avtalerBrukerHarTilgangTil = lagListeMedAvtaler(avtaleMedTilgang, 5);
        List<Avtale> alleAvtaler = new ArrayList<>();
        alleAvtaler.addAll(avtalerBrukerHarTilgangTil);
        alleAvtaler.addAll(lagListeMedAvtaler(avtaleUtenTilgang, 4));
        when(avtaleRepository.findAllByDeltakerFnrAndFeilregistrertIsFalse(eq(deltaker.getIdentifikator()), eq(pageable))).thenReturn(new PageImpl<>(alleAvtaler));

        Page<BegrensetAvtale> avtalerPageResponse = deltaker.hentBegrensedeAvtalerMedLesetilgang(
                avtaleRepository,
                new AvtaleQueryParameter(),
                pageable
        );

        List<BegrensetAvtale> avtaler = avtalerPageResponse.getContent();
        assertThat(avtaler).hasSize(avtalerBrukerHarTilgangTil.size());
    }

    @Test
    public void opprettAvtaleSomVeileder__skal_feile_hvis_veileder_ikke_har_tilgang_til_bruker_med_togglet_adressesperresjekk() {
        PersondataService persondataServiceIMetode = mock(PersondataService.class);
        when(featureToggleServiceMock.isEnabled(FeatureToggle.KODE_6_SPERRE)).thenReturn(true);
        when(featureToggleServiceMock.kanOppretteTiltak(any(), any())).thenCallRealMethod();
        when(featureToggleServiceMock.kanOppretteAvtale(any())).thenCallRealMethod();
        Veileder enNavAnsatt = new Veileder(
                new NavIdent("T000000"),
                null,
                tilgangskontrollService,
                persondataServiceIMetode,
                norg2Client,
                Collections.emptySet(),
                TestData.INGEN_AD_GRUPPER,
            veilarbService,
                featureToggleServiceMock,
                mock(EregService.class),
                postutsendelseService
        );
        værInnloggetSom(enNavAnsatt);
        Fnr deltakerFnr = Fnr.generer(1978, 9, 10);
        when(
                tilgangskontrollService.harSkrivetilgangTilKandidat(enNavAnsatt, deltakerFnr)
        ).thenReturn(true);
        when(
                tilgangskontrollService.harSkrivetilgangTilKandidat(enNavAnsatt, deltakerFnr)
        ).thenReturn(false);
        assertThatThrownBy(
                () -> avtaleController.opprettAvtaleSomVeileder(
                        new OpprettAvtale(deltakerFnr, new BedriftNr("111222333"), Tiltakstype.ARBEIDSTRENING)

                )
        ).isInstanceOf(IkkeTilgangTilDeltakerException.class);
    }

    @Test
    public void opprettAvtaleSomVeileder__skal_fungere_hvis_veileder_har_tilgang_til_bruker_uten_togglet_adressesperresjekk() {
        PersondataService persondataServiceIMetode = mock(PersondataService.class);
        when(featureToggleServiceMock.isEnabled(FeatureToggle.KODE_6_SPERRE)).thenReturn(false);
        when(featureToggleServiceMock.kanOppretteTiltak(any(), any())).thenCallRealMethod();
        when(featureToggleServiceMock.kanOppretteAvtale(any())).thenCallRealMethod();
        Veileder enNavAnsatt = new Veileder(
                new NavIdent("T000000"),
                null,
                tilgangskontrollService,
                persondataServiceIMetode,
                norg2Client,
                Collections.emptySet(),
                TestData.INGEN_AD_GRUPPER,
            veilarbService,
                featureToggleServiceMock,
                mock(EregService.class),
                postutsendelseService
        );
        værInnloggetSom(enNavAnsatt);
        Fnr deltakerFnr = Fnr.generer(1956, 7, 8);
        when(
                tilgangskontrollService.harSkrivetilgangTilKandidat(enNavAnsatt, deltakerFnr)
        ).thenReturn(false);
        assertThatThrownBy(
                () -> avtaleController.opprettAvtaleSomVeileder(
                        new OpprettAvtale(deltakerFnr, new BedriftNr("111222333"), Tiltakstype.ARBEIDSTRENING)

                )
        ).isInstanceOf(IkkeTilgangTilDeltakerException.class);
    }

    @Test
    public void opprettAvtaleSomVeileder__skal_feile_hvis_kode6_med_togglet_adressesperresjekk() {
        PersondataService persondataServiceIMetode = mock(PersondataService.class);
        when(featureToggleServiceMock.isEnabled(FeatureToggle.KODE_6_SPERRE)).thenReturn(true);
        when(featureToggleServiceMock.kanOppretteTiltak(any(), any())).thenCallRealMethod();
        when(featureToggleServiceMock.kanOppretteAvtale(any())).thenCallRealMethod();
        Veileder enNavAnsatt = new Veileder(
                new NavIdent("T000000"),
                null,
                tilgangskontrollService,
                persondataServiceIMetode,
                norg2Client,
                Collections.emptySet(),
                TestData.INGEN_AD_GRUPPER,
            veilarbService,
                featureToggleServiceMock,
                mock(EregService.class),
                postutsendelseService
        );
        værInnloggetSom(enNavAnsatt);
        Fnr deltakerFnr = Fnr.generer(1978, 9, 10);
        when(
                tilgangskontrollService.harSkrivetilgangTilKandidat(enNavAnsatt, deltakerFnr)
        ).thenReturn(true);
        when(persondataServiceIMetode.hentDiskresjonskode(deltakerFnr)).thenReturn(Diskresjonskode.STRENGT_FORTROLIG);
        assertThatThrownBy(
                () -> avtaleController.opprettAvtaleSomVeileder(
                        new OpprettAvtale(deltakerFnr, new BedriftNr("111222333"), Tiltakstype.ARBEIDSTRENING)
                )
         ).isInstanceOf(Kode6SperretForOpprettelseOgEndringException.class);
    }

    @Test
    public void opprettAvtaleSomArbeidsgiver__skal_feile_hvis_ag_ikke_har_tilgang_til_bedrift() {
        when(featureToggleServiceMock.kanOppretteTiltak(any(), any())).thenCallRealMethod();
        when(featureToggleServiceMock.kanOppretteAvtale(any())).thenCallRealMethod();

        Arbeidsgiver arbeidsgiver = new Arbeidsgiver(
            TestData.etFodselsnummer(),
            altinn3Organisasjoner,
            null,
            null,
            null,
            null,
            null
        );
        værInnloggetSom(arbeidsgiver);
        assertThatThrownBy(
                () -> avtaleController.opprettAvtaleSomArbeidsgiver(
                        new OpprettAvtale(Fnr.generer(1978, 9, 10), new BedriftNr("111222333"),
                                Tiltakstype.ARBEIDSTRENING)
                )
        ).isInstanceOf(TilgangskontrollException.class);
    }

    @Test
    public void opprettAvtaleSomArbeidsgiver__skal_ikke_tillate_vtao() {
        when(featureToggleServiceMock.kanOppretteTiltak(any(), any())).thenCallRealMethod();
        when(featureToggleServiceMock.kanOppretteAvtale(any())).thenCallRealMethod();

        Arbeidsgiver arbeidsgiver = new Arbeidsgiver(
            TestData.etFodselsnummer(),
            altinn3Organisasjoner,
            null,
            null,
            null,
            null,
            null
        );
        værInnloggetSom(arbeidsgiver);

        assertFeilkode(
            Feilkode.IKKE_TILGANG_TIL_A_OPPRETTE_TILTAK,
            () -> avtaleController.opprettAvtaleSomArbeidsgiver(
                new OpprettAvtale(Fnr.generer(1978, 9, 10), new BedriftNr("111222333"), Tiltakstype.VTAO)
            )
        );
    }

    private void værInnloggetSom(Avtalepart<?> avtalepart) {
        lenient().when(innloggingService.hentAvtalepart(any())).thenReturn(avtalepart);
        if (avtalepart instanceof Veileder veileder) {
            lenient().when(innloggingService.hentVeileder()).thenReturn(veileder);
        }
        if (avtalepart instanceof Arbeidsgiver arbeidsgiver) {
            lenient().when(innloggingService.hentArbeidsgiver()).thenReturn(arbeidsgiver);
        }
        if (avtalepart instanceof Beslutter beslutter) {
            lenient().when(innloggingService.hentBeslutter()).thenReturn(beslutter);
        }
    }

    private Veileder enVeilederMedPostutsendelseService(Avtale avtale) {
        TilgangskontrollService tilgangskontrollService = mock(TilgangskontrollService.class);
        PersondataService persondataService = mock(PersondataService.class);
        EregService eregService = mock(EregService.class);
        Veileder veileder = new Veileder(
            Optional.ofNullable(avtale.getVeilederNavIdent()).orElse(new NavIdent("Z123456")),
            null,
            tilgangskontrollService,
            persondataService,
            mock(Norg2Client.class),
            Set.of(TestData.ENHET_OPPFØLGING),
            TestData.INGEN_AD_GRUPPER,
            veilarbService,
            featureToggleServiceMock,
            eregService,
            postutsendelseService
        );
        when(tilgangskontrollService.hentSkrivetilgang(any(Veileder.class), any(Fnr.class))).thenReturn(new Tilgang.Tillat());
        when(veilarbService.hentOgSjekkOppfolgingstatus(any()))
            .thenReturn(new Oppfølgingsstatus(
                "0906",
                "Nav Oslo",
                Innsatsgruppe.LITEN_MULIGHET_TIL_A_JOBBE
            ));
        when(eregService.hentVirksomhet(any())).thenReturn(new Organisasjon(TestData.etBedriftNr(), "Arbeidsplass AS"));
        return veileder;
    }

    @Test
    public void arbeidsgiver_ser_navn_og_arbeidsoppgaver_men_ikke_nav_enheter_paa_ufordelt_avtale() {
        Avtale avtale = TestData.enArbeidstreningAvtaleOpprettetAvArbeidsgiverOgErUfordelt();
        fyllInnNavEnheter(avtale);
        avtale.getGjeldendeInnhold().setDeltakerFornavn("Testdeltaker");
        avtale.getGjeldendeInnhold().setArbeidsoppgaver("Sortere varer");
        værInnloggetSom(TestData.enArbeidsgiver(avtale));
        when(avtaleRepository.findById(avtale.getId())).thenReturn(Optional.of(avtale));

        JsonNode svar = objectMapper.valueToTree(avtaleController.hent(avtale.getId(), Avtalerolle.ARBEIDSGIVER, null));

        assertUtenNavEnheter(svar);
        assertThat(svar.hasNonNull("gjeldendeTilskuddsperiode")).isFalse();
        assertThat(svar.path("gjeldendeInnhold").path("deltakerFornavn").asString()).isEqualTo("Testdeltaker");
        assertThat(svar.path("gjeldendeInnhold").path("arbeidsoppgaver").asString()).isEqualTo("Sortere varer");
    }

    @Test
    public void arbeidsgiver_ser_ikke_nav_enheter_i_tilskuddsperioder_etter_overtakelse() {
        Avtale avtale = TestData.enAvtaleOpprettetAvArbeidsgiver(Tiltakstype.MIDLERTIDIG_LONNSTILSKUDD);
        avtale.overtaAvtale(enNavIdent());
        fyllInnNavEnheter(avtale);
        var periode = new TilskuddPeriode(1000, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31));
        periode.setAvtale(avtale);
        periode.setLøpenummer(1);
        periode.setEnhet("0304");
        periode.setEnhetsnavn("Nav kostnadssted");
        avtale.getTilskuddPeriode().add(periode);
        avtale.setGjeldendeTilskuddsperiode(periode);
        værInnloggetSom(TestData.enArbeidsgiver(avtale));
        when(avtaleRepository.findById(avtale.getId())).thenReturn(Optional.of(avtale));

        JsonNode svar = objectMapper.valueToTree(avtaleController.hent(avtale.getId(), Avtalerolle.ARBEIDSGIVER, null));

        assertUtenNavEnheter(svar);
        assertThat(svar.path("tilskuddPeriode").size()).isEqualTo(1);
        for (JsonNode periodesvar : List.of(svar.path("tilskuddPeriode").path(0), svar.path("gjeldendeTilskuddsperiode"))) {
            assertThat(periodesvar.path("id").asString()).isEqualTo(periode.getId().toString());
            assertThat(periodesvar.hasNonNull("enhet")).isFalse();
            assertThat(periodesvar.hasNonNull("enhetsnavn")).isFalse();
        }
    }

    @Test
    public void historikken_skjuler_kostnadssted_for_arbeidsgiver_men_ikke_for_veileder() {
        Avtale avtale = enArbeidstreningAvtale();
        fyllInnNavEnheter(avtale);
        var versjon = avtale.getGjeldendeInnhold().nyGodkjentVersjon(AvtaleInnholdType.ENDRE_KONTAKTINFO);
        ReflectionTestUtils.setField(avtale, "avtaleversjoner", List.of(versjon));
        var arbeidsgiver = TestData.enArbeidsgiver(avtale);
        var veileder = TestData.enVeileder(avtale);
        when(avtaleRepository.findById(avtale.getId())).thenReturn(Optional.of(avtale));
        when(innloggingService.hentAvtalepart(Avtalerolle.ARBEIDSGIVER)).thenReturn(arbeidsgiver);
        when(innloggingService.hentAvtalepart(Avtalerolle.VEILEDER)).thenReturn(veileder);

        JsonNode arbeidsgiversvar = objectMapper.valueToTree(avtaleController.hentVersjoner(avtale.getId(), Avtalerolle.ARBEIDSGIVER));
        JsonNode veiledersvar = objectMapper.valueToTree(avtaleController.hentVersjoner(avtale.getId(), Avtalerolle.VEILEDER));

        assertThat(arbeidsgiversvar.size()).isEqualTo(1);
        assertUtenKostnadssted(arbeidsgiversvar.path(0));
        assertThat(veiledersvar.size()).isEqualTo(1);
        assertThat(veiledersvar.path(0).path("enhetKostnadssted").asString()).isEqualTo("0304");
        assertThat(veiledersvar.path(0).path("enhetsnavnKostnadssted").asString()).isEqualTo("Nav kostnadssted");
    }

    @Test
    public void deltaker_ser_ikke_mentorens_loenn_i_en_historisk_kontaktinfoendring() {
        Avtale avtale = TestData.enMentorAvtale();
        var innhold = avtale.getGjeldendeInnhold();
        innhold.setMentorTimelonn(300);
        innhold.setMentorValgtLonnstype(MentorValgtLonnstype.TIMELØNN);
        innhold.setMentorValgtLonnstypeBelop(300);
        innhold.setMentorOppgaver("Veilede deltakeren");
        var versjon = innhold.nyGodkjentVersjon(AvtaleInnholdType.ENDRE_KONTAKTINFO);
        ReflectionTestUtils.setField(avtale, "avtaleversjoner", List.of(versjon));
        værInnloggetSom(TestData.enDeltaker(avtale));
        when(avtaleRepository.findById(avtale.getId())).thenReturn(Optional.of(avtale));

        JsonNode svar = objectMapper.valueToTree(avtaleController.hentVersjoner(avtale.getId(), Avtalerolle.DELTAKER));

        assertThat(svar.size()).isEqualTo(1);
        assertThat(svar.path(0).path("mentorOppgaver").asString()).isEqualTo("Veilede deltakeren");
        assertThat(svar.path(0).hasNonNull("mentorTimelonn")).isFalse();
        assertThat(svar.path(0).hasNonNull("mentorValgtLonnstype")).isFalse();
        assertThat(svar.path(0).hasNonNull("mentorValgtLonnstypeBelop")).isFalse();
    }

    @Test
    public void deltaker_ser_ikke_tilskuddsbeloep_paa_mentoravtale() {
        Avtale avtale = TestData.enMentorAvtaleSignertAvAlle();
        assertThat(avtale.getTilskuddPeriode()).isNotEmpty()
            .allSatisfy(periode -> assertThat(periode.getBeløp()).isPositive());
        assertThat(avtale.getGjeldendeTilskuddsperiode()).isNotNull();
        assertThat(avtale.getGjeldendeTilskuddsperiode().getBeløp()).isPositive();
        værInnloggetSom(TestData.enDeltaker(avtale));
        when(avtaleRepository.findById(avtale.getId())).thenReturn(Optional.of(avtale));

        JsonNode svar = objectMapper.valueToTree(avtaleController.hent(avtale.getId(), Avtalerolle.DELTAKER, null));

        assertThat(svar.path("id").asString()).isEqualTo(avtale.getId().toString());
        List<String> feltMedBeloep = new ArrayList<>();
        if (svar.path("gjeldendeTilskuddsperiode").hasNonNull("beløp")) {
            feltMedBeloep.add("gjeldendeTilskuddsperiode");
        }
        if (svar.path("tilskuddPeriode").valueStream().anyMatch(periode -> periode.hasNonNull("beløp"))) {
            feltMedBeloep.add("tilskuddPeriode");
        }
        assertThat(feltMedBeloep).as("Felt som viser tilskuddsbeløp for deltaker").isEmpty();
    }

    @Test
    public void mentor_ser_ikke_deltakerens_foedselsnummer_i_detaljsvaret() {
        Avtale avtale = TestData.enMentorAvtaleSignert();
        værInnloggetSom(TestData.enMentor(avtale));
        when(avtaleRepository.findById(avtale.getId())).thenReturn(Optional.of(avtale));

        JsonNode svar = objectMapper.valueToTree(avtaleController.hent(avtale.getId(), Avtalerolle.MENTOR, null));

        assertThat(svar.path("id").asString()).isEqualTo(avtale.getId().toString());
        assertThat(svar.hasNonNull("deltakerFnr")).isFalse();
    }

    private static void fyllInnNavEnheter(Avtale avtale) {
        avtale.setEnhetGeografisk("0301");
        avtale.setEnhetsnavnGeografisk("Nav geografisk enhet");
        avtale.setEnhetOppfolging("0302");
        avtale.setEnhetsnavnOppfolging("Nav oppfølgingsenhet");
        avtale.getGjeldendeInnhold().setEnhetKostnadssted("0304");
        avtale.getGjeldendeInnhold().setEnhetsnavnKostnadssted("Nav kostnadssted");
    }

    private static void assertUtenNavEnheter(JsonNode svar) {
        assertThat(svar.hasNonNull("enhetGeografisk")).isFalse();
        assertThat(svar.hasNonNull("enhetsnavnGeografisk")).isFalse();
        assertThat(svar.hasNonNull("enhetOppfolging")).isFalse();
        assertThat(svar.hasNonNull("enhetsnavnOppfolging")).isFalse();
        assertUtenKostnadssted(svar.path("gjeldendeInnhold"));
    }

    private static void assertUtenKostnadssted(JsonNode innhold) {
        assertThat(innhold.hasNonNull("enhetKostnadssted")).isFalse();
        assertThat(innhold.hasNonNull("enhetsnavnKostnadssted")).isFalse();
    }

    @Test
    public void hentBedriftKontonummer_skal_returnere_nytt_bedriftKontonummer() {
        NavIdent veilederNavIdent = new NavIdent("Z222222");
        Avtale avtale = Avtale.opprett(lagOpprettAvtale(), Avtaleopphav.VEILEDER, veilederNavIdent);
        NavIdent identTilInnloggetVeileder = new NavIdent("Z333333");
        Veileder veileder = new Veileder(
                identTilInnloggetVeileder,
                null,
                tilgangskontrollService,
                persondataService,
                norg2Client,
                Collections.emptySet(),
                TestData.INGEN_AD_GRUPPER,
            veilarbService,
                featureToggleServiceMock,
                mock(EregService.class),
                postutsendelseService
        );
        værInnloggetSom(veileder);
        when(kontoregisterService.hentKontonummer(anyString())).thenReturn("990983666");
        when(
                tilgangskontrollService.harSkrivetilgangTilKandidat(
                        eq(veileder),
                        any(Fnr.class)
                )
        ).thenReturn(true);
        when(avtaleRepository.findById(avtale.getId())).thenReturn(Optional.of(avtale));
        when(tilgangskontrollService.hentSkrivetilgang(
            veileder,
            avtale.getDeltakerFnr())
        ).thenReturn(new Tilgang.Tillat());
        String kontonummer = avtaleController.hentBedriftKontonummer(avtale.getId(), Avtalerolle.VEILEDER);
        assertThat(kontonummer).isEqualTo("990983666");
    }

    @Test
    public void hentBedriftKontonummer_skal_kaste_en_feil_når_innlogget_part_ikke_har_tilgang_til_Avtale() {
        NavIdent veilederNavIdent = new NavIdent("Z222222");
        Avtale avtale = Avtale.opprett(lagOpprettAvtale(), Avtaleopphav.VEILEDER, veilederNavIdent);
        NavIdent identTilInnloggetVeileder = new NavIdent("Z333333");
        Veileder veileder = new Veileder(
                identTilInnloggetVeileder,
                null,
                tilgangskontrollService,
                persondataService,
                norg2Client,
                Collections.emptySet(),
                TestData.INGEN_AD_GRUPPER,
            veilarbService,
                featureToggleServiceMock,
                mock(EregService.class),
                postutsendelseService
        );
        værInnloggetSom(veileder);
        when(tilgangskontrollService.harSkrivetilgangTilKandidat(
                eq(veileder),
                any(Fnr.class)
        )).thenReturn(false);
        when(avtaleRepository.findById(avtale.getId())).thenReturn(Optional.of(avtale));
        when(tilgangskontrollService.hentSkrivetilgang(
            veileder,
            avtale.getDeltakerFnr())
        ).thenReturn(new Tilgang.Avvis(Avslagskode.IKKE_TILGANG_FRA_ABAC, "Ukjent tilgang"));
        assertThatThrownBy(
                () -> avtaleController.hentBedriftKontonummer(avtale.getId(), Avtalerolle.VEILEDER)
        ).isInstanceOf(IkkeTilgangTilAvtaleException.class);
    }

    @Test
    public void hentBedriftKontonummer_skal_kaste_en_feil_når_kontonummer_rest_service_svarer_med_feil_response_status_og_kaster_en_exception() {
        NavIdent veilederNavIdent = new NavIdent("Z222222");
        Avtale avtale = Avtale.opprett(lagOpprettAvtale(), Avtaleopphav.VEILEDER, veilederNavIdent);
        NavIdent identTilInnloggetVeileder = new NavIdent("Z333333");
        Veileder veileder = new Veileder(
                identTilInnloggetVeileder,
                null,
                tilgangskontrollService,
                persondataService,
                norg2Client,
                Collections.emptySet(),
                TestData.INGEN_AD_GRUPPER,
            veilarbService,
                featureToggleServiceMock,
                mock(EregService.class),
                postutsendelseService
        );
        værInnloggetSom(veileder);
        when(tilgangskontrollService.hentSkrivetilgang(
            veileder,
            avtale.getDeltakerFnr())
        ).thenReturn(new Tilgang.Tillat());
        when(kontoregisterService.hentKontonummer(anyString())).thenThrow(KontoregisterFeilException.class);
        when(tilgangskontrollService.harSkrivetilgangTilKandidat(
                eq(veileder),
                any(Fnr.class)
        )).thenReturn(true);
        when(avtaleRepository.findById(avtale.getId())).thenReturn(Optional.of(avtale));
        assertThatThrownBy(
                () -> avtaleController.hentBedriftKontonummer(avtale.getId(), Avtalerolle.VEILEDER)
        ).isInstanceOf(KontoregisterFeilException.class);
    }

    @Test
    public void godkjennForAvtalepart__skal_ikke_validere_postutsendelse_nar_veileder_godkjenner_sist() {
        Avtale avtale = TestData.enAvtaleMedAltUtfylt();
        avtale.getGjeldendeInnhold().setGodkjentAvArbeidsgiver(Now.instant());
        avtale.getGjeldendeInnhold().setGodkjentAvDeltaker(Now.instant());
        værInnloggetSom(enVeilederMedPostutsendelseService(avtale));
        when(avtaleRepository.findById(avtale.getId())).thenReturn(Optional.of(avtale));

        avtaleController.godkjenn(
            avtale.getId(),
            Avtalerolle.VEILEDER,
            avtale.getSistEndret()
        );

        verify(postutsendelseService, never()).kanPersonMottaPost(avtale.getDeltakerFnr());
        assertThat(avtale.erGodkjentAvVeileder()).isTrue();
    }

    @Test
    public void godkjennForAvtalepart__skal_godkjenne_nar_postutsendelse_toggle_er_av() {
        Avtale avtale = TestData.enAvtaleMedAltUtfylt();
        avtale.getGjeldendeInnhold().setGodkjentAvArbeidsgiver(Now.instant());
        avtale.getGjeldendeInnhold().setGodkjentAvDeltaker(Now.instant());
        værInnloggetSom(enVeilederMedPostutsendelseService(avtale));
        when(avtaleRepository.findById(avtale.getId())).thenReturn(Optional.of(avtale));

        avtaleController.godkjenn(
            avtale.getId(),
            Avtalerolle.VEILEDER,
            avtale.getSistEndret()
        );

        assertThat(avtale.erGodkjentAvVeileder()).isTrue();
    }

    @Test
    public void godkjennForAvtalepart__skal_ikke_validere_postutsendelse_nar_avtale_er_ufordelt() {
        Avtale avtale = TestData.enAvtaleMedAltUtfylt();
        avtale.setVeilederNavIdent(null);
        avtale.getGjeldendeInnhold().setGodkjentAvArbeidsgiver(Now.instant());
        avtale.getGjeldendeInnhold().setGodkjentAvDeltaker(Now.instant());
        værInnloggetSom(enVeilederMedPostutsendelseService(avtale));
        when(avtaleRepository.findById(avtale.getId())).thenReturn(Optional.of(avtale));

        assertThatThrownBy(() -> avtaleController.godkjenn(
            avtale.getId(),
            Avtalerolle.VEILEDER,
            avtale.getSistEndret()
        )).isInstanceOf(FeilkodeException.class);

        verify(postutsendelseService, never()).kanPersonMottaPost(any(Fnr.class));
        verify(avtaleRepository, never()).save(any(Avtale.class));
        assertThat(avtale.erGodkjentAvVeileder()).isFalse();
    }

    @Test
    public void godkjennForAvtalepart__skal_ikke_validere_postutsendelse_nar_deltaker_godkjenner() {
        Avtale avtale = TestData.enAvtaleMedAltUtfylt();
        værInnloggetSom(TestData.enDeltaker(avtale));
        when(avtaleRepository.findById(avtale.getId())).thenReturn(Optional.of(avtale));

        avtaleController.godkjenn(
            avtale.getId(),
            Avtalerolle.DELTAKER,
            avtale.getSistEndret()
        );

        verify(postutsendelseService, never()).kanPersonMottaPost(any(Fnr.class));
    }

    @Test
    public void godkjennForAvtalepart__skal_ikke_validere_postutsendelse_hvis_veileder_mangler_tilgang() {
        Avtale avtale = TestData.enAvtaleMedAltUtfylt();
        avtale.getGjeldendeInnhold().setGodkjentAvArbeidsgiver(Now.instant());
        avtale.getGjeldendeInnhold().setGodkjentAvDeltaker(Now.instant());
        Veileder veileder = new Veileder(
            new NavIdent("Z333333"),
            null,
            tilgangskontrollService,
            persondataService,
            norg2Client,
            Collections.emptySet(),
            TestData.INGEN_AD_GRUPPER,
            veilarbService,
            featureToggleServiceMock,
            mock(EregService.class),
            postutsendelseService
        );
        værInnloggetSom(veileder);
        when(avtaleRepository.findById(avtale.getId())).thenReturn(Optional.of(avtale));
        when(tilgangskontrollService.hentSkrivetilgang(
            veileder,
            avtale.getDeltakerFnr())
        ).thenReturn(new Tilgang.Avvis(Avslagskode.IKKE_TILGANG_FRA_ABAC, "Ukjent tilgang"));

        assertThatThrownBy(() -> avtaleController.godkjenn(
            avtale.getId(),
            Avtalerolle.VEILEDER,
            avtale.getSistEndret()
        )).isInstanceOf(IkkeTilgangTilAvtaleException.class);

        verify(postutsendelseService, never()).kanPersonMottaPost(any(Fnr.class));
    }

    @Test
    public void godkjennForAvtalepart__skal_godkjenne_veileder_uten_postutsendelse_sjekk() {
        Avtale avtale = TestData.enAvtaleMedAltUtfylt();
        avtale.getGjeldendeInnhold().setGodkjentAvArbeidsgiver(Now.instant());
        avtale.getGjeldendeInnhold().setGodkjentAvDeltaker(Now.instant());
        værInnloggetSom(enVeilederMedPostutsendelseService(avtale));
        when(avtaleRepository.findById(avtale.getId())).thenReturn(Optional.of(avtale));

        avtaleController.godkjenn(
            avtale.getId(),
            Avtalerolle.VEILEDER,
            avtale.getSistEndret()
        );

        verify(postutsendelseService, never()).kanPersonMottaPost(any(Fnr.class));
        verify(avtaleRepository).save(avtale);
        assertThat(avtale.erGodkjentAvVeileder()).isTrue();
    }

    @Test
    public void godkjennForAvtalepart__skal_ikke_fungere_hvis_versjon_er_feil() {
        NavIdent identTilInnloggetVeileder = new NavIdent("Z333333");
        Veileder veileder = new Veileder(
            identTilInnloggetVeileder,
            null,
            tilgangskontrollService,
            persondataService,
            norg2Client,
            Collections.emptySet(),
            TestData.INGEN_AD_GRUPPER,
            veilarbService,
            featureToggleServiceMock,
            mock(EregService.class),
            postutsendelseService
        );
        værInnloggetSom(veileder);

        Avtale avtale = TestData.enAvtaleMedAltUtfylt();
        when(avtaleRepository.findById(avtale.getId())).thenReturn(Optional.of(avtale));
        assertThatThrownBy(() -> avtaleController.godkjenn(
            avtale.getId(),
            Avtalerolle.VEILEDER,
            Instant.now().minusSeconds(60)
        )).isInstanceOf(SamtidigeEndringerException.class);
    }
}
