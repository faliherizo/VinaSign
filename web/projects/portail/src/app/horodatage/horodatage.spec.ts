import { TestBed } from '@angular/core/testing';
import { HttpTestingController } from '@angular/common/http/testing';
import { fournisseursDeTest } from '../../../../commun/src/test-outils';
import { Horodatage, UsageHorodatage } from './horodatage';

const API = 'https://api.essai/api/v1';
const MAINTENANT = new Date('2026-12-10T12:00:00Z');
const nombre = (n: number) => new Intl.NumberFormat('fr').format(n);

describe('Horodatage (écran)', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    spyOnProperty(navigator, 'language', 'get').and.returnValue('fr-CA');
    jasmine.clock().install();
    jasmine.clock().mockDate(MAINTENANT);
  });
  afterEach(() => {
    jasmine.clock().uninstall();
    http.verify();
  });

  function ecran(usage: UsageHorodatage | null): HTMLElement {
    TestBed.configureTestingModule({ imports: [Horodatage], providers: fournisseursDeTest() });
    const f = TestBed.createComponent(Horodatage);
    http = TestBed.inject(HttpTestingController);
    f.detectChanges();
    http.expectOne('i18n/fr.json').flush({});
    const requete = http.expectOne(`${API}/timestamps/usage`);
    expect(requete.request.method).toBe('GET');
    f.detectChanges();
    expect(f.nativeElement.querySelector('.vs-chargement')?.textContent).withContext('en attendant la réponse').toContain('horodatage.chargement');
    if (usage === null) {
      requete.flush({}, { status: 503, statusText: 'Indisponible' });
    } else {
      requete.flush(usage);
    }
    f.detectChanges();
    return f.nativeElement as HTMLElement;
  }

  const texte = (el: Element | null) => (el?.textContent ?? '').replace(/[ \t\n]+/g, ' ').trim();

  it('présente le mois, les jetons émis sur le quota inclus, l\'absence de dépassement et la portée requise', () => {
    const el = ecran({ mois: '2027-03', horodatages: 18240, quota: 50000, applications: [] });
    expect(texte(el.querySelector('h2#horodatage-mois'))).toBe('Mars 2027');
    const valeurs = Array.from(el.querySelectorAll('.vs-carte > .valeurs dd')).map(texte);
    expect(valeurs[0]).toBe(`${nombre(18240)} horodatage.sur ${nombre(50000)} horodatage.inclus`);
    expect(valeurs[1]).toBe('horodatage.aucunDepassement');
    expect(el.querySelector('.vs-carte code')?.textContent).toBe('horodatage');
    expect(texte(el.querySelector('.vs-vide'))).toBe('horodatage.aucuneApplication');
    expect(el.querySelector('table')).toBeNull();
    expect(el.querySelector('.vs-chargement')).toBeNull();
  });

  it('annonce un dépassement chiffré, ou un plan sans limite', () => {
    const depasse = ecran({ mois: '2026-12', horodatages: 1200, quota: 1000, applications: [] });
    expect(texte(depasse.querySelectorAll('.vs-carte > .valeurs dd')[1])).toBe(nombre(200));
    TestBed.resetTestingModule();
    http.verify();
    const libre = ecran({ mois: '2026-12', horodatages: 7, quota: null, applications: [] });
    const dd = libre.querySelectorAll('.vs-carte > .valeurs dd');
    expect(texte(dd[0])).toBe('7 horodatage.sansLimite');
    expect(texte(dd[1])).toBe('horodatage.aucunDepassement');
  });

  it('ventile les jetons par application, sous son nom ou à défaut son identifiant, avec l\'ancienneté du dernier appel', () => {
    const el = ecran({ mois: '2026-12', horodatages: 18240, quota: 50000, applications: [
      { client: 'vs-sad', nom: 'SAD — notes', horodatages: 12904, dernierAppel: '2026-12-10T11:57:00Z' },
      { client: 'vs-telesoin', nom: 'Télésoin — consentements', horodatages: 5336, dernierAppel: '2026-12-10T09:00:00Z' },
      { client: 'vs-retiree', nom: null, horodatages: 0, dernierAppel: '2026-12-07T12:00:00Z' },
    ] });
    const lignes = Array.from(el.querySelectorAll('tbody tr')).map((tr) => Array.from(tr.children).map(texte));
    const relatif = new Intl.RelativeTimeFormat('fr', { numeric: 'auto', style: 'short' });
    expect(lignes).toEqual([
      ['SAD — notes', nombre(12904), relatif.format(-3, 'minute')],
      ['Télésoin — consentements', nombre(5336), relatif.format(-3, 'hour')],
      ['vs-retiree', '0', relatif.format(-3, 'day')],
    ]);
    expect(el.querySelector('tbody th')?.getAttribute('scope')).toBe('row');
    expect(el.querySelector('tbody time')?.getAttribute('datetime')).toBe('2026-12-10T11:57:00Z');
    expect(el.querySelector('tbody time')?.getAttribute('title')).toContain('2026');
    const cartes = Array.from(el.querySelectorAll('.cartes > li'));
    expect(cartes.map((c) => texte(c.querySelector('h3')))).withContext('une carte par application sur téléphone')
      .toEqual(['SAD — notes', 'Télésoin — consentements', 'vs-retiree']);
    expect(texte(cartes[0].querySelector('dd'))).toBe(nombre(12904));
  });

  it('montre l\'appel de l\'OpenAPI dans une région de code focalisable', () => {
    const el = ecran({ mois: '2026-12', horodatages: 0, quota: 1000, applications: [] });
    const pre = el.querySelector('pre.code')!;
    expect(pre.getAttribute('tabindex')).toBe('0');
    expect(pre.getAttribute('role')).toBe('region');
    expect(pre.getAttribute('aria-label')).toBe('horodatage.exemple');
    const lignes = pre.textContent!.split('\n');
    expect(lignes[0]).toBe('POST /api/v1/timestamps');
    expect(lignes[1]).toBe('Authorization: Bearer <horodatage.code.jeton>');
    expect(lignes[2]).toBe('Content-Type: application/json');
    expect(lignes[4]).toBe('{"sha256": "<horodatage.code.empreinte>"}');
    expect(pre.textContent).toContain('"jeton": "<horodatage.code.reponse>"');
  });

  it('dit que l\'usage n\'a pas pu être chargé, et montre quand même l\'appel', () => {
    const el = ecran(null);
    expect(texte(el.querySelector('[role=alert]'))).toBe('horodatage.erreur');
    expect(el.querySelector('.vs-carte')).toBeNull();
    expect(el.querySelector('.vs-chargement')).toBeNull();
    expect(el.querySelector('pre.code')).not.toBeNull();
  });
});
