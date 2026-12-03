package no.nav.tag.tiltaksgjennomforing.varsel;

import no.nav.tag.tiltaksgjennomforing.Miljø;
import no.nav.tag.tiltaksgjennomforing.avtale.Arbeidsgiver;
import no.nav.tag.tiltaksgjennomforing.avtale.Avtale;
import no.nav.tag.tiltaksgjennomforing.avtale.AvtaleRepository;
import no.nav.tag.tiltaksgjennomforing.avtale.Avtalerolle;
import no.nav.tag.tiltaksgjennomforing.avtale.Deltaker;
import no.nav.tag.tiltaksgjennomforing.avtale.HendelseType;
import no.nav.tag.tiltaksgjennomforing.avtale.RefusjonKontaktperson;
import no.nav.tag.tiltaksgjennomforing.avtale.TestData;
import no.nav.tag.tiltaksgjennomforing.avtale.Tiltakstype;
import no.nav.tag.tiltaksgjennomforing.featuretoggles.FakeUnleash;
import no.nav.tag.tiltaksgjennomforing.infrastruktur.kafka.Topics;
import no.nav.tag.tiltaksgjennomforing.varsel.kafka.SmsProducer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import tools.jackson.core.JacksonException;

import java.time.LocalDate;
import java.util.UUID;

import static no.nav.tag.tiltaksgjennomforing.featuretoggles.FeatureToggle.SMS_TIL_MOBILNUMMER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@SpringBootTest(properties = {"tiltaksgjennomforing.kafka.enabled=true", "tiltaksgjennomforing.mentor-tilskuddsperioder.enabled=false"})
@DirtiesContext
@ActiveProfiles(Miljø.TEST)
@EmbeddedKafka(partitions = 1, topics = {Topics.TILTAK_SMS })
class LagSmsFraAvtaleHendelseTest {
    @Autowired
    SmsRepository smsRepository;
    @Autowired
    AvtaleRepository avtaleRepository;
    @MockitoSpyBean
    SmsProducer smsProducer;
    @Autowired
    FakeUnleash fakeUnleash;

    private static final String SELVBETJENINGSONE_VARSELTEKST = "Du har mottatt et nytt varsel på https://arbeidsgiver.nav.no/tiltaksgjennomforing";
    private static final String FAGSYSTEMSONE_VARSELTEKST = "Du har mottatt et nytt varsel på https://tiltaksgjennomforing.intern.nav.no/tiltaksgjennomforing";

    @BeforeEach
    public void setup() {
        fakeUnleash.enable(SMS_TIL_MOBILNUMMER.getToggleNavn());
    }

    @AfterEach
    public void tearDown() {
        fakeUnleash.disable(SMS_TIL_MOBILNUMMER.getToggleNavn());
    }

    @Test
    void avtaleDeltMedAvtalepart__skal_opprette_sms_til_riktig_mottaker() throws JacksonException {
        Avtale avtale = TestData.enAvtaleMedAltUtfylt();
        avtale.getGjeldendeInnhold().setArbeidsgiverTlf("41234567");
        avtale.getGjeldendeInnhold().setDeltakerTlf("42234567");
        avtale.getGjeldendeInnhold().setMentorTlf("42234200");
        avtale.delMedAvtalepart(Avtalerolle.ARBEIDSGIVER);
        avtale = avtaleRepository.save(avtale);
        assertSmsOpprettetOgSendt(HendelseType.DELT_MED_ARBEIDSGIVER, avtale.getId(), avtale.getGjeldendeInnhold().getArbeidsgiverTlf(), SELVBETJENINGSONE_VARSELTEKST);
        avtale.delMedAvtalepart(Avtalerolle.DELTAKER);
        avtale = avtaleRepository.save(avtale);
        assertSmsOpprettetOgSendt(HendelseType.DELT_MED_DELTAKER, avtale.getId(), avtale.getGjeldendeInnhold().getDeltakerTlf(), SELVBETJENINGSONE_VARSELTEKST);
        avtale.delMedAvtalepart(Avtalerolle.MENTOR);
        avtale = avtaleRepository.save(avtale);
        assertSmsOpprettetOgSendt(HendelseType.DELT_MED_MENTOR, avtale.getId(), avtale.getGjeldendeInnhold().getMentorTlf(), SELVBETJENINGSONE_VARSELTEKST);
    }

    @Test
    void avtaleGodkjent() throws JacksonException {
        Avtale avtale = TestData.enAvtaleMedAltUtfylt();
        Arbeidsgiver arbeidsgiver = TestData.enArbeidsgiver(avtale);
        Deltaker deltaker = TestData.enDeltaker(avtale);
        arbeidsgiver.godkjennAvtale(avtale);
        avtale = avtaleRepository.save(avtale);
        assertSmsOpprettetOgSendt(HendelseType.GODKJENT_AV_ARBEIDSGIVER, avtale.getId(), avtale.getGjeldendeInnhold().getVeilederTlf(), FAGSYSTEMSONE_VARSELTEKST);
        deltaker.godkjennAvtale(avtale);
        avtale = avtaleRepository.save(avtale);
        assertSmsOpprettetOgSendt(HendelseType.GODKJENT_AV_DELTAKER, avtale.getId(), avtale.getGjeldendeInnhold().getVeilederTlf(), FAGSYSTEMSONE_VARSELTEKST);
    }

    @Test
    void refusjon_mentor_klar_revarsel_skal_ikke_sende_sms() throws JacksonException {
        Avtale avtale = TestData.enMentorAvtaleUsignert();
        avtale.getGjeldendeInnhold().setArbeidsgiverTlf("41234567");
        avtale.refusjonRevarsel(LocalDate.of(2026, 12, 15));
        avtaleRepository.save(avtale);

        assertThat(smsRepository.findAll())
                .filteredOn(sms -> sms.getAvtaleId().equals(avtale.getId())
                        && sms.getHendelseType() == HendelseType.REFUSJON_KLAR_REVARSEL)
                .isEmpty();
        verify(smsProducer, never()).sendSmsVarselMeldingTilKafka(argThat(sms ->
                sms.getAvtaleId().equals(avtale.getId())
                        && sms.getHendelseType() == HendelseType.REFUSJON_KLAR_REVARSEL));
    }

    @ParameterizedTest
    @CsvSource({
            "SOMMERJOBB, sommerjobb",
            "MIDLERTIDIG_LONNSTILSKUDD, midlertidig lønnstilskudd",
            "VARIG_LONNSTILSKUDD, varig lønnstilskudd",
            "FIREARIG_LONNSTILSKUDD, fireårig lønnstilskudd for unge",
            "INKLUDERINGSTILSKUDD, inkluderingstilskudd"
    })
    void refusjon_med_manuell_utfylling_skal_sende_revarsel(Tiltakstype tiltakstype, String tiltakNavn) throws JacksonException {
        Avtale avtale = TestData.enAvtaleOpprettetAvArbeidsgiver(tiltakstype);
        avtale.getGjeldendeInnhold().setArbeidsgiverTlf("41234567");
        LocalDate fristForGodkjenning = LocalDate.of(2026, 12, 15);
        avtale.refusjonRevarsel(fristForGodkjenning);
        avtaleRepository.save(avtale);

        String meldingstekst = String.format("Fristen nærmer seg for å søke om refusjon for tilskudd til %s for avtale med nr: %s. Frist for å søke er %s. Søk om refusjon her: https://tiltak-refusjon.nav.no. Hilsen Nav.", tiltakNavn, avtale.getAvtaleNr(), fristForGodkjenning);
        assertSmsOpprettetOgSendt(HendelseType.REFUSJON_KLAR_REVARSEL, avtale.getId(), avtale.getGjeldendeInnhold().getArbeidsgiverTlf(), meldingstekst);
    }

    @Test
    void refusjon_arbeidstrening_klar_revarsel() throws JacksonException {
        Avtale avtale = TestData.enArbeidstreningAvtale();
        avtale.getGjeldendeInnhold().setArbeidsgiverTlf("41234567");
        LocalDate fristForGodkjenning = LocalDate.of(2022,04,05);
        // I et reelt scenario kan ikke refusjonRevarsel bli kalt uten at avtalen er godkjent av alle parter+beslutter ++
        avtale.refusjonRevarsel(fristForGodkjenning);
        avtaleRepository.save(avtale);
        String meldingstekst = String.format("Fristen nærmer seg for å søke om refusjon for tilskudd til arbeidstrening for avtale med nr: %s. Frist for å søke er %s. Søk om refusjon her: https://tiltak-refusjon.nav.no. Hilsen Nav.", avtale.getAvtaleNr(), fristForGodkjenning);
        assertSmsIkkeOpprettetEllerSendt(HendelseType.REFUSJON_KLAR_REVARSEL, avtale.getId(), avtale.getGjeldendeInnhold().getArbeidsgiverTlf(), meldingstekst);
    }

    @ParameterizedTest
    @EnumSource(value = Tiltakstype.class, names = {
            "SOMMERJOBB", "MIDLERTIDIG_LONNSTILSKUDD", "VARIG_LONNSTILSKUDD",
            "FIREARIG_LONNSTILSKUDD", "INKLUDERINGSTILSKUDD"
    })
    void refusjon_med_manuell_utfylling_skal_varsle_om_forlenget_frist(Tiltakstype tiltakstype) throws JacksonException {
        Avtale avtale = TestData.enAvtaleOpprettetAvArbeidsgiver(tiltakstype);
        avtale.getGjeldendeInnhold().setArbeidsgiverTlf("41234567");
        avtale.refusjonFristForlenget();
        avtaleRepository.save(avtale);

        String meldingstekst = String.format("Fristen for å godkjenne refusjon for avtale med nr: %s har blitt forlenget. Du kan sjekke fristen og søke om refusjon her: https://tiltak-refusjon.nav.no. Hilsen Nav.", avtale.getAvtaleNr());
        assertSmsOpprettetOgSendt(HendelseType.REFUSJON_FRIST_FORLENGET, avtale.getId(), avtale.getGjeldendeInnhold().getArbeidsgiverTlf(), meldingstekst);
    }

    @Test
    void refusjon_mentor_frist_forlenget() throws JacksonException {
        // Mentor-refusjoner har automatisk innsending og behøver derfor ikke sms-varsler.
        Avtale avtale = TestData.enMentorAvtaleUsignert();
        avtale.getGjeldendeInnhold().setArbeidsgiverTlf("41234567");
        // I et reelt scenario kan ikke refusjonFristForlenget bli kalt uten at avtalen er godkjent av alle parter+beslutter ++
        avtale.refusjonFristForlenget();
        avtaleRepository.save(avtale);
        String meldingstekst = String.format("Fristen for å godkjenne refusjon for avtale med nr: %s har blitt forlenget. Du kan sjekke fristen og søke om refusjon her: https://tiltak-refusjon.nav.no. Hilsen Nav.", avtale.getAvtaleNr());
        assertSmsIkkeOpprettetEllerSendt(HendelseType.REFUSJON_FRIST_FORLENGET, avtale.getId(), avtale.getGjeldendeInnhold().getArbeidsgiverTlf(), meldingstekst);
    }

    @Test
    void refusjon_arbeidstrening_frist_forlenget() throws JacksonException {
        Avtale avtale = TestData.enArbeidstreningAvtale();
        avtale.getGjeldendeInnhold().setArbeidsgiverTlf("41234567");
        // I et reelt scenario kan ikke refusjonFristForlenget bli kalt uten at avtalen er godkjent av alle parter+beslutter ++
        avtale.refusjonFristForlenget();
        avtaleRepository.save(avtale);
        String meldingstekst = String.format("Fristen for å godkjenne refusjon for avtale med nr: %s har blitt forlenget. Du kan sjekke fristen og søke om refusjon her: https://tiltak-refusjon.nav.no. Hilsen Nav.", avtale.getAvtaleNr());
        assertSmsIkkeOpprettetEllerSendt(HendelseType.REFUSJON_FRIST_FORLENGET, avtale.getId(), avtale.getGjeldendeInnhold().getArbeidsgiverTlf(), meldingstekst);
    }

    @ParameterizedTest
    @EnumSource(Tiltakstype.class)
    void korrigert_refusjon_skal_varsles_for_alle_tiltakstyper(Tiltakstype tiltakstype) throws JacksonException {
        Avtale avtale = TestData.enAvtaleOpprettetAvArbeidsgiver(tiltakstype);
        avtale.getGjeldendeInnhold().setArbeidsgiverTlf("41234567");
        avtale.refusjonKorrigert();
        avtaleRepository.save(avtale);

        String meldingstekst = String.format("Tidligere innsendt refusjon på avtale med nr %d er korrigert. Se detaljer her: https://tiltak-refusjon.nav.no. Hilsen Nav.", avtale.getAvtaleNr());
        assertSmsOpprettetOgSendt(HendelseType.REFUSJON_KORRIGERT, avtale.getId(), avtale.getGjeldendeInnhold().getArbeidsgiverTlf(), meldingstekst);
    }

    @Test
    void refusjonKorrigertKontaktperson__begge_skal_få_sms() throws JacksonException {
        Avtale avtale = TestData.enSommerjobbAvtale();
        avtale.getGjeldendeInnhold().setArbeidsgiverTlf("41234567");
        RefusjonKontaktperson refusjonKontaktperson = new RefusjonKontaktperson("Per", "Persen", "49876543", true);
        avtale.getGjeldendeInnhold().setRefusjonKontaktperson(refusjonKontaktperson);
        // I et reelt scenario kan ikke refusjonKorrigert bli kalt uten at avtalen er godkjent av alle parter+beslutter ++
        avtale.refusjonKorrigert();
        avtaleRepository.save(avtale);
        String meldingstekst = String.format("Tidligere innsendt refusjon på avtale med nr %d er korrigert. Se detaljer her: https://tiltak-refusjon.nav.no. Hilsen Nav.", avtale.getAvtaleNr());
        assertSmsOpprettetOgSendt(HendelseType.REFUSJON_KORRIGERT, avtale.getId(), avtale.getGjeldendeInnhold().getArbeidsgiverTlf(), meldingstekst);
        assertSmsOpprettetOgSendt(HendelseType.REFUSJON_KORRIGERT, avtale.getId(), avtale.getGjeldendeInnhold().getRefusjonKontaktperson().getRefusjonKontaktpersonTlf(), meldingstekst);
    }

    @Test
    void refusjonKorrigertKontaktperson__bare_kontaktperson_skal_få_sms() throws JacksonException {
        Avtale avtale = TestData.enSommerjobbAvtale();
        avtale.getGjeldendeInnhold().setArbeidsgiverTlf("41234567");
        RefusjonKontaktperson refusjonKontaktperson = new RefusjonKontaktperson("Per", "Persen", "49876543", false);
        avtale.getGjeldendeInnhold().setRefusjonKontaktperson(refusjonKontaktperson);
        // I et reelt scenario kan ikke refusjonKorrigert bli kalt uten at avtalen er godkjent av alle parter+beslutter ++
        avtale.refusjonKorrigert();
        avtaleRepository.save(avtale);
        String meldingstekst = String.format("Tidligere innsendt refusjon på avtale med nr %d er korrigert. Se detaljer her: https://tiltak-refusjon.nav.no. Hilsen Nav.", avtale.getAvtaleNr());
        assertSmsIkkeOpprettetEllerSendt(HendelseType.REFUSJON_KORRIGERT, avtale.getId(), avtale.getGjeldendeInnhold().getArbeidsgiverTlf(), meldingstekst);
        assertSmsOpprettetOgSendt(HendelseType.REFUSJON_KORRIGERT, avtale.getId(), avtale.getGjeldendeInnhold().getRefusjonKontaktperson().getRefusjonKontaktpersonTlf(), meldingstekst);
    }

    private void assertSmsOpprettetOgSendt(HendelseType hendelseType, UUID avtaleId, String telefonnummer, String meldingstekst) throws JacksonException {
        assertThat(smsRepository.findAll())
                .filteredOn(sms -> sms.getHendelseType() == hendelseType
                        && sms.getAvtaleId().equals(avtaleId)
                        && sms.getTelefonnummer().equals(telefonnummer)
                        && sms.getMeldingstekst().equals(meldingstekst))
                .hasSize(1);
        verify(smsProducer).sendSmsVarselMeldingTilKafka(argThat((Sms sms) ->
                sms.getAvtaleId().equals(avtaleId)
                && sms.getHendelseType().equals(hendelseType)
                && sms.getTelefonnummer().equals(telefonnummer)
                && sms.getMeldingstekst().equals(meldingstekst)));
    }

    private void assertSmsIkkeOpprettetEllerSendt(HendelseType hendelseType, UUID avtaleId, String telefonnummer, String meldingstekst) throws JacksonException {
        assertThat(smsRepository.findAll())
                .filteredOn(sms -> sms.getHendelseType() == hendelseType
                        && sms.getAvtaleId().equals(avtaleId)
                        && sms.getTelefonnummer().equals(telefonnummer)
                        && sms.getMeldingstekst().equals(meldingstekst))
                .hasSize(0);
        verify(smsProducer, never()).sendSmsVarselMeldingTilKafka(argThat((Sms sms) ->
                sms.getAvtaleId().equals(avtaleId)
                        && sms.getHendelseType().equals(hendelseType)
                        && sms.getTelefonnummer().equals(telefonnummer)
                        && sms.getMeldingstekst().equals(meldingstekst)));
    }
}
