package no.nav.tag.tiltaksgjennomforing.avtale;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter
public class AnnullertGrunnConverter implements AttributeConverter<AnnullertGrunn, String> {

    @Override
    public String convertToDatabaseColumn(AnnullertGrunn attribute) {
        return attribute.getVerdi();
    }

    @Override
    public AnnullertGrunn convertToEntityAttribute(String dbData) {
        if (dbData == null) return AnnullertGrunn.tom();
        return AnnullertGrunn.av(dbData);
    }
}
