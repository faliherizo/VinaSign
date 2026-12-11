import { ComponentFixture, TestBed } from '@angular/core/testing';
import { HttpTestingController, TestRequest } from '@angular/common/http/testing';
import { Etat, VueEtat } from './etat';
import { fournisseursDeTest } from '../../../../commun/src/test-outils';

function ref(code: string, valeurs: { code: string; libelle: string; attributs?: Record<string, string> }[]) {
  return { code, libelle: code, langue: 'fr', valeurs: valeurs.map((v, i) => ({ ordre: i + 1, attributs: {}, ...v })) };
}

const REFS: Record<string, object> = {
  'impact-incident': ref('impact-incident', [{ code: 'ok', libelle: 'Opérationnel' }, { code: 'partielle', libelle: 'Panne partielle', attributs: { indisponibilite: 'true' } },
    { code: 'panne', libelle: 'Panne majeure', attributs: { indisponibilite: 'true' } }]),
  'composant-service': ref('composant-service', [{ code: 'api', libelle: 'API' }, { code: 'portail', libelle: 'Portail' }]),
  'phase-incident': ref('phase-incident', [{ code: 'enquete', libelle: 'Enquête' }, { code: 'resolu', libelle: 'Résolu' }]),
  'objectif-service': ref('objectif-service', [{ code: 'dispo', libelle: 'Disponibilité', attributs: { cible: '99.9', unite: '%' } },
    { code: 'latence', libelle: 'Latence', attributs: { cible: '300', unite: 'ms' } }]),
  'methode-mesure': ref('methode-mesure', [{ code: 'incidents', libelle: 'Calculée à partir des incidents publiés.', attributs: { compteImpacts: 'true' } },
    { code: 'sondes', libelle: 'Sondes synthétiques.' }]),
};

const MESURE = { objectif: 'dispo', periode: 'P30D', methode: 'incidents', debut: '2026-10-23T12:00:00Z', fin: '2026-11-22T12:00:00Z' };

describe('Etat (page d\'état, VS-124)', () => {
  let fixture: ComponentFixture<Etat>;
  let http: HttpTestingController;

  beforeEach(() => {
    spyOnProperty(navigator, 'language', 'get').and.returnValue('fr-CA');
    TestBed.configureTestingModule({ imports: [Etat], providers: fournisseursDeTest() });
    fixture = TestBed.createComponent(Etat);
    http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
    http.expectOne('i18n/fr.json').flush({});
  });

  afterEach(() => http.verify());

  function repondre(etat: VueEtat): void {
    http.expectOne((r) => r.url.endsWith('/api/v1/availability')).flush(etat);
    Object.entries(REFS).forEach(([code, corps]) => http.expectOne((r: TestRequest['request']) => r.url.endsWith('/api/v1/referentiels/' + code)).flush(corps));
    fixture.detectChanges();
  }

  const el = () => fixture.nativeElement as HTMLElement;

  it('affiche l\'impact global, chaque composant, les objectifs et un incident en cours', () => {
    repondre({
      impact: 'panne', composants: { api: 'panne', portail: 'ok' }, le: '2026-11-22T12:00:00Z',
      incidents: [{ id: 'i1', titre: { fr: 'Lenteurs', en: 'Slowness' }, impact: 'panne', composants: ['api'], debut: '2026-11-22T11:00:00Z', fin: null,
        misesAJour: [{ phase: 'enquete', message: { en: 'Looking' }, le: '2026-11-22T11:00:00Z' }] }],
    });
    expect(el().querySelector('.global')!.textContent).toContain('Panne majeure');
    expect(el().querySelector('.global')!.classList).toContain('perturbe');
    const composants = [...el().querySelectorAll('.composants li')];
    expect(composants.map((c) => [...c.querySelectorAll('span')].map((x) => x.textContent).join(' '))).toEqual(['API Panne majeure', 'Portail Opérationnel']);
    expect(composants[0].classList).toContain('perturbe');
    expect(el().querySelector('article.incident h3')!.textContent).toBe('Lenteurs');
    expect(el().querySelector('article .communications li')!.textContent).toContain('Looking');
    expect(el().querySelector('tbody td.cible')!.textContent!.trim()).toBe('99,9 %');
    expect(el().querySelectorAll('tbody tr').length).toBe(2, 'aucun objectif mesuré : une ligne par objectif');
    expect(el().querySelector('tbody td.mesure')!.textContent).toContain('etat.nonMesure');
    expect(el().querySelector('.methode')!.textContent).toContain('etat.aucuneMesure');
    expect(el().textContent).toContain('etat.aucunHistorique');
  });

  it('publie la mesure à côté de la cible, signale par texte et symbole celle sous la cible, et dit la méthode', () => {
    repondre({
      impact: 'ok', composants: { api: 'ok', portail: 'ok' }, le: '2026-11-22T12:00:00Z', incidents: [],
      mesures: [{ ...MESURE, composant: 'api', mesure: 99.95, atteint: true }, { ...MESURE, composant: 'portail', mesure: 99.861, atteint: false }],
    });
    const lignes = [...el().querySelectorAll('tbody tr')];
    expect(lignes.length).toBe(3, 'deux composants mesurés, puis la latence non mesurée');
    const cellules = (l: Element) => [...l.querySelectorAll('td')].map((c) => c.textContent!.replace(/\s+/g, ' ').trim());
    expect(cellules(lignes[0]).slice(0, 4)).toEqual(['Disponibilité', 'API', '99,9 %', '99,95 % ✓ etat.atteinte']);
    expect(cellules(lignes[1])[3]).toBe('99,861 % ▼ etat.sousCible');
    expect(lignes[1].classList).toContain('sous-cible');
    expect(lignes[0].classList).not.toContain('sous-cible');
    expect(lignes[1].querySelector('.symbole')!.getAttribute('aria-hidden')).toBe('true');
    expect(lignes[0].querySelector('td[data-libelle]')!.getAttribute('data-libelle')).toBe('etat.objectif');
    expect(lignes[0].querySelectorAll('time')[0].getAttribute('datetime')).toBe(MESURE.debut);
    expect(cellules(lignes[0])[4]).toContain('etat.du');
    expect(cellules(lignes[2])).toEqual(['Latence', 'etat.tousComposants', '300 ms', 'etat.nonMesure', 'etat.sansObjet']);
    const methode = el().querySelector('.methode')!.textContent!.replace(/\s+/g, ' ');
    expect(methode).toContain('Calculée à partir des incidents publiés.');
    expect(methode).toContain('etat.impactsComptes Panne partielle, Panne majeure.');
    expect(el().querySelectorAll('.methode').length).toBe(1, 'une méthode annoncée une seule fois');
  });

  it('dit qu\'une période est sans donnée, et n\'énumère les impacts que pour une méthode qui les compte', () => {
    repondre({
      impact: 'ok', composants: { api: 'ok' }, le: '2026-11-22T12:00:00Z', incidents: [],
      mesures: [{ ...MESURE, methode: 'sondes', composant: 'api', debut: MESURE.fin }],
    });
    expect(el().querySelector('tbody td.mesure')!.textContent!.trim()).toBe('etat.aucuneDonnee');
    const methode = el().querySelector('.methode')!.textContent!;
    expect(methode).toContain('Sondes synthétiques.');
    expect(methode).not.toContain('etat.impactsComptes');
  });

  it('range un incident résolu dans l\'historique, et garde un code inconnu tel quel', () => {
    repondre({
      impact: 'ok', composants: { api: 'retire' }, le: '2026-11-22T12:00:00Z',
      incidents: [{ id: 'i2', titre: {}, impact: 'ok', composants: ['api'], debut: '2026-11-20T11:00:00Z', fin: '2026-11-20T12:00:00Z',
        misesAJour: [{ phase: 'resolu', message: { fr: 'Corrigé' }, le: '2026-11-20T12:00:00Z' }] }],
    });
    expect(el().querySelector('.global')!.classList).not.toContain('perturbe');
    expect(el().querySelector('.composants li')!.textContent).toContain('retire');
    expect(el().querySelector('article.incident')).toBeNull();
    expect(el().textContent).toContain('etat.aucun');
    expect(el().querySelector('details.incident .communications')!.textContent).toContain('Résolu : Corrigé');
  });

  it('avant toute réponse, rend des valeurs neutres sans planter', () => {
    const page = fixture.componentInstance as unknown as {
      libelle(r: string, c: string): string; gravite(c: string): number; objectifs(): unknown[]; composants(): string[]; date(i: string | null, s: string): string;
      enCours(): unknown[]; passes(): unknown[]; lignes(): unknown[]; methodes(): string[]; compteImpacts(m: string): boolean; impactsIndisponibles(): string;
      nombre(v: string | number | undefined): string;
    };
    expect(page.libelle('impacts', 'x')).toBe('x');
    expect(page.gravite('x')).toBe(0);
    expect(page.objectifs()).toEqual([]);
    expect(page.composants()).toEqual([]);
    expect(page.enCours()).toEqual([]);
    expect(page.passes()).toEqual([]);
    expect(page.date(null, 'short')).toBe('');
    expect(page.lignes()).toEqual([]);
    expect(page.methodes()).toEqual([]);
    expect(page.compteImpacts('x')).toBeFalse();
    expect(page.impactsIndisponibles()).toBe('');
    expect(page.nombre(undefined)).toBe('');
    expect(page.nombre('')).toBe('');
    expect(page.nombre('beaucoup')).toBe('beaucoup', 'une cible non numérique reste telle quelle');
    http.match(() => true);
  });

  it('annonce une erreur de chargement', () => {
    http.expectOne((r) => r.url.endsWith('/api/v1/availability')).flush('', { status: 503, statusText: 'indisponible' });
    http.match((r) => r.url.includes('/api/v1/referentiels/'));
    fixture.detectChanges();
    expect(el().querySelector('[role="alert"]')).not.toBeNull();
    expect(el().querySelector('.global')).toBeNull();
  });
});
