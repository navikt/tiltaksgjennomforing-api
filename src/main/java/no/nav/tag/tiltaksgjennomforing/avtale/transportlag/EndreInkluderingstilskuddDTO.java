package no.nav.tag.tiltaksgjennomforing.avtale.transportlag;

import lombok.Getter;
import lombok.Setter;
import no.nav.tag.tiltaksgjennomforing.avtale.Inkluderingstilskuddsutgift;
import no.nav.tag.tiltaksgjennomforing.utils.Utils;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Getter
@Setter
public class EndreInkluderingstilskuddDTO {
    List<InkluderingstilskuddsutgiftDTO> inkluderingstilskuddsutgift = new ArrayList<>();

    public boolean erTom() {
        return inkluderingstilskuddsutgift.isEmpty();
    }

    public boolean harMangler(boolean toggle) {
        if (toggle) {
            return inkluderingstilskuddsutgift.stream()
                .anyMatch(i -> Utils.erNoenTomme(
                    i.navn(),
                    i.beskrivelse(),
                    i.beløp(),
                    i.type(),
                    i.startdato(),
                    i.sluttdato()
                ));
        }
        return inkluderingstilskuddsutgift.stream().anyMatch(i -> Utils.erNoenTomme(i.beløp(), i.type()));
    }

    public List<Inkluderingstilskuddsutgift> getNyeUtgifter() {
        return inkluderingstilskuddsutgift
            .stream()
            .filter(utgift -> Objects.isNull(utgift.id()))
            .map(Inkluderingstilskuddsutgift::new)
            .toList();
    }

    public List<Inkluderingstilskuddsutgift> getFjernetUtgifter(List<Inkluderingstilskuddsutgift> gjeldendeUtgifter) {
        Set<UUID> ider = inkluderingstilskuddsutgift.stream().map(InkluderingstilskuddsutgiftDTO::id).filter(Objects::nonNull).collect(Collectors.toSet());
        return gjeldendeUtgifter
            .stream()
            .filter(utgift -> !ider.contains(utgift.getId()) || Optional.ofNullable(utgift.getTilskuddperiode()).filter(tp -> tp.getStatus().erAvslatt()).isPresent())
            .toList();
    }

    public boolean harUkjenteUtgifter(List<Inkluderingstilskuddsutgift> gjeldendeUtgifter) {
        Set<UUID> gjeldendeIder = gjeldendeUtgifter.stream().map(Inkluderingstilskuddsutgift::getId).collect(Collectors.toSet());
        return inkluderingstilskuddsutgift.stream()
            .map(InkluderingstilskuddsutgiftDTO::id)
            .filter(Objects::nonNull)
            .anyMatch(id -> !gjeldendeIder.contains(id));
    }
}
