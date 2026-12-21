package no.nav.tag.tiltaksgjennomforing.avtale.transportlag;

import lombok.Value;
import no.nav.tag.tiltaksgjennomforing.utils.Utils;

@Value
public class AnnullertGrunnDTO {
    String annullertGrunn;

    public boolean erTom() {
        return Utils.erTom(annullertGrunn);
    }
}
