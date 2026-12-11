import { EntreeJournal, JournalConsulte, VerificationJournal } from '../console.api';
import { CONSOLE, monter, texte } from '../../essais';
import { Journal } from './journal';

const TYPES = [{ code: 'revocation-confirmee', libelles: { fr: 'Révocation confirmée' }, attributs: {} },
  { code: 'crl-publiee', libelles: { fr: 'CRL publiée' }, attributs: {} }];
const ENTREE: EntreeJournal = { rang: 18412, instant: '2027-03-10T14:31:02Z', operation: 'revocation-confirmee', acteur: 'officier-b',
  objet: 'signatures.4f2a910c7d13e855', details: {}, precedente: '77d0', empreinte: '9c1e' + '0'.repeat(56) + 'a04b' };
const INTEGRE: VerificationJournal = { integre: true, entrees: 18412, rupture: null, tete: 'ab', dernierAncrage: '2027-03-10T10:00:00Z' };

function page(entrees: EntreeJournal[], suivant: number | null = null, acteurs: Record<string, string> = { 'officier-b': 'M. Roy' }): JournalConsulte {
  return { page: { entrees, suivant }, acteurs };
}

describe('Journal (écran 04)', () => {
  function ecran(verification: VerificationJournal | 'panne' = INTEGRE, premiere: JournalConsulte | 'panne' = page([ENTREE])) {
    const m = monter(Journal);
    m.http.expectOne(`${CONSOLE}/referentials/type-operation-confiance`).flush(TYPES);
    const v = m.http.expectOne(`${CONSOLE}/journal/verification`);
    if (verification === 'panne') {
      v.flush({ type: 'x/console-confiance-inactive' }, { status: 404, statusText: 'Not Found' });
    } else {
      v.flush(verification);
    }
    const j = m.http.expectOne((r) => r.url === `${CONSOLE}/journal`);
    if (premiere === 'panne') {
      j.flush({}, { status: 500, statusText: 'Erreur' });
    } else {
      j.flush(premiere);
    }
    m.f.detectChanges();
    const champ = (id: string, valeur: string) => {
      const c = m.el.querySelector(`#${id}`) as HTMLInputElement | HTMLSelectElement;
      c.value = valeur;
      c.dispatchEvent(new Event('change'));
    };
    const appliquer = () => {
      m.el.querySelector('form')!.dispatchEvent(new Event('submit'));
      m.f.detectChanges();
    };
    return { ...m, champ, appliquer };
  }

  it('dit que la chaîne est intègre, depuis quel ancrage, et liste les entrées avec leur empreinte complète en nom accessible', () => {
    const { el } = ecran();
    expect(texte(el.querySelector('.bandeau.succes strong'))).toBe('✓ journal.integre 18412 journal.entreesVerifiees');
    expect(texte(el.querySelector('.bandeau.succes p'))).toContain('journal.ancrage');
    const cellules = Array.from(el.querySelectorAll('tbody tr td')).map((c) => texte(c));
    expect(cellules.slice(0, 4)).toEqual(['2027-03-10 14:31:02', 'Révocation confirmée', 'M. Roy', 'signatures.4f2a910c7d13e855']);
    expect(el.querySelector('td code [aria-hidden=true]')?.textContent).toBe('9c1e…a04b');
    expect(el.querySelector('td code .visuellement-masque')?.textContent).toBe(ENTREE.empreinte);
    expect(Array.from(el.querySelectorAll('#operation option')).map((o) => texte(o))).toEqual(['journal.toutes', 'Révocation confirmée', 'CRL publiée']);
    expect(el.querySelector('[role=status]')?.textContent).toBe('1 journal.entreesAffichees');
    expect(texte(el.querySelector('.vs-actions button'))).toBe('journal.exporter');
  });

  it('sans ancrage, le dit honnêtement ; un acteur inconnu de la plateforme garde son identifiant', () => {
    const { el } = ecran({ ...INTEGRE, dernierAncrage: null }, page([ENTREE], null, {}));
    expect(texte(el.querySelector('.bandeau.succes p'))).toContain('journal.sansAncrage');
    expect(texte(el.querySelectorAll('tbody td')[2])).toBe('officier-b');
  });

  it('une chaîne rompue est une alerte qui nomme l\'entrée', () => {
    const { el } = ecran({ ...INTEGRE, integre: false, rupture: 1204 });
    expect(texte(el.querySelector('.bandeau.erreur[role=alert] strong'))).toBe('✕ journal.rompue 1204');
  });

  it('applique les filtres par le bouton seulement, et refuse une période inversée', () => {
    const { http, champ, appliquer, el } = ecran();
    champ('operation', 'crl-publiee');
    champ('du', '2027-03-01');
    champ('au', '2027-03-10');
    http.expectNone((r) => r.url === `${CONSOLE}/journal`);
    appliquer();
    const r = http.expectOne((q) => q.url === `${CONSOLE}/journal`);
    expect(r.request.params.toString()).toBe('operation=crl-publiee&du=2027-03-01&au=2027-03-10');
    r.flush(page([]));
    appliquer();
    http.expectOne((q) => q.url === `${CONSOLE}/journal`).flush(page([]));
    champ('au', '2027-02-01');
    appliquer();
    http.expectNone((q) => q.url === `${CONSOLE}/journal`);
    expect(texte(el.querySelector('[role=alert]'))).toBe('journal.periode');
    champ('operation', '');
    champ('du', '');
    appliquer();
    expect(http.expectOne((q) => q.url === `${CONSOLE}/journal`).request.params.toString()).toBe('au=2027-02-01');
  });

  it('sans entrée, le dit ; avec une suite, charge les entrées plus anciennes par curseur', () => {
    const { el, http, f } = ecran(INTEGRE, page([ENTREE], 18412));
    (el.querySelector('.suite button') as HTMLButtonElement).click();
    const r = http.expectOne((q) => q.url === `${CONSOLE}/journal`);
    expect(r.request.params.get('avant')).toBe('18412');
    r.flush(page([{ ...ENTREE, rang: 18411, acteur: 'systeme' }], null, { systeme: 'Système' }));
    f.detectChanges();
    expect(el.querySelectorAll('tbody tr').length).toBe(2);
    expect(texte(el.querySelectorAll('tbody tr')[1].querySelectorAll('td')[2])).toBe('Système');
    expect(texte(el.querySelectorAll('tbody tr')[0].querySelectorAll('td')[2])).withContext('noms déjà connus gardés').toBe('M. Roy');
    expect(el.querySelector('.suite')).toBeNull();
  });

  it('sans entrée correspondante, le dit au lieu d\'un tableau vide', () => {
    const { el } = ecran(INTEGRE, page([]));
    expect(texte(el.querySelector('.vs-vide'))).toBe('journal.vide');
    expect(el.querySelector('table')).toBeNull();
  });

  it('exporte le journal chaîné par le navigateur', () => {
    const { el, http } = ecran();
    const creer = spyOn(URL, 'createObjectURL').and.returnValue('blob:essai');
    const liberer = spyOn(URL, 'revokeObjectURL');
    const clic = spyOn(HTMLAnchorElement.prototype, 'click');
    (el.querySelector('.vs-actions button') as HTMLButtonElement).click();
    http.expectOne(`${CONSOLE}/journal/export`).flush(new Blob(['{}']));
    expect(creer).toHaveBeenCalled();
    expect(clic).toHaveBeenCalled();
    expect(liberer).toHaveBeenCalledWith('blob:essai');
  });

  it('une panne de lecture, de vérification ou d\'export est signalée', () => {
    const { el, http, f } = ecran('panne', 'panne');
    expect(texte(el.querySelector('[role=alert]'))).toBe('journal.erreur');
    expect(el.querySelector('table')).toBeNull();
    (el.querySelector('.vs-actions button') as HTMLButtonElement).click();
    http.expectOne(`${CONSOLE}/journal/export`).flush(new Blob(['x']), { status: 500, statusText: 'Erreur' });
    f.detectChanges();
    expect(texte(el.querySelector('[role=alert]'))).toBe('journal.erreurExport');
  });
});
