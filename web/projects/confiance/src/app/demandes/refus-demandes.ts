import { typeProbleme } from '../console.api';

/**
 * Message de chaque refus de l'autorité d'enregistrement, par type de problème (RFC 9457) ; un autre type reste
 * générique. Ce sont les messages de l'écran, pas une liste métier : la décision reste celle du serveur.
 */
export const MESSAGES_REFUS_DEMANDE: Readonly<Record<string, string>> = {
  'approbateur-non-distinct': 'demandes.refus.nonDistinct',
  'demande-deja-decidee': 'demandes.refus.dejaDecidee',
  'motif-refus-inconnu': 'demandes.refus.motifInconnu',
  'cachet-sans-demande-en-attente': 'demandes.refus.plusEnAttente',
  'cachets-organisation-inactifs': 'demandes.inactif',
};

export function messageRefusDemande(erreur: unknown, defaut: string): string {
  return MESSAGES_REFUS_DEMANDE[typeProbleme(erreur)] ?? defaut;
}
