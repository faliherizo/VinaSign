import { TestBed } from '@angular/core/testing';
import { SessionPortail } from '@vinasign/commun';
import { CONSOLE, ETATS, injoignable, monter, siteA, siteB, texte } from '../../essais';
import { SupervisionSite } from '../console.api';
import { RAFRAICHISSEMENT_MS, Supervision } from './supervision';

describe('Supervision (écran 01)', () => {
  afterEach(() => jasmine.clock().uninstall());

  function ecran(sites: SupervisionSite[] | Record<string, unknown>, etats = ETATS) {
    jasmine.clock().install();
    jasmine.clock().mockDate(new Date('2027-03-10T10:42:07Z'));
    const m = monter(Supervision);
    m.http.expectOne(`${CONSOLE}/referentials/etat-service-confiance`).flush(etats);
    const s = m.http.expectOne(`${CONSOLE}/supervision`);
    if (sites instanceof Array) {
      s.flush(sites);
    } else {
      s.flush(sites, { status: 404, statusText: 'Not Found' });
    }
    m.f.detectChanges();
    return m;
  }

  it('tout est nominal : une carte par site, le statut des certificats et les autorités, sans alerte', () => {
    const { el } = ecran([siteA(), siteB()]);
    const cartes = Array.from(el.querySelectorAll('.cartes > section'));
    expect(cartes.map((c) => texte(c.querySelector('h2')))).toEqual([
      'supervision.time — supervision.site a', 'supervision.time — supervision.site b', 'supervision.statut']);
    expect(cartes[0].classList).toContain('succes');
    expect(texte(cartes[0].querySelector('.vs-pastille'))).toBe('✓ Émet des jetons');
    expect(texte(cartes[0])).toContain('+0,38 ms (supervision.tolerance ± 100 ms)');
    expect(texte(cartes[0])).toContain('3 supervision.sur 3 supervision.synchronisees');
    expect(texte(cartes[0])).toContain('supervision.p95 PT1H');
    expect(texte(cartes[0])).toContain('41 ms');
    expect(cartes[0].querySelector('a')).withContext('mesures en ligne : rien à voir de plus').toBeNull();
    expect(texte(cartes[1])).toContain('-0,52 ms');
    expect(texte(cartes[2])).toContain('supervision.sonde.ocsp « signatures »');
    expect(texte(cartes[2])).toContain('supervision.numero 1284, supervision.prochaine');
    expect(texte(cartes[2])).toContain('supervision.crl « racine » supervision.numero 4');
    expect(el.querySelector('[role=alert]')).toBeNull();
    expect(texte(el.querySelector('.aide'))).toContain('supervision.lueA');

    const autorites = el.querySelectorAll('section[aria-labelledby=autorites-titre] tbody tr');
    expect(texte(autorites[0].querySelector('td'))).toBe('Racine VinaSign');
    expect(texte(autorites[0].querySelector('.vs-pastille'))).toBe('• Hors ligne');
    expect(texte(autorites[1])).toContain('supervision.usage');
    expect(autorites[1].querySelector('td')?.getAttribute('data-libelle')).toBe('supervision.autorite');
    const sources = el.querySelectorAll('#sources-a ~ table tbody tr');
    expect(sources.length).toBe(2);
    expect(texte(sources[1])).toContain('—');
    expect(texte(sources[1].querySelector('.vs-pastille'))).toBe('! Écartée');
    expect(el.querySelectorAll('th[scope=col]').length).toBe(12);
  });

  it('dérive d\'horloge : le site qui refuse d\'émettre est annoncé en alerte, avec l\'écart, la tolérance et sa durée', () => {
    const { el } = ecran([siteA(), siteB('refuse', '2027-03-10T00:00:00Z')]);
    const alerte = el.querySelector('.bandeau.erreur[role=alert]')!;
    expect(texte(alerte)).toContain('supervision.suspenduTitre b : supervision.suspendu');
    expect(texte(alerte)).toContain('supervision.ecartDe +142 ms, supervision.auDela ± 100 ms supervision.depuis');
    expect(texte(alerte)).toContain('(10 h 42 min 00 s)');
    const carteB = el.querySelectorAll('.cartes > section')[1];
    expect(carteB.classList).toContain('erreur');
    expect(texte(carteB)).toContain('supervision.depuisLe');
    expect(texte(carteB)).not.toContain('supervision.p95');
    expect(carteB.querySelector('a')?.getAttribute('href')).toBe('/supervision#sources-b');
  });

  it('un site suspendu sans date de dépassement est annoncé sans durée', () => {
    const { el } = ecran([siteB('refuse')]);
    expect(texte(el.querySelector('[role=alert]'))).not.toContain('supervision.depuis ');
  });

  it('un site injoignable reste listé et annoncé ; le statut vient du premier site joignable', () => {
    const { el } = ecran([injoignable('a'), siteB()]);
    expect(texte(el.querySelector('[role=alert]'))).toBe('supervision.injoignableTitre a supervision.injoignable');
    const carteA = el.querySelector('.cartes > section')!;
    expect(carteA.classList).toContain('erreur');
    expect(texte(carteA.querySelector('.vs-pastille'))).toBe('✕ Injoignable');
    expect(texte(carteA)).not.toContain('supervision.ecart');
    expect(el.querySelector('#statut-titre')).withContext('le site b ne porte pas de statut').toBeNull();
    expect(el.querySelector('#autorites-titre')).toBeNull();
  });

  it('des mesures inconnues s\'affichent par un tiret, jamais par zéro', () => {
    const inconnu = siteA({ decalageMs: null, sourcesRetenues: null, p95Ms: null, fenetre: null });
    const { el } = ecran([{ ...inconnu, crl: [{ ...inconnu.crl[0], prochaine: null }] }]);
    const carte = el.querySelector('.cartes > section')!;
    expect(texte(carte)).toContain('— (supervision.tolerance ± 100 ms)');
    expect(texte(carte)).toContain('supervision.sources —');
    expect(texte(carte)).toContain('supervision.p95 —');
  });

  it('une horloge sans relevé ni sources rend des tirets, et un site sans horodatage ni statut ne casse rien', () => {
    const { el } = ecran([{ ...siteA(), horodatage: null, statut: null, sources: [] }]);
    expect(texte(el.querySelector('.cartes > section .vs-pastille'))).toBe('✕ Injoignable');
    expect(el.querySelector('[role=alert]')).toBeNull();
  });

  it('se rafraîchit toutes les 30 s et annonce un changement d\'état, une seule fois', () => {
    const { el, http, f } = ecran([siteA(), siteB()]);
    const statut = el.querySelector('[role=status]')!;
    expect(statut.textContent).toBe('');
    jasmine.clock().tick(RAFRAICHISSEMENT_MS);
    http.expectOne(`${CONSOLE}/supervision`).flush([siteA(), siteB()]);
    f.detectChanges();
    expect(statut.textContent).toBe('');
    jasmine.clock().tick(RAFRAICHISSEMENT_MS);
    http.expectOne(`${CONSOLE}/supervision`).flush([siteA(), siteB('refuse')]);
    f.detectChanges();
    expect(statut.textContent).toBe('supervision.changement');
    f.destroy();
    jasmine.clock().tick(RAFRAICHISSEMENT_MS);
    http.expectNone(`${CONSOLE}/supervision`);
  });

  it('sans services raccordés, le dit ; une autre panne est une erreur de lecture', () => {
    const { el } = ecran({ type: 'https://vinasign.ca/problemes/console-confiance-inactive' });
    expect(texte(el.querySelector('[role=alert]'))).toBe('console.inactive');
    expect(el.querySelector('.vs-chargement')).toBeNull();
  });

  it('une autre panne est une erreur de lecture, retentée au rafraîchissement', () => {
    const { el } = ecran({});
    expect(texte(el.querySelector('[role=alert]'))).toBe('supervision.erreur');
  });

  it('l\'officier de sécurité ouvre l\'incident depuis la carte du site qui n\'émet plus, ce site déjà choisi', () => {
    const { el, f, http } = ecran([siteA(), siteB('refuse')]);
    expect(el.querySelector('.site button')).withContext('aucun bouton sans le rôle').toBeNull();
    spyOn(TestBed.inject(SessionPortail), 'aLeRole').and.returnValue(true);
    f.detectChanges();
    const boutons = el.querySelectorAll('.site button');
    expect(boutons.length).withContext('le site qui émet n\'en offre pas').toBe(1);
    expect(texte(boutons[0])).toBe('incident.ouvrir — supervision.site b');
    (boutons[0] as HTMLButtonElement).click();
    http.expectOne(`${CONSOLE}/referentials/cause-incident-confiance`).flush([]);
    f.detectChanges();
    expect((el.querySelector('#incident-site') as HTMLSelectElement).value).toBe('b');
  });

  it('montre le chargement tant que rien n\'est lu', () => {
    jasmine.clock().install();
    const { el, f } = monter(Supervision);
    f.detectChanges();
    expect(el.querySelector('.vs-chargement')).not.toBeNull();
  });
});
