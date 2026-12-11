import { typeProbleme } from '../console.api';

/**
 * Message de chaque refus des services de confiance, par type de problème (RFC 9457) ; un autre type reste générique.
 * Ce sont les messages de l'écran, pas une liste métier : les décisions restent celles du service.
 */
export const MESSAGES_REFUS: Readonly<Record<string, string>> = {
  'meme-personne': 'refus.memePersonne',
  'habilitation-insuffisante': 'refus.habilitation',
  'operation-deja-decidee': 'refus.dejaDecidee',
  'revocation-refusee': 'refus.revocation',
  'parametres-confiance-invalides': 'refus.parametres',
  'confiance-introuvable': 'refus.introuvable',
  'console-confiance-inactive': 'console.inactive',
  'horodatage-indisponible': 'refus.horodatageIndisponible',
  'export-journal-illisible': 'refus.exportIllisible',
  'export-journal-trop-volumineux': 'refus.exportTropVolumineux',
};

export function messageRefus(erreur: unknown, defaut: string): string {
  return MESSAGES_REFUS[typeProbleme(erreur)] ?? defaut;
}
