import { Routes } from '@angular/router';
import { Accueil } from './accueil/accueil';
import { Referentiels } from './referentiels/referentiels';
import { Etat } from './etat/etat';
import { Inscription } from './inscription/inscription';
import { Connexion } from './connexion/connexion';
import { Facturation } from './facturation/facturation';
import { exigerRole } from '@vinasign/commun';
import { ListeEnveloppes } from './enveloppes/liste-enveloppes';
import { DocumentEnveloppe } from './enveloppes/document-enveloppe';
import { NouvelleEnveloppe } from './enveloppes/nouvelle-enveloppe';
import { Verification } from './verification/verification';
import { DemandesCachet } from './cachets/demandes-cachet';
import { FournisseursConfiance } from './fournisseurs/fournisseurs-confiance';
import { MarqueOrganisation } from './marque/marque';
import { CleOrganisation } from './cle/cle-organisation';
import { Modeles } from './modeles/modeles';

/** Rôles du portail (revendication « roles » du fournisseur d'identité, VS-ADR-009). */
export const ROLES = {
  administrateur: 'administrateur-organisation', preparateur: 'preparateur', auditeur: 'auditeur', operateur: 'operateur-enregistrement',
  plateforme: 'administrateur-plateforme',
};

export const routes: Routes = [
  { path: '', component: Accueil },
  { path: 'referentiels', component: Referentiels, title: 'referentiels.titre' },
  { path: 'etat', component: Etat, title: 'etat.titre' },
  { path: 'verifier', component: Verification, title: 'verification.titre' },
  // Chargés à la demande : écrans hors du parcours courant, sans alourdir le paquet initial (budget de 500 ko).
  { path: 'confiance', loadComponent: () => import('./ancres/ancres').then((m) => m.Ancres), title: 'ancres.titre' },
  { path: 'inscription', component: Inscription, title: 'inscription.titre' },
  { path: 'connexion', component: Connexion, title: 'connexion.titre' },
  { path: 'enveloppes', component: ListeEnveloppes, title: 'enveloppes.titre', canActivate: [exigerRole(ROLES.preparateur, ROLES.auditeur)] },
  { path: 'enveloppes/nouvelle', component: NouvelleEnveloppe, title: 'envoi.titre', canActivate: [exigerRole(ROLES.preparateur)] },
  { path: 'enveloppes/:id', component: DocumentEnveloppe, title: 'document.titre', canActivate: [exigerRole(ROLES.preparateur, ROLES.auditeur)] },
  { path: 'modeles', component: Modeles, title: 'modeles.titre', canActivate: [exigerRole(ROLES.preparateur, ROLES.auditeur)] },
  { path: 'facturation', component: Facturation, title: 'facturation.titre', canActivate: [exigerRole(ROLES.administrateur)] },
  { path: 'fournisseurs', component: FournisseursConfiance, title: 'fournisseurs.titre', canActivate: [exigerRole(ROLES.administrateur)] },
  { path: 'horodatage', loadComponent: () => import('./horodatage/horodatage').then((m) => m.Horodatage), title: 'horodatage.titre',
    canActivate: [exigerRole(ROLES.administrateur)] },
  { path: 'marque', component: MarqueOrganisation, title: 'marque.titre', canActivate: [exigerRole(ROLES.administrateur)] },
  { path: 'cle', component: CleOrganisation, title: 'cle.titre', canActivate: [exigerRole(ROLES.administrateur)] },
  { path: 'cachets', component: DemandesCachet, title: 'cachets.titre', canActivate: [exigerRole(ROLES.operateur)] },
  { path: 'liste-de-confiance', loadComponent: () => import('./liste-confiance/liste-confiance').then((m) => m.ListeConfiance),
    title: 'listeConfiance.titre', canActivate: [exigerRole(ROLES.plateforme)] },
  { path: '**', redirectTo: '' },
];
