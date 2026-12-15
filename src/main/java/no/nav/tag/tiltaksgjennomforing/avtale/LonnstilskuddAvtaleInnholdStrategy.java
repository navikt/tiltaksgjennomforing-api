package no.nav.tag.tiltaksgjennomforing.avtale;

import no.bekk.bekkopen.banking.KidnummerValidator;
import no.nav.tag.tiltaksgjennomforing.avtale.transportlag.EndreAvtaleDTO;
import no.nav.tag.tiltaksgjennomforing.exceptions.Feilkode;
import no.nav.tag.tiltaksgjennomforing.exceptions.FeilkodeException;
import no.nav.tag.tiltaksgjennomforing.tilskuddsperiode.beregning.EndreTilskuddsberegning;
import no.nav.tag.tiltaksgjennomforing.tilskuddsperiode.beregning.GenerellLonnstilskuddAvtaleBeregningStrategy;
import no.nav.tag.tiltaksgjennomforing.utils.Utils;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

public class LonnstilskuddAvtaleInnholdStrategy<T extends GenerellLonnstilskuddAvtaleBeregningStrategy> extends BaseAvtaleInnholdStrategy {
    private static final Double MAX_OTP_SATS = 0.3;
    private static final Double MIN_OTP_SATS = 0.0;

    protected T beregningStrategy;

    public LonnstilskuddAvtaleInnholdStrategy(AvtaleInnhold avtaleInnhold, T beregningStrategy) {
        super(avtaleInnhold);
        this.beregningStrategy = beregningStrategy;
    }

    @Override
    public void endre(EndreAvtaleDTO nyAvtale) {
        if (nyAvtale.getOtpSats() != null && (nyAvtale.getOtpSats() > MAX_OTP_SATS || nyAvtale.getOtpSats() < MIN_OTP_SATS)) {
            throw new FeilkodeException(Feilkode.FEIL_OTP_SATS);
        }
        if (nyAvtale.getArbeidsgiverKid() != null && !KidnummerValidator.isValid(nyAvtale.getArbeidsgiverKid())) {
            throw new FeilkodeException(Feilkode.FEIL_KID_NUMMER);
        }

        avtaleInnhold.setArbeidsgiverKontonummer(nyAvtale.getArbeidsgiverKontonummer());
        avtaleInnhold.setArbeidsgiverKid(nyAvtale.getArbeidsgiverKid());
        avtaleInnhold.setManedslonn(nyAvtale.getManedslonn());
        avtaleInnhold.setFeriepengesats(nyAvtale.getFeriepengesats());
        avtaleInnhold.setArbeidsgiveravgift(nyAvtale.getArbeidsgiveravgift());
        avtaleInnhold.setHarFamilietilknytning(nyAvtale.getHarFamilietilknytning());
        avtaleInnhold.setFamilietilknytningForklaring(nyAvtale.getFamilietilknytningForklaring());
        avtaleInnhold.setStillingstype(nyAvtale.getStillingstype());
        avtaleInnhold.setStillingstittel(nyAvtale.getStillingstittel());
        avtaleInnhold.setStillingStyrk08(nyAvtale.getStillingStyrk08());
        avtaleInnhold.setStillingKonseptId(nyAvtale.getStillingKonseptId());
        avtaleInnhold.setOtpSats(nyAvtale.getOtpSats());
        avtaleInnhold.setRefusjonKontaktperson(nyAvtale.getRefusjonKontaktperson());
        super.endre(nyAvtale);
        beregningStrategy.reberegnTotal();
    }

    @Override
    public void endreTilskuddsberegning(EndreTilskuddsberegning endreTilskuddsberegning) {
        avtaleInnhold.setArbeidsgiveravgift(endreTilskuddsberegning.getArbeidsgiveravgift());
        avtaleInnhold.setOtpSats(endreTilskuddsberegning.getOtpSats());
        avtaleInnhold.setManedslonn(endreTilskuddsberegning.getManedslonn());
        avtaleInnhold.setFeriepengesats(endreTilskuddsberegning.getFeriepengesats());
        beregningStrategy.reberegnTotal();
    }

    @Override
    public Map<String, Object> alleFelterSomMåFyllesUt() {
        HashMap<String, Object> alleFelter = new HashMap<>();
        alleFelter.putAll(super.alleFelterSomMåFyllesUt());
        alleFelter.put(AvtaleInnhold.Fields.stillingstittel, avtaleInnhold.getStillingstittel());
        alleFelter.put(AvtaleInnhold.Fields.stillingprosent, avtaleInnhold.getStillingprosent());
        alleFelter.put(AvtaleInnhold.Fields.arbeidsoppgaver, avtaleInnhold.getArbeidsoppgaver());
        alleFelter.put(AvtaleInnhold.Fields.arbeidsgiverKontonummer, avtaleInnhold.getArbeidsgiverKontonummer());
        alleFelter.put(AvtaleInnhold.Fields.manedslonn, avtaleInnhold.getManedslonn());
        alleFelter.put(AvtaleInnhold.Fields.feriepengesats, avtaleInnhold.getFeriepengesats());
        alleFelter.put(AvtaleInnhold.Fields.otpSats, avtaleInnhold.getOtpSats());
        alleFelter.put(AvtaleInnhold.Fields.arbeidsgiveravgift, avtaleInnhold.getArbeidsgiveravgift());
        alleFelter.put(AvtaleInnhold.Fields.harFamilietilknytning, avtaleInnhold.getHarFamilietilknytning());
        alleFelter.put(AvtaleInnhold.Fields.stillingstype, avtaleInnhold.getStillingstype());
        alleFelter.put(AvtaleInnhold.Fields.antallDagerPerUke, avtaleInnhold.getAntallDagerPerUke());
        if (avtaleInnhold.getHarFamilietilknytning() != null && avtaleInnhold.getHarFamilietilknytning()) {
            alleFelter.put(AvtaleInnhold.Fields.familietilknytningForklaring, avtaleInnhold.getFamilietilknytningForklaring());
        }
        return alleFelter;
    }

    @Override
    public void endreSluttDato(LocalDate nySluttDato) {
        super.endreSluttDato(nySluttDato);
        beregningStrategy.reberegnTotal();
    }

    @Override
    public void sjekkOmAltErKlarTilGodkjenning(Avtalerolle rolle) {
        if (Utils.erNoenTomme(
            avtaleInnhold.getSumLonnstilskudd(),
            avtaleInnhold.getLonnstilskuddProsent(),
            avtaleInnhold.getAvtale().getTilskuddPeriode()
        )) {
            throw new FeilkodeException(Feilkode.MANGLER_BEREGNING);
        }
    }
}
