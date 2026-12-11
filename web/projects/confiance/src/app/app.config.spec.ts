import { ApplicationInitStatus } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { CLIENT_OIDC, CONFIGURATION } from '@vinasign/commun';
import { FauxClientOidc } from '../../../commun/src/faux-client-oidc';
import { CONFIGURATION_TEST } from '../../../commun/src/test-outils';
import { configurationApplication, demarrerSession } from './app.config';
import { ROLES, routes } from './app.routes';

describe('configurationApplication (console)', () => {
  type Fournisseur = { provide?: unknown; useValue?: unknown };

  it('injecte la configuration ; le client OIDC n\'existe qu\'avec un fournisseur d\'identité', () => {
    const sans = configurationApplication(CONFIGURATION_TEST).providers as Fournisseur[];
    expect(sans.find((f) => f.provide === CONFIGURATION)?.useValue).toBe(CONFIGURATION_TEST);
    expect(sans.find((f) => f.provide === CLIENT_OIDC)?.useValue).toBeNull();
    const avec = configurationApplication({ ...CONFIGURATION_TEST, connexion: { emetteur: 'https://idp.x', client: 'vinasign-console', portees: 'openid' } })
      .providers as Fournisseur[];
    expect(avec.find((f) => f.provide === CLIENT_OIDC)?.useValue).not.toBeNull();
  });

  it('tente la session du fournisseur avant la première navigation', async () => {
    const client = new FauxClientOidc();
    TestBed.configureTestingModule({ providers: configurationApplication(CONFIGURATION_TEST, client).providers });
    await TestBed.inject(ApplicationInitStatus).donePromise;
    expect(client.appels).toEqual(['silencieuse']);
  });

  it('rouvre l\'écran demandé après le retour du fournisseur, rien sinon', async () => {
    const remplacees: string[] = [];
    const historique = { replaceState: (_d: unknown, _t: string, url: string) => remplacees.push(url) } as unknown as History;
    const session = { demarrer: (url: string) => Promise.resolve(url.includes('retour') ? '/journal' : null) };
    await demarrerSession(session as never, { href: 'https://console.x/connexion/retour?code=1' } as Location, historique);
    await demarrerSession(session as never, { href: 'https://console.x/supervision' } as Location, historique);
    expect(remplacees).toEqual(['/journal']);
  });

  it('garde chaque écran par les rôles de la plateforme ; la racine ouvre la supervision', () => {
    expect(routes.find((r) => r.path === '')?.redirectTo).toBe('supervision');
    expect(routes.find((r) => r.path === 'supervision')?.canActivate?.length).toBe(1);
    expect(Object.values(ROLES)).toEqual(['officier-securite', 'operateur-enregistrement', 'auditeur-interne']);
  });
});
