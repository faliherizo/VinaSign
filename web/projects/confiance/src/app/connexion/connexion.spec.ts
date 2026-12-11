import { TestBed } from '@angular/core/testing';
import { HttpTestingController } from '@angular/common/http/testing';
import { CLIENT_OIDC } from '@vinasign/commun';
import { fournisseursDeTest } from '../../../../commun/src/test-outils';
import { FauxClientOidc, utilisateur } from '../../../../commun/src/faux-client-oidc';
import { Connexion } from './connexion';
import { texte } from '../../essais';

describe('Connexion (console)', () => {
  function ecran(client: FauxClientOidc | null, entrees: Record<string, string> = {}): { el: HTMLElement; detecter: () => void } {
    spyOnProperty(navigator, 'language', 'get').and.returnValue('fr-CA');
    TestBed.configureTestingModule({ imports: [Connexion], providers: [...fournisseursDeTest(), { provide: CLIENT_OIDC, useValue: client }] });
    const f = TestBed.createComponent(Connexion);
    Object.entries(entrees).forEach(([k, v]) => f.componentRef.setInput(k, v));
    f.detectChanges();
    TestBed.inject(HttpTestingController).expectOne('i18n/fr.json').flush({});
    f.detectChanges();
    return { el: f.nativeElement as HTMLElement, detecter: () => f.detectChanges() };
  }

  it('sans fournisseur d\'identité, le dit', () => {
    expect(texte(ecran(null).el.querySelector('.bandeau'))).toBe('connexion.indisponible');
  });

  it('dit qu\'un rôle manque, en alerte', () => {
    expect(ecran(new FauxClientOidc(), { motif: 'role' }).el.querySelector('[role=alert]')?.textContent).toBe('connexion.role');
  });

  it('lance la connexion vers l\'écran demandé, la supervision à défaut ; nomme la personne déjà connectée', () => {
    const client = new FauxClientOidc();
    const { el, detecter } = ecran(client, { retour: '/journal' });
    (el.querySelector('button') as HTMLButtonElement).click();
    expect(client.appels).toEqual(['connexion /journal']);
    client.chargerUtilisateur(utilisateur(['auditeur-interne'], { name: 'Mia' }));
    detecter();
    expect(texte(el.querySelector('p'))).toBe('connexion.deja Mia');
  });

  it('sans retour demandé, rouvre la supervision', () => {
    const client = new FauxClientOidc();
    (ecran(client).el.querySelector('button') as HTMLButtonElement).click();
    expect(client.appels).toEqual(['connexion /supervision']);
  });
});
