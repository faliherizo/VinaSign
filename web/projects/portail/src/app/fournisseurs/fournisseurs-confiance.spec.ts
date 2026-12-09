import { TestBed } from '@angular/core/testing';
import { HttpTestingController } from '@angular/common/http/testing';
import { fournisseursDeTest } from '../../../../commun/src/test-outils';
import { FournisseursConfiance, VueFournisseur } from './fournisseurs-confiance';

const API = 'https://api.essai/api/v1';
const JURIDICTIONS = { code: 'juridiction', libelle: 'Juridiction', langue: 'fr', valeurs: [
  { code: 'ca-qc', libelle: 'Québec', ordre: 1, attributs: {} }, { code: 'ca', libelle: 'Canada (fédéral)', ordre: 2, attributs: {} }] };
const FOURNISSEURS = { code: 'fournisseur-confiance', libelle: 'Fournisseur', langue: 'fr', valeurs: [
  { code: 'vinasign-trust', libelle: 'VinaSign Trust', ordre: 1, attributs: { adaptateur: 'vinasign-trust', 'par-defaut': 'true' } },
  { code: 'partenaire-qc', libelle: 'Partenaire Québec', ordre: 2, attributs: { adaptateur: 'partenaire', juridictions: 'ca-qc ' } }] };

describe('Fournisseur de confiance (écran)', () => {
  let http: HttpTestingController;

  beforeEach(() => spyOnProperty(navigator, 'language', 'get').and.returnValue('fr-CA'));
  afterEach(() => http.verify());

  function ecran(choix: VueFournisseur[] | null): { el: HTMLElement; detecter: () => void } {
    TestBed.configureTestingModule({ imports: [FournisseursConfiance], providers: fournisseursDeTest() });
    const f = TestBed.createComponent(FournisseursConfiance);
    http = TestBed.inject(HttpTestingController);
    f.detectChanges();
    http.expectOne('i18n/fr.json').flush({});
    const requete = http.expectOne(`${API}/trust-providers`);
    http.expectOne(`${API}/referentiels/juridiction?langue=fr`).flush(JURIDICTIONS);
    http.expectOne(`${API}/referentiels/fournisseur-confiance?langue=fr`).flush(FOURNISSEURS);
    if (choix === null) {
      requete.flush({}, { status: 500, statusText: 'Erreur' });
    } else {
      requete.flush(choix);
    }
    f.detectChanges();
    return { el: f.nativeElement as HTMLElement, detecter: () => f.detectChanges() };
  }

  function choisir(el: HTMLElement, index: number, code: string): void {
    const select = el.querySelectorAll('select')[index] as HTMLSelectElement;
    select.value = code;
    select.dispatchEvent(new Event('change'));
  }

  it('présente chaque juridiction par son libellé, le fournisseur en vigueur et seulement ceux qui la couvrent', () => {
    const { el } = ecran([{ juridiction: 'ca-qc', fournisseur: 'vinasign-trust', choisi: false },
      { juridiction: 'ca', fournisseur: 'inconnu-en-base', choisi: true }]);
    const sections = el.querySelectorAll('section');
    expect(sections[0].querySelector('h2')?.textContent).toBe('Québec');
    expect(sections[0].querySelector('.effectif')?.textContent).toContain('VinaSign Trust');
    expect(sections[0].querySelector('.defaut')?.textContent).toContain('fournisseurs.parDefaut');
    expect(Array.from(sections[0].querySelectorAll('option')).map((o) => o.textContent)).toEqual(['VinaSign Trust', 'Partenaire Québec']);
    expect(Array.from(sections[1].querySelectorAll('option')).map((o) => o.textContent)).withContext('hors juridiction').toEqual(['VinaSign Trust']);
    expect(sections[1].querySelector('.effectif')?.textContent).withContext('code inconnu lisible').toContain('inconnu-en-base');
    expect(sections[1].querySelector('.defaut')).toBeNull();
    const label = sections[0].querySelector('label')!;
    expect(sections[0].querySelector(`#${label.getAttribute('for')}`)?.tagName).toBe('SELECT');
    expect((sections[0].querySelector('button') as HTMLButtonElement).disabled).withContext('rien à changer').toBeTrue();
  });

  it('enregistre un nouveau choix et l\'affiche comme choisi', () => {
    const { el, detecter } = ecran([{ juridiction: 'ca-qc', fournisseur: 'vinasign-trust', choisi: false },
      { juridiction: 'ca', fournisseur: 'vinasign-trust', choisi: false }]);
    choisir(el, 0, 'partenaire-qc');
    detecter();
    (el.querySelector('button') as HTMLButtonElement).click();
    const put = http.expectOne(`${API}/trust-providers/ca-qc`);
    expect(put.request.method).toBe('PUT');
    expect(put.request.body).toEqual({ fournisseur: 'partenaire-qc' });
    put.flush({ juridiction: 'ca-qc', fournisseur: 'partenaire-qc', choisi: true });
    detecter();
    expect(el.querySelector('[role=status]')?.textContent).toBe('fournisseurs.enregistre');
    const effectifs = el.querySelectorAll('.effectif');
    expect(effectifs[0].textContent).toContain('Partenaire Québec');
    expect(effectifs[0].querySelector('.defaut')).toBeNull();
    expect(effectifs[1].textContent).withContext('autre juridiction inchangée').toContain('VinaSign Trust');
    expect(effectifs[1].querySelector('.defaut')).not.toBeNull();
  });

  it('chaque refus du serveur dit quoi faire', () => {
    const cas: [string | null, string][] = [['fournisseur-hors-juridiction', 'fournisseurs.horsJuridiction'],
      ['fournisseur-non-configure', 'fournisseurs.nonConfigure'], ['fournisseur-confiance-inconnu', 'fournisseurs.inconnu'],
      ['autre', 'fournisseurs.erreurChoix'], [null, 'fournisseurs.erreurChoix']];
    for (const [type, message] of cas) {
      TestBed.resetTestingModule();
      const { el, detecter } = ecran([{ juridiction: 'ca-qc', fournisseur: 'vinasign-trust', choisi: false }]);
      choisir(el, 0, 'partenaire-qc');
      detecter();
      (el.querySelector('button') as HTMLButtonElement).click();
      http.expectOne(`${API}/trust-providers/ca-qc`).flush(type ? { type: `https://vinasign.ca/problemes/${type}` } : null,
        { status: 422, statusText: 'Unprocessable' });
      detecter();
      expect(el.querySelector('[role=alert]')?.textContent).withContext(String(type)).toBe(message);
      expect((el.querySelector('button') as HTMLButtonElement).disabled).toBeFalse();
    }
  });

  it('une panne au chargement est signalée', () => {
    const { el } = ecran(null);
    expect(el.querySelector('[role=alert]')?.textContent).toBe('fournisseurs.erreur');
    expect(el.querySelector('section')).toBeNull();
  });
});
