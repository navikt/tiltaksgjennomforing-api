package no.nav.tag.tiltaksgjennomforing.avtale;

import lombok.extern.slf4j.Slf4j;
import no.nav.tag.tiltaksgjennomforing.autorisasjon.AdGruppeTilganger;
import no.nav.tag.tiltaksgjennomforing.autorisasjon.InnloggetBeslutter;
import no.nav.tag.tiltaksgjennomforing.autorisasjon.InnloggetBruker;
import no.nav.tag.tiltaksgjennomforing.autorisasjon.Tilgang;
import no.nav.tag.tiltaksgjennomforing.autorisasjon.abac.TilgangskontrollService;
import no.nav.tag.tiltaksgjennomforing.avtale.transportlag.AvtaleDTO;
import no.nav.tag.tiltaksgjennomforing.avtale.transportlag.AvtaleInnholdDTO;
import no.nav.tag.tiltaksgjennomforing.enhet.Norg2Client;
import no.nav.tag.tiltaksgjennomforing.enhet.Norg2OppfølgingResponse;
import no.nav.tag.tiltaksgjennomforing.enhet.Oppfølgingsstatus;
import no.nav.tag.tiltaksgjennomforing.enhet.veilarb.VeilarbService;
import no.nav.tag.tiltaksgjennomforing.exceptions.Feilkode;
import no.nav.tag.tiltaksgjennomforing.exceptions.FeilkodeException;
import no.nav.tag.tiltaksgjennomforing.exceptions.NavEnhetIkkeFunnetException;
import no.nav.tag.tiltaksgjennomforing.exceptions.RolleHarIkkeTilgangException;
import no.nav.tag.tiltaksgjennomforing.featuretoggles.FeatureToggleService;
import no.nav.tag.tiltaksgjennomforing.featuretoggles.enhet.NavEnhet;
import no.nav.tag.tiltaksgjennomforing.orgenhet.EregService;
import no.nav.tag.tiltaksgjennomforing.persondata.PersondataService;
import no.nav.tag.tiltaksgjennomforing.utils.Now;
import no.nav.team_tiltak.felles.persondata.pdl.domene.Diskresjonskode;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;

@Slf4j
public class Beslutter extends Avtalepart<NavIdent> implements InternBruker {
    private static final Set<Feilkode> FEILKODER_SOM_KAN_BEKREFTES = EnumSet.of(
        Feilkode.FANT_IKKE_INNSATSBEHOV,
        Feilkode.INNSATSGRUPPE_IKKE_RETTIGHET,
        Feilkode.INNSATSGRUPPE_MIDLERTIDIG_LONNTILSKUDD_OG_SOMMERJOBB_FEIL,
        Feilkode.INNSATSGRUPPE_VARIG_LONNTILSKUDD_FEIL,
        Feilkode.INNSATSGRUPPE_VTAO_FEIL,
        Feilkode.INNSATSGRUPPE_FIREARIG_LONNTILSKUDD_FOR_UNGE_FEIL
    );

    private final Norg2Client norg2Client;
    private final TilgangskontrollService tilgangskontrollService;
    private final UUID azureOid;
    private final Set<NavEnhet> navEnheter;
    private final PersondataService persondataService;
    private final AdGruppeTilganger adGruppeTilganger;
    private final FeatureToggleService featureToggleService;
    private final VeilarbService veilarbService;
    private final EregService eregService;

    public Beslutter(
        NavIdent identifikator,
        UUID azureOid,
        Set<NavEnhet> navEnheter,
        TilgangskontrollService tilgangskontrollService,
        Norg2Client norg2Client,
        PersondataService persondataService,
        AdGruppeTilganger adGruppeTilganger,
        VeilarbService veilarbService,
        FeatureToggleService featureToggleService,
        EregService eregService
    ) {
        super(identifikator);
        this.azureOid = azureOid;
        this.navEnheter = navEnheter;
        this.tilgangskontrollService = tilgangskontrollService;
        this.norg2Client = norg2Client;
        this.persondataService = persondataService;
        this.adGruppeTilganger = adGruppeTilganger;
        this.veilarbService = veilarbService;
        this.featureToggleService = featureToggleService;
        this.eregService = eregService;
    }

    public void godkjennTilskuddsperiode(Avtale avtale, String enhet) {
        godkjennTilskuddsperiode(avtale, enhet, null);
    }

    public void godkjennTilskuddsperiode(Avtale avtale, String enhet, Feilkode bekreftetFeilkode) {
        sjekkTilgang(avtale);

        if (enhet == null || !enhet.matches("^\\d{4}$")) {
            throw new FeilkodeException(Feilkode.TILSKUDDSPERIODE_ENHET_FIRE_SIFFER);
        }

        Oppfølgingsstatus status = null;
        Tiltakstype tiltakstype = avtale.getTiltakstype();
        TilskuddPeriode tilskuddPeriode = avtale.getGjeldendeTilskuddsperiode();
        if (tilskuddPeriode == null) {
            throw new IllegalStateException("Avtale mangler gjeldende tilskuddsperiode - dette skal ikke skje");
        }
        if (avtale.getInnsatsgruppe() == null) {
            throw new FeilkodeException(Feilkode.INNSATSGRUPPE_MANGLER);
        }

        try {
            status = veilarbService.hentOgSjekkOppfolgingstatus(avtale);
        } catch (FeilkodeException e) {
            boolean erBekreftetFeilmeldingGyldig = FEILKODER_SOM_KAN_BEKREFTES.contains(bekreftetFeilkode) && e.getFeilkode().equals(bekreftetFeilkode);
            boolean erTilskuddsperiodenIFortiden = Now.localDate().isAfter(tilskuddPeriode.getSluttDato());

            if (!erBekreftetFeilmeldingGyldig || !erTilskuddsperiodenIFortiden) {
                throw e;
            }
        }

        boolean harOppfolgingsenhetTilgangPaTiltak = featureToggleService.harEnhetTilgangPaTiltak(
            tiltakstype,
            Optional.ofNullable(status).map(Oppfølgingsstatus::getOppfolgingsenhet).orElseGet(() -> veilarbService.hentOppfolgingskontor(avtale).kontorId())
        );
        if (!harOppfolgingsenhetTilgangPaTiltak) {
            throw new FeilkodeException(Feilkode.ENHET_IKKE_TILGANG_PA_TILTAK);
        }

        eregService.hentVirksomhet(avtale.getBedriftNr());

        Norg2OppfølgingResponse response = norg2Client.hentOppfølgingsEnhet(enhet);
        if (response == null) {
            throw new FeilkodeException(Feilkode.ENHET_FINNES_IKKE);
        }

        avtale.oppdatereKostnadsstedForTilskuddsperioder(response.getEnhetNr(), response.getNavn());
        avtale.godkjennTilskuddsperiode(getIdentifikator());
    }

    public void avslåTilskuddsperiode(Avtale avtale, EnumSet<Avslagsårsak> avslagsårsaker, String avslagsforklaring) {
        sjekkTilgang(avtale);
        avtale.avslåTilskuddsperiode(getIdentifikator(), avslagsårsaker, avslagsforklaring);
    }

    public void setOmAvtalenKanEtterregistreres(Avtale avtale) {
        sjekkTilgang(avtale);
        avtale.togglegodkjennEtterregistrering(getIdentifikator());
    }

    @Override
    public AvtaleDTO maskerFelterForAvtalepart(AvtaleDTO avtaleDTO) {
        return avtaleDTO;
    }

    @Override
    public AvtaleInnholdDTO maskerFelterForAvtalepart(Tiltakstype tiltakstype, AvtaleInnholdDTO avtaleinnholdDTO) {
        return avtaleinnholdDTO;
    }

    @Override
    public Tilgang harTilgangTilAvtale(Avtale avtale) {
        return tilgangskontrollService.hentSkrivetilgang(this, avtale.getDeltakerFnr());
    }

    @Override
    Predicate<Avtale> harTilgangTilAvtale(List<Avtale> avtaler) {
        throw new RolleHarIkkeTilgangException();
    }

    public boolean harTilgangTilFnr(Fnr fnr) {
        return tilgangskontrollService.harSkrivetilgangTilKandidat(this, fnr);
    }

    @Override
    Page<Avtale> hentAlleAvtalerMedMuligTilgang(AvtaleRepository avtaleRepository, AvtaleQueryParameter queryParametre, Pageable pageable) {
        throw new RolleHarIkkeTilgangException();
    }

    Page<BegrensetBeslutterAvtale> finnGodkjenteAvtalerMedTilskuddsperiodestatusOgNavEnheterListe(
            AvtaleRepository avtaleRepository,
            AvtaleQueryParameter queryParametre,
            String sorteringskolonne,
            Integer page,
            Integer size,
            String sorteringOrder
    ) {
        Pageable pageable = PageRequest.of(
            page,
            size,
            AvtaleSorterer.getSortingOrder(Avtalerolle.BESLUTTER, sorteringskolonne, sorteringOrder)
        );

        Set<String> navEnheter = hentNavEnheter();
        if (navEnheter.isEmpty()) {
            throw new NavEnhetIkkeFunnetException();
        }

        Set<Tiltakstype> tiltakstyper = Optional.ofNullable(queryParametre.getTiltakstype())
            .map(Set::of)
            .orElseGet(() ->
                Arrays.stream(Tiltakstype.values())
                    .filter(Tiltakstype::skalBesluttes)
                    .collect(Collectors.toSet())
            );

        Set<Status> avtaleStatus = queryParametre.getAvtaleNr() == null
            ? Set.of(Status.PÅBEGYNT, Status.GJENNOMFØRES, Status.MANGLER_GODKJENNING, Status.KLAR_FOR_OPPSTART, Status.AVSLUTTET)
            : null;

        Set<String> enheter = Optional.ofNullable(queryParametre.getNavEnhet())
            .map(Set::of)
            .orElse(navEnheter);

        Page<BeslutterOversiktEntity> avtaler = avtaleRepository.finnGodkjenteAvtalerMedTilskuddsperiodestatusOgNavEnheter(
            queryParametre.getTilskuddPeriodeStatus(),
            tiltakstyper,
            avtaleStatus,
            enheter,
            queryParametre.getBedriftNr(),
            queryParametre.getAvtaleNr(),
            queryParametre.harReturnertSomKanBehandles(),
            pageable
        );

        boolean isSkalHenteDiskresjonskoder = adGruppeTilganger.fortroligAdresse() || adGruppeTilganger.strengtFortroligAdresse();
        Map<Fnr, Diskresjonskode> diskresjon = isSkalHenteDiskresjonskoder ? persondataService.hentDiskresjonskoder(
            avtaler.stream().map(BeslutterOversiktEntity::getDeltakerFnr).collect(Collectors.toSet())
        ) : Map.of();

        List<BegrensetBeslutterAvtale> begrensedeAvtaler = avtaler
            .stream()
            .filter(oversiktDTO -> harTilgangTilFnr(oversiktDTO.getDeltakerFnr()))
            .map(avtale -> BegrensetBeslutterAvtale.fraEntitetMedDiskresjonskode(
                avtale,
                diskresjon.get(avtale.getDeltakerFnr())
            ))
            .toList();

        return new PageImpl<>(begrensedeAvtaler, avtaler.getPageable(), avtaler.getTotalElements());
    }

    private Set<String> hentNavEnheter() {
        return this.navEnheter.stream().map(NavEnhet::getVerdi).collect(Collectors.toSet());
    }

    @Override
    void godkjennForAvtalepart(Avtale avtale) {
        throw new RolleHarIkkeTilgangException();
    }

    @Override
    public boolean kanEndreAvtale() {
        return false;
    }

    @Override
    boolean kanOppheveGodkjenninger(Avtale avtale) {
        return false;
    }

    @Override
    void opphevGodkjenningerSomAvtalepart(Avtale avtale) {
        throw new RolleHarIkkeTilgangException();
    }

    @Override
    protected Avtalerolle rolle() {
        return Avtalerolle.BESLUTTER;
    }

    @Override
    public InnloggetBruker innloggetBruker() {
        return new InnloggetBeslutter(getIdentifikator(), navEnheter);
    }

    @Override
    public UUID getAzureOid() {
        return azureOid;
    }

    @Override
    public NavIdent getNavIdent() {
        return getIdentifikator();
    }
}
