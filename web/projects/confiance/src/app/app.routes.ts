import { Routes } from '@angular/router';
import { exigerRole } from '@vinasign/commun';
import { Connexion } from './connexion/connexion';
import { Supervision } from './supervision/supervision';
import { Revocations } from './revocations/revocations';
import { RevocationAConfirmer } from './revocations/revocation-a-confirmer';
import { Journal } from './journal/journal';
import { Demandes } from './demandes/demandes';
import { DemandeADecider } from './demandes/demande-a-decider';
import { ROLES } from './roles';

export { ROLES } from './roles';
const LECTEURS = [ROLES.officier, ROLES.operateur, ROLES.auditeur];

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'supervision' },
  { path: 'connexion', component: Connexion, title: 'connexion.titre' },
  { path: 'supervision', component: Supervision, title: 'supervision.titre', canActivate: [exigerRole(...LECTEURS)] },
  { path: 'demandes', component: Demandes, title: 'demandes.titre', canActivate: [exigerRole(ROLES.operateur)] },
  { path: 'demandes/:id', component: DemandeADecider, title: 'demandes.titre', canActivate: [exigerRole(ROLES.operateur)] },
  { path: 'revocations', component: Revocations, title: 'revocation.titre', canActivate: [exigerRole(ROLES.officier)] },
  { path: 'revocations/:id', component: RevocationAConfirmer, title: 'controle.titre', canActivate: [exigerRole(ROLES.officier)] },
  { path: 'journal', component: Journal, title: 'journal.titre', canActivate: [exigerRole(ROLES.officier, ROLES.auditeur)] },
  { path: '**', redirectTo: 'supervision' },
];
