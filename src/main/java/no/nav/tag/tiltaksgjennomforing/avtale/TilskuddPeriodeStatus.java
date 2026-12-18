package no.nav.tag.tiltaksgjennomforing.avtale;

public enum TilskuddPeriodeStatus {
    ANNULLERT, GODKJENT, AVSLÅTT, UBEHANDLET, BEHANDLET_I_ARENA, SLETTET;

    public boolean erUbehandletEllerGodkjent() {
        return this == UBEHANDLET || this == GODKJENT;
    }

    public boolean erUbehandletEllerGodkjentEllerAvslatt() {
        return this == UBEHANDLET || this == GODKJENT || this == AVSLÅTT;
    }

    public boolean erGodkjent() {
        return this == GODKJENT;
    }

    public boolean erUbehandlet() {
        return this == UBEHANDLET;
    }

    public boolean erAvslatt() {
        return this == AVSLÅTT;
    }

}
