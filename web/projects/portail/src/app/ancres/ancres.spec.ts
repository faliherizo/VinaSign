import { TestBed } from '@angular/core/testing';
import { HttpTestingController, TestRequest } from '@angular/common/http/testing';
import { fournisseursDeTest } from '../../../../commun/src/test-outils';
import { Ancres, AncresPubliees, empreinteGroupee, nomFichier } from './ancres';

const API = 'https://api.essai/api/v1';
const MAINTENANT = new Date('2026-12-10T12:00:00Z');
const EMPREINTE = '3a9f' + '0'.repeat(56) + '0d7e';
const POLITIQUES = { code: 'politique-publiee', libelle: 'Politique publiée', langue: 'fr', valeurs: [
  { code: 'pc-icp-vina', libelle: 'Politique de certification de l\'ICP de Vina (PC)', ordre: 1, attributs: {} }] };

const PUBLIEES: AncresPubliees = {
  publiees: true,
  certificats: [
    { code: 'racine', nom: 'Racine VinaSign 2026', empreinteSha256: EMPREINTE, fin: '2046-12-18T00:00:00Z',
      fichier: { adresse: 'https://pki.exemple.ca/ac/racine.cer', taille: 512 } },
    { code: 'signatures', nom: 'AC Signatures', empreinteSha256: 'b4'.repeat(32), fin: '2036-12-18T00:00:00Z',
      fichier: { adresse: 'https://pki.exemple.ca/ac/signatures.cer', taille: null } },
  ],
  revocations: [
    { autorite: 'signatures', prochaineMiseAJour: '2026-12-10T17:00:00Z', fichier: { adresse: 'https://pki.exemple.ca/crl/signatures.crl', taille: 2048 } },
    { autorite: 'racine', prochaineMiseAJour: '2027-06-01T00:00:00Z', fichier: { adresse: 'https://pki.exemple.ca/crl/racine.crl', taille: 600 } },
    { autorite: 'infrastructure', prochaineMiseAJour: null, fichier: { adresse: 'https://pki.exemple.ca/crl/infrastructure.crl', taille: null } },
  ],
  politiques: [
    { code: 'pc-icp-vina', version: '1.0', date: '2027-05-28', fichier: { adresse: 'https://pki.exemple.ca/politiques/pc-icp-vina.pdf', taille: 1536 } },
    { code: 'ph-vinasign-time', version: '0.1', date: null, fichier: { adresse: 'https://pki.exemple.ca/politiques/ph-vinasign-time.pdf', taille: null } },
    { code: 'pv-ceremonie', version: null, date: '2027-05-20', fichier: { adresse: 'https://pki.exemple.ca/politiques/pv-ceremonie.pdf', taille: null } },
    { code: 'autre', version: null, date: null, fichier: { adresse: 'https://pki.exemple.ca/politiques/autre.pdf', taille: null } },
  ],
};

describe('Ancres de confiance (page publique)', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    spyOnProperty(navigator, 'language', 'get').and.returnValue('fr-CA');
    jasmine.clock().install();
    jasmine.clock().mockDate(MAINTENANT);
  });
  afterEach(() => {
    jasmine.clock().uninstall();
    http.verify();
  });

  function ecran(reponse: (r: TestRequest) => void, politiques: (r: TestRequest) => void = (r) => r.flush(POLITIQUES))
    : { el: HTMLElement; detecter: () => void } {
    TestBed.configureTestingModule({ imports: [Ancres], providers: fournisseursDeTest() });
    const f = TestBed.createComponent(Ancres);
    http = TestBed.inject(HttpTestingController);
    f.detectChanges();
    http.expectOne('i18n/fr.json').flush({});
    const requete = http.expectOne(`${API}/trust-anchors`);
    politiques(http.expectOne(`${API}/referentiels/politique-publiee?langue=fr`));
    f.detectChanges();
    expect(f.nativeElement.querySelector('.vs-chargement')?.textContent).withContext('en attendant').toContain('ancres.chargement');
    reponse(requete);
    f.detectChanges();
    return { el: f.nativeElement as HTMLElement, detecter: () => f.detectChanges() };
  }

  const texte = (el: Element | null | undefined) => (el?.textContent ?? '').replace(/[ \t\n]+/g, ' ').trim();
  const ko = (n: number) => new Intl.NumberFormat('fr', { style: 'unit', unit: 'kilobyte', unitDisplay: 'short', maximumFractionDigits: 1 }).format(n);
  const octets = (n: number) => new Intl.NumberFormat('fr', { style: 'unit', unit: 'byte', unitDisplay: 'short' }).format(n);

  it('liste les certificats avec l\'empreinte complète, la fin de validité et un lien de téléchargement au nom explicite', () => {
    const { el } = ecran((r) => r.flush(PUBLIEES));
    expect(texte(el.querySelector('.consigne'))).toBe('ancres.consigne');
    const lignes = el.querySelectorAll('.certificats tbody tr');
    expect(lignes.length).toBe(2);
    const cellules = Array.from(lignes[0].children);
    expect(texte(cellules[0])).toBe('Racine VinaSign 2026');
    expect(cellules[1].querySelector('code')?.textContent).toBe(empreinteGroupee(EMPREINTE));
    expect(empreinteGroupee(EMPREINTE).length).withContext('32 octets, 31 séparateurs').toBe(95);
    expect(texte(cellules[2])).toBe('2046-12-18');
    const lien = cellules[3].querySelector('a')!;
    expect(lien.getAttribute('href')).toBe('https://pki.exemple.ca/ac/racine.cer');
    expect(lien.hasAttribute('download')).toBeTrue();
    expect(texte(lien)).toBe(`ancres.telechargerCertificat Racine VinaSign 2026 : racine.cer (ancres.formatCertificat, ${octets(512)})`);
    expect(texte(lignes[1].querySelector('a .format'))).withContext('taille non annoncée').toBe('(ancres.formatCertificat)');
    const cartes = el.querySelectorAll('.certificats .cartes > li');
    expect(Array.from(cartes).map((c) => texte(c.querySelector('h3')))).toEqual(['Racine VinaSign 2026', 'AC Signatures']);
    expect(cartes[0].querySelector('code')?.textContent).toBe(empreinteGroupee(EMPREINTE));
  });

  it('copie l\'empreinte complète et l\'annonce ; un refus du navigateur dit comment faire', async () => {
    const { el, detecter } = ecran((r) => r.flush(PUBLIEES));
    const ecrire = spyOn(navigator.clipboard, 'writeText').and.returnValue(Promise.resolve());
    const bouton = el.querySelector('.certificats tbody .copier') as HTMLButtonElement;
    expect(texte(bouton)).toBe('ancres.copier ancres.copierDe Racine VinaSign 2026');
    bouton.click();
    await ecrire.calls.mostRecent().returnValue;
    detecter();
    expect(ecrire).toHaveBeenCalledWith(empreinteGroupee(EMPREINTE));
    expect(texte(el.querySelector('[aria-live=polite]'))).toBe('ancres.copiee Racine VinaSign 2026');

    ecrire.and.returnValue(Promise.reject(new Error('refus')));
    (el.querySelector('.certificats .cartes .copier') as HTMLButtonElement).click();
    await ecrire.calls.mostRecent().returnValue.catch(() => undefined);
    await Promise.resolve();
    detecter();
    expect(texte(el.querySelector('[aria-live=polite]'))).toBe('ancres.copieImpossible');
  });

  it('donne la prochaine mise à jour de chaque CRL, en heures si elle est proche', () => {
    const { el } = ecran((r) => r.flush(PUBLIEES));
    const lignes = Array.from(el.querySelectorAll('.grille section:first-child tbody tr'));
    const relatif = new Intl.RelativeTimeFormat('fr', { numeric: 'auto', style: 'short' });
    expect(texte(lignes[0].querySelector('a'))).toBe(`ancres.telechargerRevocation signatures.crl (ancres.formatRevocation, ${ko(2)})`);
    expect(lignes[0].querySelector('a')?.getAttribute('href')).toBe('https://pki.exemple.ca/crl/signatures.crl');
    expect(texte(lignes[0].querySelector('td'))).toBe(relatif.format(5, 'hour'));
    expect(texte(lignes[1].querySelector('td'))).toBe('2027-06-01');
    expect(texte(lignes[2].querySelector('td'))).toBe('ancres.sansEcheance');
    expect(el.querySelectorAll('.grille section:first-child .cartes > li').length).toBe(3);
  });

  it('nomme chaque politique par le référentiel, avec sa version et sa date quand elles sont attestées', () => {
    const { el } = ecran((r) => r.flush(PUBLIEES));
    const lignes = Array.from(el.querySelectorAll('.grille section:last-child tbody tr')).map((tr) => Array.from(tr.children).map(texte));
    expect(lignes).toEqual([
      [`Politique de certification de l'ICP de Vina (PC) (ancres.formatPolitique, ${ko(1.5)})`, '1.0 — 2027-05-28'],
      ['ph-vinasign-time (ancres.formatPolitique)', '0.1'],
      ['pv-ceremonie (ancres.formatPolitique)', '2027-05-20'],
      ['autre (ancres.formatPolitique)', 'ancres.versionNonIndiquee'],
    ]);
    expect(el.querySelectorAll('.grille section:last-child .cartes > li').length).toBe(4);
  });

  it('sans référentiel des politiques, chaque document garde son code', () => {
    const { el } = ecran((r) => r.flush(PUBLIEES), (r) => r.flush({}, { status: 500, statusText: 'Erreur' }));
    expect(texte(el.querySelector('.grille section:last-child tbody th'))).toContain('pc-icp-vina');
  });

  it('offre la marche à suivre pour Adobe Reader, comparaison d\'empreinte d\'abord', () => {
    const { el } = ecran((r) => r.flush(PUBLIEES));
    const details = el.querySelector('details.installer')!;
    expect(details.hasAttribute('open')).toBeFalse();
    expect(texte(details.querySelector('summary'))).toBe('ancres.adobe.titre');
    const etapes = Array.from(details.querySelectorAll(':scope > ol > li'));
    expect(etapes.length).toBe(6);
    expect(texte(etapes[1])).toContain('ancres.adobe.comparer');
    expect(Array.from(etapes[1].querySelectorAll('code')).map(texte))
      .toEqual(['certutil -hashfile ancres.adobe.fichier.cer SHA256', 'shasum -a 256 ancres.adobe.fichier.cer']);
  });

  it('montre des listes vides par un message, sans tableau', () => {
    const { el } = ecran((r) => r.flush({ publiees: true, certificats: [], revocations: [], politiques: [] }));
    expect(Array.from(el.querySelectorAll('.vs-vide')).map(texte))
      .toEqual(['ancres.aucunCertificat', 'ancres.aucuneRevocation', 'ancres.aucunePolitique']);
    expect(el.querySelector('table')).toBeNull();
  });

  it('dit clairement que les ancres ne sont pas encore publiées, sans erreur', () => {
    const { el } = ecran((r) => r.flush({ publiees: false, certificats: [], revocations: [], politiques: [] }));
    expect(texte(el.querySelector('.bandeau[role=status]'))).toBe('ancres.nonPubliees');
    expect(el.querySelector('[role=alert]')).toBeNull();
    expect(el.querySelector('table')).toBeNull();
    expect(el.querySelector('details')).toBeNull();
  });

  it('dit que les ancres sont momentanément indisponibles quand le service ne répond pas', () => {
    const { el } = ecran((r) => r.flush({ type: 'ancres-indisponibles' }, { status: 503, statusText: 'Indisponible' }));
    expect(texte(el.querySelector('[role=alert]'))).toBe('ancres.erreur');
    expect(el.querySelector('.vs-chargement')).toBeNull();
    expect(el.querySelector('table')).toBeNull();
  });
});

describe('Ancres de confiance (mise en forme)', () => {
  it('groupe l\'empreinte par deux caractères et nomme le fichier par son adresse', () => {
    expect(empreinteGroupee('3a9fc1')).toBe('3A:9F:C1');
    expect(empreinteGroupee('')).toBe('');
    expect(nomFichier('https://pki.exemple.ca/ac/racine.cer')).toBe('racine.cer');
  });
});
