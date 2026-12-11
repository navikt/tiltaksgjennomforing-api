package no.nav.tag.tiltaksgjennomforing.avtale;

import no.nav.tag.tiltaksgjennomforing.featuretoggles.FeatureToggleHolder;

import static no.nav.tag.tiltaksgjennomforing.featuretoggles.FeatureToggle.NY_INKLUDERINGSTILSKUDD;

public enum Tiltakstype {
    ARBEIDSTRENING("Arbeidstrening", "ab0422", "ARBTREN"),
    MIDLERTIDIG_LONNSTILSKUDD("Midlertidig lønnstilskudd", "ab0336", "MIDLONTIL"),
    VARIG_LONNSTILSKUDD("Varig lønnstilskudd", "ab0337", "VARLONTIL"),
    MENTOR("Mentor", "ab0416", "MENTOR"),
    INKLUDERINGSTILSKUDD("Inkluderingstilskudd", "ab0417", "INKLUTILS"),
    SOMMERJOBB("Sommerjobb", "ab0450", null),
    VTAO("Varig tilrettelagt arbeid i ordinær virksomhet", "ab0418", "VATIAROR"),
    FIREARIG_LONNSTILSKUDD("Fireårig lønnstilskudd for unge", "ab0572", null);

    final String beskrivelse;
    final String behandlingstema;
    final String tiltakskodeArena;

    Tiltakstype(String beskrivelse, String behandlingstema, String tiltakskodeArena) {
        this.beskrivelse = beskrivelse;
        this.behandlingstema = behandlingstema;
        this.tiltakskodeArena = tiltakskodeArena;
    }

    public String getBeskrivelse() {
        return this.beskrivelse;
    }

    public String getBehandlingstema() {
        return this.behandlingstema;
    }

    public String getTiltakskodeArena() {
        return tiltakskodeArena;
    }

    public boolean isLonnstilskudd() {
        return switch (this) {
            case MIDLERTIDIG_LONNSTILSKUDD,
                 VARIG_LONNSTILSKUDD,
                 SOMMERJOBB,
                 FIREARIG_LONNSTILSKUDD -> true;
            case ARBEIDSTRENING,
                 MENTOR,
                 INKLUDERINGSTILSKUDD,
                 VTAO -> false;
        };
    }

    public boolean isSommerjobb() {
        return this == Tiltakstype.SOMMERJOBB;
    }

    public boolean isVTAO() {
        return this == Tiltakstype.VTAO;
    }

    public boolean isMentor() {
        return this == Tiltakstype.MENTOR;
    }

    public boolean isFirearigLonnstilskudd() {
        return this == Tiltakstype.FIREARIG_LONNSTILSKUDD;
    }

    public boolean isInkluderingstilskudd() {
        return this == Tiltakstype.INKLUDERINGSTILSKUDD;
    }

    public boolean skalBesluttes() {
        switch (this) {
            case INKLUDERINGSTILSKUDD -> {
                return FeatureToggleHolder.get().isEnabled(NY_INKLUDERINGSTILSKUDD);
            }
            case ARBEIDSTRENING -> {
                return false;
            }
            case MIDLERTIDIG_LONNSTILSKUDD, VARIG_LONNSTILSKUDD, VTAO, SOMMERJOBB, MENTOR, FIREARIG_LONNSTILSKUDD -> {
                return true;
            }
            case null -> throw new IllegalStateException("Tiltakstype kan ikke være null");
        }
    }

    public boolean kreverOppfolging() {
        switch (this) {
            case MIDLERTIDIG_LONNSTILSKUDD, VARIG_LONNSTILSKUDD, MENTOR, ARBEIDSTRENING, INKLUDERINGSTILSKUDD,
                 SOMMERJOBB, FIREARIG_LONNSTILSKUDD -> {
                return false;
            }
            case VTAO -> {
                return true;
            }
            case null -> throw new IllegalStateException("Tiltakstype kan ikke være null");
        }
    }

    public boolean harManuellRefusjonsutfylling() {
        return switch (this) {
            case MIDLERTIDIG_LONNSTILSKUDD,
                 VARIG_LONNSTILSKUDD,
                 INKLUDERINGSTILSKUDD,
                 SOMMERJOBB,
                 FIREARIG_LONNSTILSKUDD -> true;
            // VTAO og mentor utbetales automatisk
            case VTAO, MENTOR -> false;
            // Arbeidstrening har ikke refusjoner
            case ARBEIDSTRENING -> false;
        };
    }

    public boolean harTilskuddsberegning() {
        return switch (this) {
            case MIDLERTIDIG_LONNSTILSKUDD,
                 VARIG_LONNSTILSKUDD,
                 SOMMERJOBB,
                 FIREARIG_LONNSTILSKUDD,
                 MENTOR-> true;
            case VTAO, INKLUDERINGSTILSKUDD, ARBEIDSTRENING -> false;
        };
    }
}
