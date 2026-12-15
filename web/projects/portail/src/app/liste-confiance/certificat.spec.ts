import { CertificatRefuse, lireCertificat } from './certificat';

/** SEQUENCE DER de 300 octets : la forme d'un certificat, sans en être un (le serveur seul juge du contenu). */
export function derDeTest(longueur = 296): Uint8Array<ArrayBuffer> {
  const der = new Uint8Array(4 + longueur).map((_, i) => i % 251);
  der.set([0x30, 0x82, longueur >> 8, longueur & 255]);
  return der;
}

export function pemDeTest(der = derDeTest()): string {
  return `-----BEGIN CERTIFICATE-----\n${btoa(String.fromCharCode(...der))}\n-----END CERTIFICATE-----\n`;
}

async function refus(...parties: BlobPart[]): Promise<string> {
  try {
    await lireCertificat(new Blob(parties));
  } catch (e) {
    expect(e).toBeInstanceOf(CertificatRefuse);
    return (e as CertificatRefuse).cle;
  }
  return 'accepté';
}

describe('lireCertificat', () => {
  it('rend le même PEM et la même empreinte SHA-256 du DER, que le fichier soit en PEM ou en DER', async () => {
    const der = derDeTest();
    const attendue = Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256', der)), (o) => o.toString(16).padStart(2, '0')).join('');
    const duDer = await lireCertificat(new Blob([der]));
    const duPem = await lireCertificat(new Blob([pemDeTest(der)]));
    expect(duDer.empreinte).toBe(attendue);
    expect(duPem).toEqual(duDer);
    const lignes = duDer.pem.trim().split('\n');
    expect(lignes[0]).toBe('-----BEGIN CERTIFICATE-----');
    expect(lignes.at(-1)).toBe('-----END CERTIFICATE-----');
    expect(lignes.every((l) => l.length <= 64)).toBeTrue();
    expect(atob(lignes.slice(1, -1).join(''))).toBe(String.fromCharCode(...der));
  });

  it('ne retient que le certificat : une clé privée jointe ne sort pas du navigateur', async () => {
    // Étiquette composée à l'exécution : aucune clé, même fictive, n'est écrite dans le dépôt.
    const borne = (mot: string) => `-----${mot} ${['PRIVATE', 'KEY'].join(' ')}-----\n`;
    const lu = await lireCertificat(new Blob([borne('BEGIN'), 'c2VjcmV0\n', borne('END'), pemDeTest()]));
    expect(lu.pem).not.toContain('PRIVATE');
    expect(lu.pem).not.toContain('c2VjcmV0');
  });

  it('refuse plusieurs certificats : l\'empreinte comparée serait équivoque', async () => {
    expect(await refus(pemDeTest(), pemDeTest())).toBe('listeConfiance.plusieursCertificats');
  });

  it('refuse ce qui n\'est pas un certificat entier', async () => {
    const illisible = 'listeConfiance.certificatIllisible';
    const autreType = derDeTest();
    autreType[0] = 0x31;
    const longueurCourte = derDeTest();
    longueurCourte[1] = 0x81;
    expect(await refus('pas un certificat')).withContext('texte').toBe(illisible);
    expect(await refus()).withContext('vide').toBe(illisible);
    expect(await refus(autreType)).withContext('pas une SEQUENCE').toBe(illisible);
    expect(await refus(longueurCourte)).withContext('autre forme de longueur').toBe(illisible);
    expect(await refus(derDeTest(), 'x')).withContext('octets en trop').toBe(illisible);
    expect(await refus('-----BEGIN CERTIFICATE-----\nA\n-----END CERTIFICATE-----')).withContext('base64 fautif').toBe(illisible);
    expect(await refus(derDeTest(13_997))).withContext('14 001 octets').toBe(illisible);
    expect(await refus(derDeTest(13_996))).withContext('14 000 octets').toBe('accepté');
  });
});
