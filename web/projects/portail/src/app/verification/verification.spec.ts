import { ComponentFixture, TestBed } from '@angular/core/testing';
import { HttpTestingController } from '@angular/common/http/testing';
import { RapportVerification, Verification, verdict } from './verification';
import { fournisseursDeTest } from '../../../../commun/src/test-outils';

const SIGNE: RapportVerification = {
  integre: true, niveau: 'PAdES-B-LTA', surListeDeConfiance: true,
  signatures: [
    { signataire: 'CN=Cachet IQ', valide: true, horodatage: '2027-03-10T18:31:00Z', horodatageDeDocument: false, ancreDeConfiance: true, indication: 'total-passed', sousIndication: null },
    { signataire: 'CN=VinaSign Time', valide: true, horodatage: '2027-03-10T18:32:00Z', horodatageDeDocument: true, ancreDeConfiance: true, indication: 'indeterminate', sousIndication: 'try-later' },
  ],
};

describe('Verification (VinaSign Verify, VS-191)', () => {
  let fixture: ComponentFixture<Verification>;
  let http: HttpTestingController;
  let referentielsServis = false;

  beforeEach(() => {
    referentielsServis = false;
    spyOnProperty(navigator, 'language', 'get').and.returnValue('fr-CA');
    TestBed.configureTestingModule({ imports: [Verification], providers: fournisseursDeTest() });
    fixture = TestBed.createComponent(Verification);
    http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
    http.expectOne('i18n/fr.json').flush({});
  });

  function referentiels(echec = false): void {
    const ref = (code: string, valeurs: string[][]) => ({ code, libelle: code, langue: 'fr',
      valeurs: valeurs.map(([c, l], i) => ({ code: c, libelle: l, ordre: i + 1, attributs: {} })) });
    const corps: Record<string, object> = {
      'indication-validation': ref('indication-validation', [['total-passed', 'Valide'], ['indeterminate', 'Indéterminé']]),
      'sous-indication-validation': ref('sous-indication-validation', [['try-later', 'Statut absent']]),
    };
    for (const code of Object.keys(corps)) {
      const r = http.expectOne((q) => q.url.endsWith('/api/v1/referentiels/' + code));
      if (echec) {
        r.flush({}, { status: 503, statusText: 'x' });
        http.match((q) => q.url.includes('/api/v1/referentiels/'));
        return;
      }
      r.flush(corps[code]);
    }
  }

  afterEach(() => {
    if (!referentielsServis) {
      http.match((q) => q.url.includes('/api/v1/referentiels/'));
    }
    http.verify();
  });

  const el = () => fixture.nativeElement as HTMLElement;
  const pdf = () => new File(['%PDF-1.7'], 'contrat.pdf', { type: 'application/pdf' });

  function verifier(reponse: RapportVerification | { statut: number }): void {
    if (!referentielsServis) {
      referentiels();
      referentielsServis = true;
    }
    fixture.componentInstance.verifier(pdf());
    fixture.detectChanges();
    expect(el().querySelector('[role=status]')!.textContent).toContain('contrat.pdf');
    const requete = http.expectOne((r) => r.url.endsWith('/api/v1/verifications'));
    expect(requete.request.method).toBe('POST');
    expect(requete.request.headers.get('Content-Type')).toBe('application/pdf');
    expect(requete.request.body instanceof File).toBeTrue();
    if ('statut' in reponse) {
      requete.flush({}, { status: reponse.statut, statusText: 'x' });
    } else {
      requete.flush(reponse);
    }
    fixture.detectChanges();
  }

  it('déduit le verdict en langage clair, du plus grave au plus sûr', () => {
    expect(verdict({ ...SIGNE, signatures: [] })).toBe('sans-signature');
    expect(verdict({ ...SIGNE, integre: false, surListeDeConfiance: false })).toBe('modifie');
    expect(verdict({ ...SIGNE, surListeDeConfiance: false })).toBe('hors-liste');
    expect(verdict(SIGNE)).toBe('valide');
  });

  it('annonce un document valide, sa preuve autonome, chaque signature, et replie le rapport technique', () => {
    verifier(SIGNE);
    expect(el().querySelector('.verdict.valide[role=status]')!.textContent).toContain('verification.valide');
    expect(el().textContent).toContain('verification.autonome');
    const signatures = el().querySelectorAll('.signatures li');
    expect(signatures.length).toBe(1);
    expect(signatures[0].textContent).toContain('CN=Cachet IQ');
    expect(signatures[0].querySelector('time')!.getAttribute('datetime')).toBe('2027-03-10T18:31:00Z');
    const details = el().querySelector('details.technique') as HTMLDetailsElement;
    expect(details.open).toBeFalse();
    expect(details.querySelectorAll('tbody tr').length).toBe(5);
    expect(details.textContent).toContain('PAdES-B-LTA');
    expect(details.textContent).toContain('verification.horodatageDocument 2');
    expect(details.textContent).toContain('verification.etsi Valide');
    expect(details.textContent).toMatch(/Indéterminé\s+— Statut absent/);
    expect(el().querySelector('input[type=file]')).toBeNull();
  });

  it('alerte sur un document modifié, sans en lister les signatures, et dit quoi faire', () => {
    verifier({ ...SIGNE, integre: false, surListeDeConfiance: false, niveau: '' });
    expect(el().querySelector('.verdict.invalide[role=alert]')!.textContent).toContain('verification.modifie');
    expect(el().textContent).toContain('verification.modifieAction');
    expect(el().querySelector('.signatures')).toBeNull();
    expect(el().querySelector('details')!.textContent).toContain('—');
  });

  it('distingue un document intact signé hors de la liste de confiance, et un document sans signature', () => {
    verifier({ ...SIGNE, surListeDeConfiance: false, signatures: [{ ...SIGNE.signatures[0], ancreDeConfiance: false, horodatage: null }] });
    expect(el().querySelector('.verdict.attention[role=alert]')!.textContent).toContain('verification.horsListe');
    expect(el().textContent).not.toContain('verification.autonome');
    expect(el().querySelector('.signatures li time')).toBeNull();
    (el().querySelector('button.principal') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(el().querySelector('input[type=file]')).not.toBeNull();
    verifier({ integre: true, niveau: '', surListeDeConfiance: false, signatures: [] });
    expect(el().querySelector('.verdict.attention')!.textContent).toContain('verification.sansSignature');
  });

  it('valide sans horodatage de document : pas de preuve autonome annoncée', () => {
    verifier({ ...SIGNE, signatures: [SIGNE.signatures[0]] });
    expect(el().querySelector('.verdict.valide')).not.toBeNull();
    expect(el().textContent).not.toContain('verification.autonome');
  });

  for (const [statut, cle] of [[413, 'erreurTaille'], [400, 'erreurIllisible'], [415, 'erreurIllisible'], [422, 'erreurIllisible'],
    [429, 'erreurDebit'], [503, 'erreurService'], [0, 'erreurService']] as const) {
    it(`un refus ${statut} dit quoi faire, et le dépôt reste possible`, () => {
      verifier({ statut });
      expect(el().querySelector('.bandeau.erreur[role=alert]')!.textContent).toContain('verification.' + cle);
      expect((el().querySelector('input[type=file]') as HTMLInputElement).disabled).toBeFalse();
    });
  }

  it('sans référentiel, le code de validation s\'affiche tel quel', () => {
    referentiels(true);
    referentielsServis = true;
    verifier(SIGNE);
    expect(el().querySelector('details')!.textContent).toContain('verification.etsi total-passed');
  });

  it('vérifie le fichier choisi au clavier ou déposé, et ignore une sélection vide', () => {
    referentiels();
    const composant = fixture.componentInstance as unknown as Record<string, (e: unknown) => void>;
    const espion = spyOn(fixture.componentInstance, 'verifier');
    const champ = el().querySelector('input[type=file]') as HTMLInputElement;
    const liste = new DataTransfer();
    liste.items.add(pdf());
    champ.files = liste.files;
    champ.dispatchEvent(new Event('change'));
    expect(espion).toHaveBeenCalledTimes(1);
    expect(champ.value).toBe('');
    champ.files = new DataTransfer().files;
    champ.dispatchEvent(new Event('change'));
    expect(espion).toHaveBeenCalledTimes(1);
    const zone = el().querySelector('.depot')!;
    const survol = new DragEvent('dragover', { cancelable: true });
    zone.dispatchEvent(survol);
    expect(survol.defaultPrevented).toBeTrue();
    const depot = { preventDefault: jasmine.createSpy('preventDefault'), dataTransfer: { files: [pdf()] } };
    composant['deposer'](depot);
    expect(depot.preventDefault).toHaveBeenCalled();
    expect(espion).toHaveBeenCalledTimes(2);
    const vide = new DragEvent('drop', { cancelable: true });
    composant['deposer'](vide);
    expect(vide.defaultPrevented).toBeTrue();
    expect(espion).toHaveBeenCalledTimes(2);
  });
});
