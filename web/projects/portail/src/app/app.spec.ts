import { TestBed } from '@angular/core/testing';
import { HttpTestingController } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { App } from './app';
import { routes } from './app.routes';
import { fournisseursDeTest } from '../../../commun/src/test-outils';
import { CLIENT_OIDC } from '@vinasign/commun';
import { FauxClientOidc, utilisateur } from '../../../commun/src/faux-client-oidc';
import { Ancres } from './ancres/ancres';
import { Horodatage } from './horodatage/horodatage';
import { ListeConfiance } from './liste-confiance/liste-confiance';

describe('App (portail)', () => {
  function cadre(client: FauxClientOidc | null): { el: HTMLElement; detecter: () => void } {
    spyOnProperty(navigator, 'language', 'get').and.returnValue('fr-CA');
    TestBed.configureTestingModule({ imports: [App], providers: [...fournisseursDeTest(), provideRouter(routes), { provide: CLIENT_OIDC, useValue: client }] });
    const fixture = TestBed.createComponent(App);
    const http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
    http.expectOne('i18n/fr.json').flush({ 'nav.accueil': 'Accueil', evitement: 'Aller au contenu', 'nav.facturation': 'Facturation' });
    http.expectOne((r) => r.url.endsWith('/api/v1/referentiels/langue')).flush({ code: 'langue', libelle: 'Langue', langue: 'fr', valeurs: [] });
    fixture.detectChanges();
    return { el: fixture.nativeElement as HTMLElement, detecter: () => fixture.detectChanges() };
  }

  it('affiche le lien d\'évitement, la navigation traduite et le choix de langue par référentiel', () => {
    const { el } = cadre(null);
    expect(el.querySelector('.evitement')?.textContent).toBe('Aller au contenu');
    expect(el.querySelector('nav a')?.textContent).toBe('Accueil');
    expect(el.querySelector('vs-liste-referentiel label')?.textContent).toBe('Langue');
    expect(el.querySelector('main#contenu')).not.toBeNull();
    expect(el.querySelector('.outils button')).toBeNull();
    expect(el.querySelector('a[href="/confiance"]')?.textContent).withContext('page publique des ancres').toBe('nav.ancres');
    expect(el.querySelector('a[href="/horodatage"]')).toBeNull();
  });

  it('offre la même aide au pied de chaque écran : l\'état du service', () => {
    const { el } = cadre(null);
    const pied = el.querySelector('footer.pied')!;
    expect(pied.querySelector('a')?.getAttribute('href')).toBe('/etat');
    expect(pied.textContent).toContain('pied.aide');
  });

  it('offre la connexion, puis nomme la personne, n\'ouvre la facturation qu\'à l\'administrateur et permet de se déconnecter', async () => {
    const client = new FauxClientOidc();
    const { el, detecter } = cadre(client);
    (el.querySelector('.outils button') as HTMLButtonElement).click();
    expect(client.appels).toEqual(['connexion /']);
    expect(el.querySelector('a[href="/facturation"]')).toBeNull();
    expect(el.querySelector('a[href="/inscription"]')).not.toBeNull();

    client.chargerUtilisateur(utilisateur(['preparateur'], { name: 'Alix' }));
    detecter();
    expect(el.querySelector('.personne')?.textContent).toBe('Alix');
    expect(el.querySelector('a[href="/facturation"]')).toBeNull();
    expect(el.querySelector('a[href="/inscription"]')).toBeNull();

    expect(el.querySelector('a[href="/cachets"]')).toBeNull();

    client.chargerUtilisateur(utilisateur(['operateur-enregistrement'], { name: 'Alix' }));
    detecter();
    expect(el.querySelector('a[href="/cachets"]')?.textContent).toBe('nav.cachets');
    expect(el.querySelector('a[href="/facturation"]')).toBeNull();
    expect(el.querySelector('a[href="/fournisseurs"]')).toBeNull();

    expect(el.querySelector('a[href="/liste-de-confiance"]')).toBeNull();

    client.chargerUtilisateur(utilisateur(['administrateur-plateforme'], { name: 'Alix' }));
    detecter();
    expect(el.querySelector('a[href="/liste-de-confiance"]')?.textContent).toBe('nav.listeConfiance');
    expect(el.querySelector('a[href="/facturation"]')).toBeNull();

    client.chargerUtilisateur(utilisateur(['administrateur-organisation'], { name: 'Alix' }));
    detecter();
    expect(el.querySelector('a[href="/facturation"]')?.textContent).toBe('Facturation');
    expect(el.querySelector('a[href="/fournisseurs"]')).not.toBeNull();
    expect(el.querySelector('a[href="/horodatage"]')?.textContent).toBe('nav.horodatage');
    expect(el.querySelector('a[href="/cachets"]')).toBeNull();
    (el.querySelector('.outils button') as HTMLButtonElement).click();
    await Promise.resolve();
    detecter();
    expect(client.appels).toContain('deconnexion');
    expect(el.querySelector('.personne')).toBeNull();
  });

  it("charge à la demande les écrans des ancres, de l'horodatage et de la liste de confiance", async () => {
    const charger = (chemin: string) => routes.find((r) => r.path === chemin)?.loadComponent?.();
    expect(await charger('confiance')).toBe(Ancres);
    expect(await charger('horodatage')).toBe(Horodatage);
    expect(await charger('liste-de-confiance')).toBe(ListeConfiance);
  });
});
