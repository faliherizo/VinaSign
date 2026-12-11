import { TestBed } from '@angular/core/testing';
import { HttpTestingController } from '@angular/common/http/testing';
import { LangueService } from '@vinasign/commun';
import { fournisseursDeTest } from '../../../commun/src/test-outils';
import { ReferentielsConsole } from './referentiels-console';
import { CONSOLE, ETATS, MOTIFS } from '../essais';

describe('ReferentielsConsole', () => {
  let ref: ReferentielsConsole;
  let http: HttpTestingController;

  beforeEach(() => {
    spyOnProperty(navigator, 'language', 'get').and.returnValue('fr-CA');
    TestBed.configureTestingModule({ providers: fournisseursDeTest() });
    ref = TestBed.inject(ReferentielsConsole);
    http = TestBed.inject(HttpTestingController);
  });

  it('charge chaque type une seule fois et nomme chaque valeur dans la langue courante, sinon une autre, sinon son code', () => {
    ref.valeurs('etat-service-confiance');
    ref.valeurs('etat-service-confiance');
    http.expectOne(`${CONSOLE}/referentials/etat-service-confiance`).flush([...ETATS, { code: 'muet', libelles: {}, attributs: {} }]);
    expect(ref.libelle('etat-service-confiance', 'emet')).toBe('Émet des jetons');
    TestBed.inject(LangueService).choisir('en');
    expect(ref.libelle('etat-service-confiance', 'emet')).toBe('Issuing tokens');
    expect(ref.libelle('etat-service-confiance', 'refuse')).toBe("Refuse d'émettre");
    expect(ref.libelle('etat-service-confiance', 'muet')).toBe('muet');
    expect(ref.libelle('etat-service-confiance', 'absent')).toBe('absent');
  });

  it('double chaque état d\'un symbole ; une tonalité absente ou inconnue est neutre', () => {
    ref.valeurs('etat-service-confiance');
    http.expectOne(`${CONSOLE}/referentials/etat-service-confiance`).flush([...ETATS, { code: 'bizarre', libelles: { fr: 'Bizarre' }, attributs: { tonalite: 'rose' } }]);
    expect(ref.etat('emet')).toEqual({ tonalite: 'succes', texte: '✓ Émet des jetons' });
    expect(ref.etat('refuse').texte).toBe("✕ Refuse d'émettre");
    expect(ref.etat('ecartee').texte).toBe('! Écartée');
    expect(ref.etat('bizarre')).toEqual({ tonalite: 'neutre', texte: '• Bizarre' });
    expect(ref.tonalite('inconnu')).toBe('neutre');
  });

  it('lit la description du motif dans la langue courante, vide si elle manque', () => {
    ref.valeurs('motif-revocation');
    http.expectOne(`${CONSOLE}/referentials/motif-revocation`).flush(MOTIFS);
    expect(ref.description(MOTIFS[0])).toContain('clé privée');
    TestBed.inject(LangueService).choisir('en');
    expect(ref.description(MOTIFS[0])).toBe('The private key is known.');
    expect(ref.description(MOTIFS[1])).toBe('');
  });

  it('un type qui n\'a pas pu être lu sera redemandé', () => {
    ref.valeurs('type-operation-confiance');
    http.expectOne(`${CONSOLE}/referentials/type-operation-confiance`).flush({}, { status: 503, statusText: 'Indisponible' });
    expect(ref.valeurs('type-operation-confiance')()).toEqual([]);
    http.expectOne(`${CONSOLE}/referentials/type-operation-confiance`).flush([]);
  });
});
