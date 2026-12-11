package no.nav.tag.tiltaksgjennomforing.avtale;

public enum Avtalerolle {
    DELTAKER, MENTOR, ARBEIDSGIVER, VEILEDER, BESLUTTER;

    public boolean erInternBruker() {
        return this == VEILEDER || this == BESLUTTER;
    }

    /**
     * Kan denne avtaleparten få utlevert detaljer om Nav-tilhørigheten til deltaker?
     * For eksempel deltakerens innsatsgruppe eller nav-enhet.
     */
    public boolean kanSeNavTilknytning() {
        return switch (this) {
            case DELTAKER, VEILEDER, BESLUTTER -> true;
            case MENTOR, ARBEIDSGIVER -> false;
        };
    }

    public boolean erBeslutter() {
        return this == BESLUTTER;
    }
}
