/** Certificat lu dans le navigateur : ce qui est envoyé (PEM) et l'empreinte SHA-256 du DER, à comparer avant l'ajout. */
export interface CertificatLu {
  pem: string;
  empreinte: string;
}

/** Fichier refusé avant tout envoi ; `cle` est la traduction qui dit quoi corriger. */
export class CertificatRefuse extends Error {
  constructor(readonly cle: string) {
    super(cle);
  }
}

/** Le certificat d'une AC pèse quelques kilo-octets ; l'API refuse un PEM de plus de 20 000 caractères. */
const TAILLE_MAXIMALE = 14_000;
const BLOC = /-----BEGIN CERTIFICATE-----([A-Za-z0-9+/=\s]+)-----END CERTIFICATE-----/g;

/**
 * Lit un certificat en PEM ou en DER (.cer). Seul le certificat est retenu, jamais le reste du fichier : une clé privée
 * jointe par mégarde ne quitte pas le navigateur. Plusieurs certificats sont refusés, car l'empreinte comparée ne
 * désignerait alors pas sans équivoque celui qui serait ajouté.
 */
export async function lireCertificat(fichier: Blob): Promise<CertificatLu> {
  if (fichier.size > TAILLE_MAXIMALE) {
    throw new CertificatRefuse('listeConfiance.certificatIllisible');
  }
  const octets = new Uint8Array(await fichier.arrayBuffer());
  const texte = enTexte(octets);
  const blocs = Array.from(texte.matchAll(BLOC), (b) => b[1]);
  if (blocs.length > 1) {
    throw new CertificatRefuse('listeConfiance.plusieursCertificats');
  }
  const der = blocs.length === 1 ? decoder(blocs[0]) : octets;
  if (!estUneSequenceEntiere(der)) {
    throw new CertificatRefuse('listeConfiance.certificatIllisible');
  }
  return { pem: enPem(der), empreinte: await sha256(der) };
}

function enTexte(octets: Uint8Array): string {
  return Array.from(octets, (o) => String.fromCharCode(o)).join('');
}

function decoder(base64: string): Uint8Array<ArrayBuffer> {
  try {
    return Uint8Array.from(atob(base64.replace(/\s/g, '')), (c) => c.charCodeAt(0));
  } catch {
    throw new CertificatRefuse('listeConfiance.certificatIllisible');
  }
}

/**
 * Un certificat DER est une SEQUENCE (0x30) à longueur sur deux octets (0x82) qui occupe tout le fichier : des octets en
 * trop fausseraient l'empreinte affichée. Le serveur reste seul juge du contenu.
 */
function estUneSequenceEntiere(der: Uint8Array): boolean {
  return der[0] === 0x30 && der[1] === 0x82 && der.length === 4 + der[2] * 256 + der[3];
}

function enPem(der: Uint8Array): string {
  const lignes = btoa(enTexte(der)).match(/.{1,64}/g)!;
  return ['-----BEGIN CERTIFICATE-----', ...lignes, '-----END CERTIFICATE-----', ''].join('\n');
}

async function sha256(der: Uint8Array<ArrayBuffer>): Promise<string> {
  return Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256', der)), (o) => o.toString(16).padStart(2, '0')).join('');
}
