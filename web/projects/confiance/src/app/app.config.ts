import { ApplicationConfig, inject, provideAppInitializer, provideBrowserGlobalErrorListeners, provideZoneChangeDetection } from '@angular/core';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { TitleStrategy, provideRouter, withComponentInputBinding, withInMemoryScrolling } from '@angular/router';
import { CLIENT_OIDC, CONFIGURATION, ClientOidc, ConfigurationVinaSign, SessionPortail, TitreTraduit, creerClientOidc, jetonIntercepteur } from '@vinasign/commun';
import { routes } from './app.routes';

/** Termine une connexion revenue du fournisseur avant la première navigation, puis rouvre l'écran demandé. */
export async function demarrerSession(session: SessionPortail, adresse: Location = window.location, historique: History = history): Promise<void> {
  const retour = await session.demarrer(adresse.href);
  if (retour !== null) {
    historique.replaceState(null, '', retour);
  }
}

/** Fournisseurs de la console ; la configuration lue à l'exécution est injectée partout. */
export function configurationApplication(configuration: ConfigurationVinaSign,
                                         client: ClientOidc | null = configuration.connexion ? creerClientOidc(configuration.connexion, window.location.origin) : null): ApplicationConfig {
  return {
    providers: [
      provideBrowserGlobalErrorListeners(),
      provideZoneChangeDetection({ eventCoalescing: true }),
      provideRouter(routes, withComponentInputBinding(), withInMemoryScrolling({ anchorScrolling: 'enabled' })),
      { provide: TitleStrategy, useExisting: TitreTraduit },
      provideHttpClient(withInterceptors([jetonIntercepteur])),
      { provide: CONFIGURATION, useValue: configuration },
      { provide: CLIENT_OIDC, useValue: client },
      provideAppInitializer(() => demarrerSession(inject(SessionPortail))),
    ],
  };
}
