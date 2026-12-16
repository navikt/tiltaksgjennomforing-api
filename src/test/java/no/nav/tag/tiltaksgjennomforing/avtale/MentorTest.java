package no.nav.tag.tiltaksgjennomforing.avtale;

import no.nav.tag.tiltaksgjennomforing.avtale.transportlag.EndreAvtaleDTO;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;
import no.nav.tag.tiltaksgjennomforing.Miljø;
import no.nav.tag.tiltaksgjennomforing.autorisasjon.Tilgang;
import no.nav.tag.tiltaksgjennomforing.autorisasjon.abac.TilgangskontrollService;
import no.nav.tag.tiltaksgjennomforing.avtale.transportlag.AvtaleDTO;
import no.nav.tag.tiltaksgjennomforing.brev.PostutsendelseService;
import no.nav.tag.tiltaksgjennomforing.enhet.Innsatsgruppe;
import no.nav.tag.tiltaksgjennomforing.enhet.Norg2Client;
import no.nav.tag.tiltaksgjennomforing.enhet.Oppfølgingsstatus;
import no.nav.tag.tiltaksgjennomforing.enhet.veilarb.VeilarbService;
import no.nav.tag.tiltaksgjennomforing.exceptions.Feilkode;
import no.nav.tag.tiltaksgjennomforing.exceptions.RessursFinnesIkkeException;
import no.nav.tag.tiltaksgjennomforing.featuretoggles.FeatureToggleService;
import no.nav.tag.tiltaksgjennomforing.featuretoggles.enhet.NavEnhet;
import no.nav.tag.tiltaksgjennomforing.orgenhet.EregService;
import no.nav.tag.tiltaksgjennomforing.persondata.PersondataService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static no.nav.tag.tiltaksgjennomforing.AssertFeilkode.assertFeilkode;
import static no.nav.tag.tiltaksgjennomforing.avtale.AvtaleApiTestUtil.getForPart;
import static no.nav.tag.tiltaksgjennomforing.avtale.AvtaleApiTestUtil.jsonHarVerdi;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ActiveProfiles(Miljø.TEST)
@SpringBootTest
@AutoConfigureMockMvc
public class MentorTest {

    @Autowired
    MockMvc mockMvc;
    @MockitoBean
    private AvtaleRepository avtaleRepository;
    @Autowired
    ObjectMapper mapper;

    private final Pageable pageable = PageRequest.of(0, 100);

    @Test
    public void endreAvtaleUnderMigreringTillaterIkkeNyStartdato() {
        // GITT
        Avtale avtale = Avtale.opprett(
            new OpprettAvtale(
                TestData.etFodselsnummer(),
                TestData.etBedriftNr(),
                Tiltakstype.MENTOR
            ), Avtaleopphav.VEILEDER, TestData.enNavIdent()
        );
        EndreAvtaleDTO endring = TestData.endrePåAlleMentorFelter();

        avtale.endreAvtale(endring, Avtalerolle.VEILEDER);

        avtale.godkjennForArbeidsgiver(TestData.enArbeidsgiver(avtale).getIdentifikator());
        avtale.godkjennForDeltaker(TestData.enDeltaker(avtale).getIdentifikator());
        avtale.godkjennForMentor(TestData.enMentor(avtale).getIdentifikator());
        avtale.godkjennForVeileder(TestData.enNavIdent());

        avtale.getGjeldendeInnhold().setAvtale(avtale);
        avtale.endreAvtaleArena(EndreAvtaleArena.builder().build());

        // TODO: Disse burde ikke være nødvendig når vi har løst oppgaven med å "gjenåpne" avtaler under migrering
        avtale.setStatus(Status.PÅBEGYNT);
        avtale.opphevGodkjenningerSomVeileder();

        // NÅR
        var startDato_2_maaneder_frem = LocalDate.now().plusMonths(2);
        EndreAvtaleDTO endreAvtale = new EndreAvtaleDTO();
        endreAvtale.setStartDato(startDato_2_maaneder_frem);
        // SÅ
        assertFeilkode(
            Feilkode.KAN_IKKE_ENDRE_STARTDATO_FOR_AVTALE_ENDRET_AV_ARENA,
            () -> avtale.endreAvtale(endreAvtale, Avtalerolle.VEILEDER)
        );
    }

    @Test
    public void hentAlleAvtalerMedMuligTilgang__mentor_en_avtale() throws Exception {

        // GITT
        Avtale avtaleUsignert = TestData.enMentorAvtaleUsignert();
        Avtale avtaleSignert = TestData.enMentorAvtaleSignert();
        Mentor mentor = TestData.enMentor(avtaleSignert);

        // NÅR
        when(avtaleRepository.findAllByMentorFnr(any(), any())).thenReturn(new PageImpl<>(List.of(
            avtaleUsignert,
            avtaleSignert
        )));
        var avtalerRespons = hentAvtalerForMentor(mentor);
        var avtalerMinimal = mapper.readValue(avtalerRespons.getContentAsString(), HashMap.class);

        assertThat(((List<?>) avtalerMinimal.get("avtaler")).size()).isEqualTo(2);
        assertFalse(jsonHarVerdi(avtalerRespons.getContentAsString(), avtaleSignert.getDeltakerFnr().asString()));
        assertFalse(jsonHarVerdi(avtalerRespons.getContentAsString(), avtaleUsignert.getDeltakerFnr().asString()));
    }

    @Test
    public void deltakerFNR_skal_være_null_selv_om_mentor_har_signert() throws Exception {
        // GITT
        Avtale avtaleSignert = TestData.enMentorAvtaleSignert();
        var originalJson = mapper.valueToTree(avtaleSignert);
        var deltakerFnr = avtaleSignert.getDeltakerFnr().asString();
        Mentor mentor = TestData.enMentor(avtaleSignert);
        // NÅR
        when(avtaleRepository.findById(any())).thenReturn(Optional.of(avtaleSignert));
        var respons = hentAvtaleForMentor(mentor, avtaleSignert.getId());
        var avtaleJson = mapper.readTree(respons.getContentAsString(StandardCharsets.UTF_8));

        assertEquals(
            avtaleJson.get("deltakerFnr"),
            ((ObjectNode) originalJson.deepCopy()).putNull("deltakerFnr").get("deltakerFnr"),
            "Når vi fjerner fnr fra det opprinnelige testobjektet skal det matche responsen"
        );
        assertFalse(jsonHarVerdi(respons.getContentAsString(), deltakerFnr));
    }

    @Test
    public void om_mentor_har_tilgang_til_en_annen_mentors_avtale() {

        // GITT
        Avtale avtale = TestData.enMentorAvtaleUsignert();
        Mentor mentor = new Mentor(Fnr.generer(1956, 7, 8));
        // NÅR
        boolean hartilgang = mentor.harTilgangTilAvtale(avtale).erTillat();
        assertFalse(hartilgang);
    }

    @Test
    public void om_mentor_har_tilgang_til_en_annen_mentors_avtale_TestDataTest() {

        // GITT
        Avtale avtale = TestData.enMentorAvtaleUsignert();
        Mentor mentor = new Mentor(Fnr.generer(1956, 7, 8));
        // NÅR
        boolean hartilgang = mentor.harTilgangTilAvtale(avtale).erTillat();
        assertFalse(hartilgang);
    }

    @Test
    public void hentAlleAvtalerMedMuligTilgang__mentor_en_ikke_signert_avtale_skal_returnere_avtale_med_kun_bedrift_navn() {

        // GITT
        Avtale avtale = TestData.enMentorAvtaleUsignert();
        Mentor mentor = TestData.enMentor(avtale);
        AvtaleQueryParameter avtalePredicate = new AvtaleQueryParameter();
        // NÅR
        when(avtaleRepository.findAllByMentorFnr(any(), eq(pageable))).thenReturn(new PageImpl<>(List.of(avtale)));
        List<BegrensetAvtale> avtalerMinimal = mentor
            .hentBegrensedeAvtalerMedLesetilgang(avtaleRepository, avtalePredicate, pageable)
            .getContent();

        assertThat(avtalerMinimal).isNotEmpty();
        assertThat(avtalerMinimal.get(0).bedriftNavn()).isNotNull();
    }

    @Test
    public void endreOmMentor__må_være_en_mentor_avtale() {
        Avtale avtale = TestData.enMidlertidigLonnstilskuddAvtaleMedAltUtfylt();
        Arbeidsgiver arbeidsgiver = TestData.enArbeidsgiver(avtale);
        TilgangskontrollService tilgangskontrollService = mock(TilgangskontrollService.class);
        PersondataService persondataService = mock(PersondataService.class);
        VeilarbService veilarbService = mock(VeilarbService.class);

        Veileder veileder = new Veileder(
            avtale.getVeilederNavIdent(),
            null,
            tilgangskontrollService,
            persondataService,
            mock(Norg2Client.class),
            Set.of(new NavEnhet("4802", "Trysil")),
            TestData.INGEN_AD_GRUPPER,
            veilarbService,
            mock(FeatureToggleService.class),
            mock(EregService.class),
            mock(PostutsendelseService.class)
        );

        when(tilgangskontrollService.hentSkrivetilgang(
            veileder,
            avtale.getDeltakerFnr()
        )).thenReturn(new Tilgang.Tillat());
        when(veilarbService.hentOgSjekkOppfolgingstatus(any(Avtale.class))).thenReturn(new Oppfølgingsstatus(
            "0906",
            "Nav Oslo",
            Innsatsgruppe.TRENGER_VEILEDNING
        ));

        arbeidsgiver.godkjennAvtale(avtale);
        veileder.godkjennForVeilederOgDeltaker(TestData.enGodkjentPaVegneGrunn(), avtale);
        EndreOmMentor endreOmMentor = new EndreOmMentor("Per", "Persen", "12345678", "litt mentorering", 5.0, 500);
        assertFeilkode(Feilkode.KAN_IKKE_ENDRE_FEIL_TILTAKSTYPE, () -> veileder.endreOmMentor(endreOmMentor, avtale));
    }

    @Test
    public void endreOmMentor__setter_riktige_felter() {
        Avtale avtale = TestData.enMentorAvtaleSignert();
        Arbeidsgiver arbeidsgiver = TestData.enArbeidsgiver(avtale);
        TilgangskontrollService tilgangskontrollService = mock(TilgangskontrollService.class);
        PersondataService persondataService = mock(PersondataService.class);
        VeilarbService veilarbService = mock(VeilarbService.class);

        Veileder veileder = new Veileder(
            avtale.getVeilederNavIdent(),
            null,
            tilgangskontrollService,
            persondataService,
            mock(Norg2Client.class),
            Set.of(new NavEnhet("4802", "Trysil")),
            TestData.INGEN_AD_GRUPPER,
            veilarbService,
            mock(FeatureToggleService.class),
            mock(EregService.class),
            mock(PostutsendelseService.class)
        );

        when(tilgangskontrollService.hentSkrivetilgang(
            veileder,
            avtale.getDeltakerFnr()
        )).thenReturn(new Tilgang.Tillat());
        when(veilarbService.hentOgSjekkOppfolgingstatus(any(Avtale.class))).thenReturn(new Oppfølgingsstatus(
            "0906",
            "Nav Oslo",
            Innsatsgruppe.TRENGER_VEILEDNING
        ));

        arbeidsgiver.godkjennAvtale(avtale);
        veileder.godkjennForVeilederOgDeltaker(TestData.enGodkjentPaVegneGrunn(), avtale);

        assertThat(avtale.getGjeldendeInnhold().getInnholdType()).isEqualTo(AvtaleInnholdType.INNGÅ);
        EndreOmMentor endreOmMentor = new EndreOmMentor("Per", "Persen", "12345678", "litt mentorering", 5.0, 500);
        veileder.endreOmMentor(endreOmMentor, avtale);
        assertThat(avtale.getGjeldendeInnhold().getMentorFornavn()).isEqualTo("Per");
        assertThat(avtale.getGjeldendeInnhold().getMentorEtternavn()).isEqualTo("Persen");
        assertThat(avtale.getGjeldendeInnhold().getMentorTlf()).isEqualTo("12345678");
        assertThat(avtale.getGjeldendeInnhold().getMentorOppgaver()).isEqualTo("litt mentorering");
        assertThat(avtale.getGjeldendeInnhold().getMentorAntallTimer()).isEqualTo(5);
        assertThat(avtale.getGjeldendeInnhold().getMentorTimelonn()).isEqualTo(500);
        assertThat(avtale.getGjeldendeInnhold().getInnholdType()).isEqualTo(AvtaleInnholdType.ENDRE_OM_MENTOR);
    }

    @Test
    public void endreOmMentor__avtale_må_være_inngått() {
        Avtale avtale = TestData.enMentorAvtaleSignert();
        Arbeidsgiver arbeidsgiver = TestData.enArbeidsgiver(avtale);
        TilgangskontrollService tilgangskontrollService = mock(TilgangskontrollService.class);
        PersondataService persondataService = mock(PersondataService.class);

        Veileder veileder = new Veileder(
            avtale.getVeilederNavIdent(),
            null,
            tilgangskontrollService,
            persondataService,
            mock(Norg2Client.class),
            Set.of(new NavEnhet("4802", "Trysil")),
            TestData.INGEN_AD_GRUPPER,
            mock(VeilarbService.class),
            mock(FeatureToggleService.class),
            mock(EregService.class),
            mock(PostutsendelseService.class)
        );

        when(tilgangskontrollService.hentSkrivetilgang(
            veileder,
            avtale.getDeltakerFnr()
        )).thenReturn(new Tilgang.Tillat());

        arbeidsgiver.godkjennAvtale(avtale);
        assertThat(avtale.erAvtaleInngått()).isFalse();
        assertFeilkode(
            Feilkode.KAN_IKKE_ENDRE_OM_MENTOR_IKKE_INNGAATT_AVTALE,
            () -> veileder.endreOmMentor(
                new EndreOmMentor("Per", "Persen", "12345678", "litt mentorering", 5.0, 500),
                avtale
            )
        );
    }

    @Test
    public void mentor_skal_ikke_se_mentoravtaler_opprettet_av_arena_som_ikke_er_fylt_ut() {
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
        Mentor mentor = TestData.enMentor(ingentingFyltUt);
        AvtaleQueryParameter avtalePredicate = new AvtaleQueryParameter();

        // Enkeltoppslag
        when(avtaleRepository.findById(eq(ingentingFyltUt.getId())))
            .thenReturn(Optional.of(ingentingFyltUt));
        when(avtaleRepository.findById(eq(altFyltUtUtenomFamilieTilknytning.getId())))
            .thenReturn(Optional.of(altFyltUtUtenomFamilieTilknytning));
        assertThrows(
            RessursFinnesIkkeException.class,
            () -> mentor.hentAvtale(avtaleRepository, ingentingFyltUt.getId())
        );
        mentor.godkjennAvtale(altFyltUtUtenomFamilieTilknytning);

        var altFyltUtUtenomFamilieTilknytningOgUtenDeltakerFnr = new AvtaleDTO(altFyltUtUtenomFamilieTilknytning)
            .toBuilder().deltakerFnr(null).build();
        assertEquals(
            altFyltUtUtenomFamilieTilknytningOgUtenDeltakerFnr,
            mentor.hentAvtale(avtaleRepository, altFyltUtUtenomFamilieTilknytning.getId())
        );

        // Listeoppslag
        when(avtaleRepository.findAllByMentorFnr(any(), eq(pageable))).thenReturn(new PageImpl<>(List.of(
            ingentingFyltUt,
            altFyltUtUtenomFamilieTilknytning
        )));
        List<BegrensetAvtale> avtalerMinimal = mentor
            .hentBegrensedeAvtalerMedLesetilgang(avtaleRepository, avtalePredicate, pageable)
            .getContent();

        assertThat(avtalerMinimal).hasSize(1);
        assertThat(avtalerMinimal.getFirst().id()).isEqualTo(altFyltUtUtenomFamilieTilknytning.getId());
    }

    @Test
    public void arbeidsgiver_og_deltaker_kan_godkjenne_før_mentor_signerer_men_ikke_veileder() {
        Avtale avtale = TestData.enMentorAvtaleUsignert();

        avtale.godkjennForArbeidsgiver(TestData.enArbeidsgiver(avtale).getIdentifikator());
        avtale.godkjennForDeltaker(TestData.enDeltaker(avtale).getIdentifikator());

        assertThat(avtale.erGodkjentAvArbeidsgiver()).isTrue();
        assertThat(avtale.erGodkjentAvDeltaker()).isTrue();
        assertFeilkode(
            Feilkode.MENTOR_MÅ_SIGNERE_TAUSHETSERKLÆRING,
            () -> avtale.godkjennForVeileder(TestData.enNavIdent())
        );
    }

    private MockHttpServletResponse hentAvtalerForMentor(Mentor mentor) throws Exception {
        return getForPart(mockMvc, mentor, "/avtaler");
    }

    private MockHttpServletResponse hentAvtaleForMentor(Mentor mentor, UUID avtaleId) throws Exception {
        return getForPart(mockMvc, mentor, "/avtaler/" + avtaleId);
    }

}
