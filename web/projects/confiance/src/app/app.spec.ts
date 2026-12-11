import { TestBed } from '@angular/core/testing';
import { HttpTestingController } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { CLIENT_OIDC, ConfigurationVinaSign } from '@vinasign/commun';
import { CONFIGURATION_TEST, fournisseursDeTest } from '../../../commun/src/test-outils';
import { FauxClientOidc, utilisateur } from '../../../commun/src/faux-client-oidc';
import { App } from './app';
import { texte } from '../essais';

describe('App (console de la confiance)', () => {
  const COMPLETE: ConfigurationVinaSign = { ...CONFIGURATION_TEST, environnement: 'laboratoire', portailUrl: 'https://portail.essai' };

  function cadre(client: FauxClientOidc | null, configuration = COMPLETE): { el: HTMLElement; detecter: () => void; http: HttpTestingController } {
    spyOnProperty(navigator, 'language', 'get').and.returnValue('fr-CA');
    TestBed.configureTestingModule({ imports: [App], providers: [...fournisseursDeTest(configuration), provideRouter([]), { provide: CLIENT_OIDC, useValue: client }] });
    const fixture = TestBed.createComponent(App);
    const http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
    http.expectOne('i18n/fr.json').flush({ 'environnement.laboratoire': 'Laboratoire', marque: 'VinaSign Confiance' });
    http.expectOne((r) => r.url.endsWith('/api/v1/referentiels/langue')).flush({ code: 'langue', libelle: 'Langue', langue: 'fr', valeurs: [] });
    fixture.detectChanges();
    return { el: fixture.nativeElement as HTMLElement, detecter: () => fixture.detectChanges(), http };
  }

  function roles(http: HttpTestingController, valeurs: { code: string; libelle: string }[] | null): void {
    const r = http.expectOne((q) => q.url.endsWith('/api/v1/referentiels/role-portail'));
    if (valeurs === null) {
      r.flush({}, { status: 500, statusText: 'Erreur' });
    } else {
      r.flush({ code: 'role-portail', libelle: 'Rôles', langue: 'fr', valeurs: valeurs.map((v, i) => ({ ...v, ordre: i, attributs: {} })) });
    }
  }

  it('montre toujours la marque et l\'environnement ; sans personne connectée, ni navigation ni déconnexion', () => {
    const { el, http } = cadre(null);
    roles(http, []);
    expect(texte(el.querySelector('.marque'))).toBe('VinaSign Confiance ! Laboratoire');
    expect(el.querySelector('.environnement')?.classList).toContain('alerte');
    expect(el.querySelector('nav')).toBeNull();
    expect(el.querySelector('.outils button')).toBeNull();
    expect(texte(el.querySelector('footer'))).toBe('pied.console');
  });

  it('sans environnement configuré, n\'affiche pas de badge', () => {
    const { el, http } = cadre(null, CONFIGURATION_TEST);
    roles(http, []);
    expect(el.querySelector('.environnement')).toBeNull();
  });

  it('nomme la personne et son rôle d\'après le référentiel, et n\'ouvre que les écrans de ses rôles', () => {
    const client = new FauxClientOidc();
    const { el, detecter, http } = cadre(client);
    roles(http, [{ code: 'officier-securite', libelle: 'Officier de sécurité' }, { code: 'auditeur-interne', libelle: 'Auditeur interne' }]);

    client.chargerUtilisateur(utilisateur(['auditeur-interne'], { name: 'Mia Roy' }));
    detecter();
    expect(texte(el.querySelector('.personne'))).toBe('Mia Roy — Auditeur interne');
    const liens = () => Array.from(el.querySelectorAll('nav a')).map((a) => a.getAttribute('href'));
    expect(liens()).toEqual(['/supervision', '/journal', 'https://portail.essai/confiance']);

    client.chargerUtilisateur(utilisateur(['officier-securite'], { name: 'Alex Tremblay' }));
    detecter();
    expect(liens()).toEqual(['/supervision', '/revocations', '/journal', 'https://portail.essai/confiance']);

    client.chargerUtilisateur(utilisateur(['operateur-enregistrement'], { name: 'Sam' }));
    detecter();
    expect(liens()).toEqual(['/supervision', 'https://portail.essai/cachets', 'https://portail.essai/confiance']);
    expect(texte(el.querySelector('.personne'))).withContext('rôle sans libellé : le nom seul').toBe('Sam');

    (el.querySelector('.outils button') as HTMLButtonElement).click();
    expect(client.appels).toContain('oubli');
  });

  it('sans rôle de console ni portail configuré, aucune navigation ; sans référentiel des rôles, le nom seul', () => {
    const client = new FauxClientOidc();
    const { el, detecter, http } = cadre(client, CONFIGURATION_TEST);
    roles(http, null);
    client.chargerUtilisateur(utilisateur(['preparateur'], { name: 'Lou' }));
    detecter();
    expect(el.querySelector('nav')).toBeNull();
    expect(texte(el.querySelector('.personne'))).toBe('Lou');
    client.chargerUtilisateur(utilisateur(['operateur-enregistrement'], { name: 'Lou' }));
    detecter();
    expect(Array.from(el.querySelectorAll('nav a')).map((a) => a.getAttribute('href'))).toEqual(['/supervision']);
  });
});
