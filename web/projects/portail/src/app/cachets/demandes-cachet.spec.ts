import { TestBed } from '@angular/core/testing';
import { HttpTestingController } from '@angular/common/http/testing';
import { fournisseursDeTest } from '../../../../commun/src/test-outils';
import { LangueService } from '@vinasign/commun';
import { DemandesCachet, VueDemande, VueMotif } from './demandes-cachet';

const API = 'https://api.essai/api/v1/platform/seal-requests';
const DEMANDE: VueDemande = { id: 'c1', sujet: 'CN=Pharmacie\\, Est,O=Pharmacie', demandeur: 'admin-plateforme-1', demandeLe: '2027-03-10T14:30:00Z' };
const MOTIFS: VueMotif[] = [
  { code: 'identite-non-verifiee', libelles: { fr: 'Identité non vérifiée', en: 'Identity not verified' } },
  { code: 'documents-incomplets', libelles: { en: 'Incomplete documents' } },
  { code: 'sans-libelle', libelles: {} },
];

describe('Demandes de cachet (écran)', () => {
  let http: HttpTestingController;

  beforeEach(() => spyOnProperty(navigator, 'language', 'get').and.returnValue('fr-CA'));

  function ecran(): { el: HTMLElement; detecter: () => void } {
    TestBed.configureTestingModule({ imports: [DemandesCachet], providers: fournisseursDeTest() });
    const f = TestBed.createComponent(DemandesCachet);
    http = TestBed.inject(HttpTestingController);
    f.detectChanges();
    http.expectOne('i18n/fr.json').flush({});
    return { el: f.nativeElement as HTMLElement, detecter: () => f.detectChanges() };
  }

  function charger(demandes: VueDemande[]): void {
    http.expectOne(API).flush(demandes);
    http.expectOne(`${API}/refusal-reasons`).flush(MOTIFS);
  }

  function choisirMotif(el: HTMLElement, code: string): void {
    const select = el.querySelector('select') as HTMLSelectElement;
    select.value = code;
    select.dispatchEvent(new Event('change'));
  }

  afterEach(() => http.verify());

  it('présente chaque demande avec son sujet, son demandeur, sa date et des motifs dans la langue choisie', () => {
    const { el, detecter } = ecran();
    charger([DEMANDE]);
    detecter();
    const carte = el.querySelector('li.vs-carte')!;
    expect(carte.querySelector('h2')?.textContent).toBe(DEMANDE.sujet);
    expect(carte.textContent).toContain('admin-plateforme-1');
    expect(carte.textContent).toContain('2027');
    const options = Array.from(carte.querySelectorAll('option')).map((o) => o.textContent?.trim());
    expect(options).toEqual(['cachets.choisirMotif', 'Identité non vérifiée', 'Incomplete documents', 'sans-libelle']);
    const label = carte.querySelector('label')!;
    expect(carte.querySelector(`#${label.getAttribute('for')}`)?.tagName).toBe('SELECT');
    expect((carte.querySelector('form button') as HTMLButtonElement).disabled).withContext('refus sans motif').toBeTrue();
    expect(carte.querySelector('button.principal')?.getAttribute('aria-describedby')).toBe('demande-c1');
  });

  it('sans demande en attente, le dit', () => {
    const { el, detecter } = ecran();
    charger([]);
    detecter();
    expect(el.querySelector('.vs-vide')?.textContent).toBe('cachets.aucune');
    expect(el.querySelector('ul')).toBeNull();
  });

  it('une plateforme sans services de confiance est signalée comme telle, une autre panne comme une erreur', () => {
    const { el, detecter } = ecran();
    http.expectOne(API).flush({ type: 'https://vinasign.ca/problemes/cachets-organisation-inactifs' }, { status: 404, statusText: 'Not Found' });
    http.expectOne(`${API}/refusal-reasons`);
    detecter();
    expect(el.querySelector('.vs-vide')?.textContent).toBe('cachets.inactif');
    expect(el.querySelector('[role=alert]')).toBeNull();

    TestBed.resetTestingModule();
    const autre = ecran();
    http.expectOne(API).flush({}, { status: 404, statusText: 'Not Found' });
    http.expectOne(`${API}/refusal-reasons`);
    autre.detecter();
    expect(autre.el.querySelector('[role=alert]')?.textContent).toBe('cachets.erreur');
  });

  it('approuve, confirme et recharge la liste', () => {
    const { el, detecter } = ecran();
    charger([DEMANDE]);
    detecter();
    (el.querySelector('button.principal') as HTMLButtonElement).click();
    detecter();
    expect((el.querySelector('button.principal') as HTMLButtonElement).disabled).withContext('pendant l\'envoi').toBeTrue();
    const approbation = http.expectOne(`${API}/c1/approval`);
    expect(approbation.request.method).toBe('POST');
    approbation.flush(null, { status: 204, statusText: 'No Content' });
    charger([]);
    detecter();
    expect(el.querySelector('[role=status]')?.textContent).toBe('cachets.approuve');
    expect(el.querySelector('.vs-vide')?.textContent).toBe('cachets.aucune');
  });

  it('refuse avec le motif choisi', () => {
    const { el, detecter } = ecran();
    charger([DEMANDE]);
    detecter();
    choisirMotif(el, 'documents-incomplets');
    detecter();
    (el.querySelector('form button') as HTMLButtonElement).click();
    const refus = http.expectOne(`${API}/c1/refusal`);
    expect(refus.request.body).toEqual({ motif: 'documents-incomplets' });
    refus.flush(null, { status: 204, statusText: 'No Content' });
    charger([]);
    detecter();
    expect(el.querySelector('[role=status]')?.textContent).toBe('cachets.refuse');
  });

  it('chaque refus de l\'autorité donne un message qui dit quoi faire', () => {
    const cas: [string | null, string][] = [['approbateur-non-distinct', 'cachets.nonDistinct'], ['demande-deja-decidee', 'cachets.dejaDecidee'],
      ['motif-refus-inconnu', 'cachets.motifInconnu'], ['cachet-sans-demande-en-attente', 'cachets.plusEnAttente'], ['autre', 'cachets.erreurDecision'],
      [null, 'cachets.erreurDecision']];
    for (const [type, message] of cas) {
      TestBed.resetTestingModule();
      const { el, detecter } = ecran();
      charger([DEMANDE]);
      detecter();
      (el.querySelector('button.principal') as HTMLButtonElement).click();
      http.expectOne(`${API}/c1/approval`).flush(type ? { type: `https://vinasign.ca/problemes/${type}` } : null, { status: 409, statusText: 'Conflict' });
      detecter();
      expect(el.querySelector('[role=alert]')?.textContent).withContext(String(type)).toBe(message);
      expect((el.querySelector('button.principal') as HTMLButtonElement).disabled).toBeFalse();
    }
  });

  it('les motifs suivent la langue choisie', () => {
    const { el, detecter } = ecran();
    charger([DEMANDE]);
    TestBed.inject(LangueService).choisir('en');
    detecter();
    http.expectOne('i18n/en.json').flush({});
    detecter();
    expect(Array.from(el.querySelectorAll('option')).map((o) => o.textContent?.trim())[1]).toBe('Identity not verified');
  });
});
