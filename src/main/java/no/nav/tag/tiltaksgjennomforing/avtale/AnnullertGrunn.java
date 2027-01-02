package no.nav.tag.tiltaksgjennomforing.avtale;

import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import no.nav.tag.tiltaksgjennomforing.avtale.transportlag.AnnullertGrunnDTO;
import no.nav.tag.tiltaksgjennomforing.utils.Utils;

@Getter
@EqualsAndHashCode(of = "verdi")
@AllArgsConstructor(staticName = "av")
public class AnnullertGrunn {
    private static final String FEILREGISTRERING_VERDI = "Feilregistrering";
    private static final String BEGYNT_I_ARBEID_VERDI  = "Begynt i arbeid";
    private static final String FÅTT_TILBUD_OM_ANNET_TILTAK_VERDI = "Fått tilbud om annet tiltak";
    private static final String SYK_VERDI = "Syk";
    private static final String IKKE_MØTT_VERDI = "Ikke møtt";
    private static final String UTLØPT_VERDI = "Utløpt";
    private static final String ANNULLERT_I_ARENA_VERDI = "Avtalen er ikke aktiv i Arena";
    private static final String FINNES_IKKE_I_ARENA_VERDI = "Avtalen finnes ikke i Arena";

    public static final AnnullertGrunn FEILREGISTRERING = AnnullertGrunn.av(FEILREGISTRERING_VERDI);
    public static final AnnullertGrunn BEGYNT_I_ARBEID = AnnullertGrunn.av(BEGYNT_I_ARBEID_VERDI);
    public static final AnnullertGrunn FÅTT_TILBUD_OM_ANNET_TILTAK = AnnullertGrunn.av(FÅTT_TILBUD_OM_ANNET_TILTAK_VERDI);
    public static final AnnullertGrunn SYK = AnnullertGrunn.av(SYK_VERDI);
    public static final AnnullertGrunn IKKE_MØTT = AnnullertGrunn.av(IKKE_MØTT_VERDI);
    public static final AnnullertGrunn UTLØPT = AnnullertGrunn.av(UTLØPT_VERDI);
    public static final AnnullertGrunn ANNULLERT_I_ARENA = AnnullertGrunn.av(ANNULLERT_I_ARENA_VERDI);
    public static final AnnullertGrunn FINNES_IKKE_I_ARENA = AnnullertGrunn.av(FINNES_IKKE_I_ARENA_VERDI);

    private final String verdi;

    public boolean erTom() {
        return Utils.erTom(verdi);
    }

    public boolean skalFeilregistreres() {
        return switch (this.verdi) {
            case FEILREGISTRERING_VERDI, UTLØPT_VERDI -> true;
            case null -> false;
            default -> false;
        };
    }

    public boolean erAnnetGrunn() {
        return switch (this.verdi) {
            case FEILREGISTRERING_VERDI, BEGYNT_I_ARBEID_VERDI, FÅTT_TILBUD_OM_ANNET_TILTAK_VERDI, SYK_VERDI,
                 IKKE_MØTT_VERDI, UTLØPT_VERDI,
                 ANNULLERT_I_ARENA_VERDI, FINNES_IKKE_I_ARENA_VERDI -> false;
            case null -> false;
            default -> true;
        };
    }

    public String getVerdiUtenFritekst() {
        return this.erAnnetGrunn() ? "Annet" : verdi;
    }

    public static AnnullertGrunn map(AnnullertGrunnDTO annullertInfo) {
        return AnnullertGrunn.av(annullertInfo.getAnnullertGrunn());
    }

    public static AnnullertGrunn tom() {
        return AnnullertGrunn.av(null);
    }
}
