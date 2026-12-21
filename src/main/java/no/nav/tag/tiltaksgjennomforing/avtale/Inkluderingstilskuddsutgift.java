package no.nav.tag.tiltaksgjennomforing.avtale;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Transient;
import lombok.Data;
import lombok.ToString;
import lombok.experimental.FieldNameConstants;
import no.nav.tag.tiltaksgjennomforing.avtale.transportlag.InkluderingstilskuddsutgiftDTO;
import no.nav.tag.tiltaksgjennomforing.utils.Now;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Data
@Entity
@FieldNameConstants
public class Inkluderingstilskuddsutgift {
    @Id
    @GeneratedValue
    private UUID id;
    private String navn;
    private Integer beløp;
    private String beskrivelse;
    @Enumerated(EnumType.STRING)
    private InkluderingstilskuddsutgiftType type;
    @ToString.Exclude
    private Instant tidspunktLagtTil = Now.instant();
    @ManyToOne
    @JoinColumn(name = "avtale_innhold_id")
    @ToString.Exclude
    private AvtaleInnhold avtaleInnhold;
    @ToString.Exclude
    @ManyToOne(cascade = CascadeType.MERGE, fetch = FetchType.LAZY)
    private TilskuddPeriode tilskuddperiode;
    @ToString.Exclude
    @Transient
    private GenererTilskuddsperiodeData genererTilskuddsperiodeData;

    public record GenererTilskuddsperiodeData(
        LocalDate startdato,
        LocalDate sluttdato
    ) {}

    public Inkluderingstilskuddsutgift() {}

    public Inkluderingstilskuddsutgift(Inkluderingstilskuddsutgift utgift) {
        id = null;
        navn = utgift.navn;
        beløp = utgift.beløp;
        beskrivelse = utgift.beskrivelse;
        type = utgift.type;
        tidspunktLagtTil = utgift.tidspunktLagtTil != null ? utgift.tidspunktLagtTil : Now.instant();
        tilskuddperiode = utgift.tilskuddperiode;
        genererTilskuddsperiodeData = Optional.ofNullable(utgift.tilskuddperiode).map(tp ->
            new GenererTilskuddsperiodeData(tp.getStartDato(), tp.getSluttDato())
        ).orElse(null);
    }

    public Inkluderingstilskuddsutgift(InkluderingstilskuddsutgiftDTO dto) {
        id = null;
        navn = dto.navn();
        beløp = dto.beløp();
        beskrivelse = dto.beskrivelse();
        type = dto.type();
        genererTilskuddsperiodeData = new GenererTilskuddsperiodeData(dto.startdato(), dto.sluttdato());
    }

    public static Inkluderingstilskuddsutgift map(InkluderingstilskuddsutgiftDTO dto) {
        return new Inkluderingstilskuddsutgift(dto);
    }

    public static List<Inkluderingstilskuddsutgift> map(List<InkluderingstilskuddsutgiftDTO> dto) {
        return dto.stream().map(Inkluderingstilskuddsutgift::map).toList();
    }
}
