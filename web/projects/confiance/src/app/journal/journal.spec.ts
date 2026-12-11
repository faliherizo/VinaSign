import { HttpTestingController, TestRequest } from '@angular/common/http/testing';
import { EntreeJournal, JournalConsulte, VerdictExportJournal, VerificationJournal } from '../console.api';
import { CONSOLE, monter, texte } from '../../essais';
import { Journal } from './journal';

const TYPES = [{ code: 'revocation-confirmee', libelles: { fr: 'Révocation confirmée' }, attributs: {} },
  { code: 'crl-publiee', libelles: { fr: 'CRL publiée' }, attributs: {} }];
const ENTREE: EntreeJournal = { rang: 18412, instant: '2027-03-10T14:31:02Z', operation: 'revocation-confirmee', acteur: 'officier-b',
  objet: 'signatures.4f2a910c7d13e855', details: {}, precedente: '77d0', empreinte: '9c1e' + '0'.repeat(56) + 'a04b' };
const INTEGRE: VerificationJournal = { integre: true, entrees: 18412, rupture: null, tete: 'ab', dernierAncrage: '2027-03-10T10:00:00Z' };

const VERIFICATION = `${CONSOLE}/journal/export/verification`;
const SCELLE: VerdictExportJournal = { format: 'vinasign-journal-confiance/2', verdict: 'integre', entrees: 3, premierRang: 1, dernierRang: 3,
  rupture: null, rangJetonInvalide: null, scelle: true, sceau: { valide: true, instant: '2027-03-10T15:00:00Z', motif: null },
  ancrages: [{ rang: 2, valide: true, instant: '2027-03-10T10:00:00Z', motif: null }, { rang: 3, valide: false, instant: null, motif: 'jeton-illisible' }] };

/** Attend une lecture asynchrone du navigateur (File.text(), Blob.text()), en rafraîchissant l'écran. */
async function attendre(condition: () => boolean, f: { detectChanges(): void }): Promise<void> {
  for (let essai = 0; essai < 200 && !condition(); essai++) {
    await new Promise((fin) => setTimeout(fin, 5));
    f.detectChanges();
  }
}

/** Requête de vérification, une fois le fichier lu par le navigateur. */
async function soumise(http: HttpTestingController): Promise<TestRequest> {
  for (let essai = 0; essai < 200; essai++) {
    const requetes = http.match(VERIFICATION);
    if (requetes.length > 0) {
      return requetes[0];
    }
    await new Promise((fin) => setTimeout(fin, 5));
  }
  throw new Error('vérification jamais soumise');
}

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

  it('une panne de lecture, de vérification ou d\'export est signalée', async () => {
    const { el, http, f } = ecran('panne', 'panne');
    expect(texte(el.querySelector('[role=alert]'))).toBe('journal.erreur');
    expect(el.querySelector('table')).toBeNull();
    (el.querySelector('.vs-actions button') as HTMLButtonElement).click();
    http.expectOne(`${CONSOLE}/journal/export`).flush(new Blob(['x']), { status: 500, statusText: 'Erreur' });
    await attendre(() => el.querySelector('[role=alert]')?.textContent?.trim() === 'journal.erreurExport', f);
    expect(texte(el.querySelector('[role=alert]'))).toBe('journal.erreurExport');
  });

  it('un export que VinaSign Time n\'a pas pu sceller le dit, le problème étant relu depuis la réponse binaire', async () => {
    const { el, http, f } = ecran();
    (el.querySelector('.vs-actions button') as HTMLButtonElement).click();
    http.expectOne(`${CONSOLE}/journal/export`).flush(new Blob([JSON.stringify({ type: 'https://vinasign.ca/problemes/horodatage-indisponible' })],
      { type: 'application/problem+json' }), { status: 409, statusText: 'Conflict' });
    await attendre(() => el.querySelector('[role=alert]') !== null, f);
    expect(texte(el.querySelector('[role=alert]'))).toBe('refus.horodatageIndisponible');
  });

  it('un export sans réponse lisible (réseau coupé, corps illisible) reste une panne générique', async () => {
    const { el, http, f } = ecran();
    const bouton = el.querySelector('.vs-actions button') as HTMLButtonElement;
    bouton.click();
    http.expectOne(`${CONSOLE}/journal/export`).error(new ProgressEvent('error'));
    f.detectChanges();
    expect(texte(el.querySelector('[role=alert]'))).toBe('journal.erreurExport');
    spyOn(Blob.prototype, 'text').and.returnValue(Promise.reject(new Error('lecture')));
    bouton.click();
    http.expectOne(`${CONSOLE}/journal/export`).flush(new Blob(['{}']), { status: 500, statusText: 'Erreur' });
    await new Promise((fin) => setTimeout(fin, 10));
    f.detectChanges();
    expect(texte(el.querySelector('[role=alert]'))).toBe('journal.erreurExport');
  });

  describe('Vérifier un export', () => {
    function panneau() {
      const m = ecran();
      const choisir = (fichier: File | null) => {
        const champ = m.el.querySelector('#fichier-export') as HTMLInputElement;
        const transfert = new DataTransfer();
        if (fichier !== null) {
          transfert.items.add(fichier);
        }
        champ.files = transfert.files;
        champ.dispatchEvent(new Event('change'));
        m.f.detectChanges();
      };
      const verifier = () => {
        (m.el.querySelector('.verification form') as HTMLFormElement).dispatchEvent(new Event('submit'));
        m.f.detectChanges();
      };
      const fichier = (contenu = '{"format":"vinasign-journal-confiance/2"}') => new File([contenu], 'journal-confiance.json', { type: 'application/json' });
      const repondre = async (reponse: VerdictExportJournal) => {
        verifier();
        const r = await soumise(m.http);
        r.flush(reponse);
        m.f.detectChanges();
        return r;
      };
      return { ...m, choisir, verifier, fichier, repondre, panneau: () => m.el.querySelector('.verification') as HTMLElement };
    }

    it('offre un champ de fichier natif étiqueté, et ne soumet rien au choix du fichier (3.2.2)', () => {
      const { el, http, choisir, fichier } = panneau();
      expect(texte(el.querySelector('.verification h2'))).toBe('journal.verifier.titre');
      const champ = el.querySelector('#fichier-export') as HTMLInputElement;
      expect(champ.type).toBe('file');
      expect(champ.accept).toBe('.json,application/json');
      expect(champ.getAttribute('aria-describedby')).toBeNull();
      expect(texte(el.querySelector('label[for=fichier-export]'))).toBe('journal.verifier.fichier');
      expect(texte(el.querySelector('.verification button[type=submit]'))).toBe('journal.verifier.bouton');
      choisir(fichier());
      http.expectNone(VERIFICATION);
    });

    it('sans fichier choisi, une alerte dit quoi faire et rien n\'est envoyé', () => {
      const { http, verifier, panneau: p } = panneau();
      verifier();
      http.expectNone(VERIFICATION);
      expect(texte(p().querySelector('[role=alert]'))).toBe('journal.verifier.choisir');
      expect(p().querySelector('#fichier-export')?.getAttribute('aria-describedby')).toBe('erreur-verification');
    });

    it('envoie le contenu brut du fichier, et annonce un export scellé intègre avec ses jetons d\'ancrage', async () => {
      const { choisir, fichier, repondre, panneau: p } = panneau();
      choisir(fichier('{"format":"vinasign-journal-confiance/2","entrees":[]}'));
      const r = await repondre(SCELLE);
      expect(r.request.body).toBe('{"format":"vinasign-journal-confiance/2","entrees":[]}');
      const bandeau = p().querySelector('.bandeau.succes[role=status]')!;
      expect(texte(bandeau.querySelector('strong'))).toBe('✓ journal.verdict.integre 3 journal.controle.entrees');
      const lignes = Array.from(bandeau.querySelectorAll('p')).map((l) => texte(l));
      expect(lignes[0]).toBe('journal.controle.du 1 journal.controle.au 3.');
      expect(lignes[1]).toMatch(/^1 journal\.controle\.ancragesValides journal\.controle\.sceau .*2027.*\.$/);
      expect(p().querySelector('[role=alert]')).toBeNull();
      const cellules = Array.from(p().querySelectorAll('table.cartes tbody tr')).map((tr) => Array.from(tr.querySelectorAll('td')).map((c) => texte(c)));
      expect(cellules).toEqual([['2', '✓ journal.controle.valide', '2027-03-10 10:00:00', '—'], ['3', '✕ journal.controle.invalide', '—', 'journal.motif.jeton-illisible']]);
      expect(p().querySelector('td')?.getAttribute('data-libelle')).toBe('journal.controle.rang');
      expect(texte(p().querySelector('table caption'))).toBe('journal.controle.ancrages');
    });

    it('un ancien export non scellé est dit intègre mais non scellé, sans tableau de jetons ni plage vide', async () => {
      const { choisir, fichier, repondre, panneau: p } = panneau();
      choisir(fichier());
      await repondre({ ...SCELLE, format: 'vinasign-journal-confiance/1', entrees: 0, premierRang: null, dernierRang: null, scelle: false, sceau: null, ancrages: [] });
      expect(Array.from(p().querySelectorAll('.bandeau.succes p')).map((l) => texte(l))).toEqual(['journal.controle.nonScelle']);
      expect(p().querySelector('table')).toBeNull();
    });

    it('un export scellé sans instant de sceau ne l\'invente pas', async () => {
      const { choisir, fichier, repondre, panneau: p } = panneau();
      choisir(fichier());
      await repondre({ ...SCELLE, sceau: null });
      expect(texte(p().querySelectorAll('.bandeau.succes p')[1])).toBe('1 journal.controle.ancragesValides journal.controle.sceau —.');
    });

    it('un export altéré est une alerte qui nomme le rang rompu et dit quoi faire', async () => {
      const { choisir, fichier, repondre, panneau: p } = panneau();
      choisir(fichier());
      await repondre({ ...SCELLE, verdict: 'rupture', rupture: 2 });
      const alerte = p().querySelector('.bandeau.erreur[role=alert]')!;
      expect(texte(alerte.querySelector('strong'))).toBe('✕ journal.verdict.rupture 2');
      expect(Array.from(alerte.querySelectorAll('p')).map((l) => texte(l))).toEqual(['journal.verdictAide.rupture']);
      expect(p().querySelector('[role=status]')).toBeNull();
    });

    it('un jeton d\'ancrage invalide est nommé par son rang et son motif, dans l\'alerte et dans le tableau, sans la seule couleur', async () => {
      const { choisir, fichier, repondre, panneau: p } = panneau();
      choisir(fichier());
      await repondre({ ...SCELLE, verdict: 'jeton-invalide', rangJetonInvalide: 3,
        ancrages: [SCELLE.ancrages[0], { rang: 3, valide: false, instant: '2027-03-10T11:00:00Z', motif: 'signature-invalide' }] });
      const alerte = p().querySelector('.bandeau.erreur[role=alert]')!;
      expect(texte(alerte.querySelector('strong'))).toBe('✕ journal.verdict.jeton-invalide 3');
      expect(Array.from(alerte.querySelectorAll('p')).map((l) => texte(l)))
        .toEqual(['journal.controle.motif journal.motif.signature-invalide', 'journal.verdictAide.jeton-invalide']);
      const fautive = Array.from(p().querySelectorAll('tbody tr')[1].querySelectorAll('td')).map((c) => texte(c));
      expect(fautive).toEqual(['3', '✕ journal.controle.invalide', '2027-03-10 11:00:00', 'journal.motif.signature-invalide']);
    });

    it('un jeton invalide absent des ancrages rendus n\'a pas de motif inventé', async () => {
      const { choisir, fichier, repondre, panneau: p } = panneau();
      choisir(fichier());
      await repondre({ ...SCELLE, verdict: 'jeton-invalide', rangJetonInvalide: 9 });
      expect(Array.from(p().querySelectorAll('.bandeau.erreur p')).map((l) => texte(l))).toEqual(['journal.verdictAide.jeton-invalide']);
    });

    it('un sceau invalide est une alerte avec son motif, sans rang ; sans contrôle du sceau, sans motif', async () => {
      const { choisir, fichier, repondre, panneau: p } = panneau();
      choisir(fichier());
      await repondre({ ...SCELLE, verdict: 'sceau-invalide', sceau: { valide: false, instant: null, motif: 'empreinte-differente' } });
      const alerte = () => p().querySelector('.bandeau.erreur[role=alert]')!;
      expect(texte(alerte().querySelector('strong'))).toBe('✕ journal.verdict.sceau-invalide');
      expect(texte(alerte().querySelector('p'))).toBe('journal.controle.motif journal.motif.empreinte-differente');
      await repondre({ ...SCELLE, verdict: 'sceau-invalide', sceau: null });
      expect(Array.from(alerte().querySelectorAll('p')).map((l) => texte(l))).toEqual(['journal.verdictAide.sceau-invalide']);
    });

    it('un verdict inconnu reste une alerte, sans rang ni motif', async () => {
      const { choisir, fichier, repondre, panneau: p } = panneau();
      choisir(fichier());
      await repondre({ ...SCELLE, verdict: 'autre', ancrages: [] });
      expect(texte(p().querySelector('.bandeau.erreur strong'))).toBe('✕ journal.verdict.autre');
      expect(p().querySelector('table')).toBeNull();
    });

    it('un fichier illisible ou trop volumineux dit quoi corriger ; une autre panne reste générique', async () => {
      const { choisir, fichier, verifier, http, f, panneau: p } = panneau();
      choisir(fichier('pas du json'));
      const cas: [object, number, string][] = [
        [{ type: 'https://vinasign.ca/problemes/export-journal-illisible' }, 422, 'refus.exportIllisible'],
        [{ type: 'https://vinasign.ca/problemes/export-journal-trop-volumineux' }, 422, 'refus.exportTropVolumineux'],
        [{}, 500, 'journal.verifier.erreur'],
      ];
      for (const [corps, statut, message] of cas) {
        verifier();
        (await soumise(http)).flush(corps, { status: statut, statusText: 'Refus' });
        f.detectChanges();
        expect(texte(p().querySelector('[role=alert]'))).toBe(message);
        expect(p().querySelector('.bandeau.succes, .bandeau.erreur strong')).toBeNull();
      }
    });

    it('un fichier que le navigateur ne peut lire le dit, sans rien envoyer', async () => {
      const { choisir, fichier, verifier, http, f, panneau: p } = panneau();
      const illisible = fichier();
      spyOn(illisible, 'text').and.returnValue(Promise.reject(new Error('lecture')));
      choisir(illisible);
      verifier();
      await attendre(() => p().querySelector('[role=alert]') !== null, f);
      http.expectNone(VERIFICATION);
      expect(texte(p().querySelector('[role=alert]'))).toBe('journal.verifier.lecture');
    });

    it('choisir un autre fichier efface le verdict précédent ; sans fichier, le clic ramène l\'alerte', async () => {
      const { choisir, fichier, repondre, verifier, http, panneau: p } = panneau();
      choisir(fichier());
      await repondre(SCELLE);
      expect(p().querySelector('.bandeau.succes')).not.toBeNull();
      choisir(null);
      expect(p().querySelector('.bandeau, table')).toBeNull();
      verifier();
      http.expectNone(VERIFICATION);
      expect(texte(p().querySelector('[role=alert]'))).toBe('journal.verifier.choisir');
    });
  });
});
