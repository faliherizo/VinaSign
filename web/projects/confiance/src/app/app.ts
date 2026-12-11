import { Component, inject } from '@angular/core';
import { toObservable, toSignal } from '@angular/core/rxjs-interop';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { CONFIGURATION, LangueService, ListeReferentiel, ReferentielService, SessionPortail, TraductionService, UtilisateurPortail } from '@vinasign/commun';
import { catchError, of, switchMap } from 'rxjs';
import { ROLES } from './app.routes';

/**
 * Cadre de la console : marque et environnement toujours visibles, rôle de la personne connectée (libellé du référentiel
 * role-portail), navigation selon les rôles. Les demandes de cachet et les ancres publiées vivent dans le portail.
 */
@Component({
  selector: 'app-root',
  imports: [RouterOutlet, RouterLink, RouterLinkActive, ListeReferentiel],
  templateUrl: './app.html',
  styleUrl: './app.css',
})
export class App {
  protected readonly configuration = inject(CONFIGURATION);
  protected readonly langues = inject(LangueService);
  protected readonly i18n = inject(TraductionService);
  protected readonly session = inject(SessionPortail);
  protected readonly roles = ROLES;
  private readonly referentiels = inject(ReferentielService);
  private readonly rolesPortail = toSignal(toObservable(this.langues.langue).pipe(
    switchMap((langue) => this.referentiels.referentiel('role-portail', langue).pipe(catchError(() => of(null))))));

  /** Nom de la personne et libellé de son rôle de console, le plus large d'abord ; son nom seul à défaut. */
  protected qui(u: UtilisateurPortail): string {
    const role = Object.values(ROLES).find((r) => u.roles.includes(r));
    const libelle = this.rolesPortail()?.valeurs.find((v) => v.code === role)?.libelle;
    return libelle ? `${u.nom} — ${libelle}` : u.nom;
  }

  protected lecteur(): boolean {
    return Object.values(ROLES).some((r) => this.session.aLeRole(r));
  }
}
