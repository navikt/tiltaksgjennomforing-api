package no.nav.tag.tiltaksgjennomforing.avtale.transportlag;

import lombok.experimental.FieldNameConstants;
import no.nav.tag.tiltaksgjennomforing.avtale.AvtaleInnhold;
import no.nav.tag.tiltaksgjennomforing.avtale.Inkluderingstilskuddsutgift;
import no.nav.tag.tiltaksgjennomforing.avtale.InkluderingstilskuddsutgiftType;
import no.nav.tag.tiltaksgjennomforing.avtale.TilskuddPeriode;
import no.nav.tag.tiltaksgjennomforing.utils.Utils;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@FieldNameConstants
public record InkluderingstilskuddsutgiftDTO(
    UUID id,
    String navn,
    Integer beløp,
    String beskrivelse,
    InkluderingstilskuddsutgiftType type,
    LocalDate startdato,
    LocalDate sluttdato
) {

    public InkluderingstilskuddsutgiftDTO(Inkluderingstilskuddsutgift dbEntitet) {
        this(
            dbEntitet.getId(),
            dbEntitet.getNavn(),
            dbEntitet.getBeløp(),
            dbEntitet.getBeskrivelse(),
            dbEntitet.getType(),
            Optional.ofNullable(dbEntitet.getTilskuddperiode()).map(TilskuddPeriode::getStartDato).orElse(null),
            Optional.ofNullable(dbEntitet.getTilskuddperiode()).map(TilskuddPeriode::getSluttDato).orElse(null)
        );
    }

    public boolean harId() {
        return Objects.nonNull(id);
    }

    public boolean harMangler(boolean toggle) {
        if (toggle) {
            return Utils.erNoenTomme(
                this.navn,
                this.beskrivelse,
                this.beløp,
                this.type,
                this.startdato,
                this.sluttdato
            );
        }
        return Utils.erNoenTomme(this.beløp, this.type);
    }

    public static List<InkluderingstilskuddsutgiftDTO> map(AvtaleInnhold dbEntity) {
        return map(dbEntity.getInkluderingstilskuddsutgift());
    }

    public static List<InkluderingstilskuddsutgiftDTO> map(List<Inkluderingstilskuddsutgift> utgifter) {
        return utgifter.stream().map(InkluderingstilskuddsutgiftDTO::new).toList();
    }
}
