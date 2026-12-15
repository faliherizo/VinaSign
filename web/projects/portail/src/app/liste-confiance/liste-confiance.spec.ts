import { ComponentFixture, TestBed } from '@angular/core/testing';
import { HttpTestingController } from '@angular/common/http/testing';
import { fournisseursDeTest } from '../../../../commun/src/test-outils';
import { empreinteGroupee } from '../ancres/ancres';
import { ListeConfiance, ListeEnVigueur } from './liste-confiance';
import { lireCertificat } from './certificat';
import { derDeTest } from './certificat.spec';

const API = 'https://api.essai/api/v1';
const LISTE = `${API}/platform/trust-list`;
const A = 'ab'.repeat(32);
const B = 'cd'.repeat(32);
const VIDE: ListeEnVigueur = { version: 0, ancres: [], historique: [] };
const PLEINE: ListeEnVigueur = {
  version: 2,
  ancres: [{ empreinte: A, sujet: 'CN=AC A', fin: '2036-11-23T12:00:00Z' }, { empreinte: B, sujet: 'CN=AC B', fin: '2030-01-02T12:00:00Z' }],
  historique: [
    { version: 1, operation: 'ajout', empreinte: A, motif: 'nouvelle-ac', acteur: 'utilisateur:1', le: '2026-12-15T12:00:00Z' },
    { version: 2, operation: 'ajout', empreinte: B, motif: 'retire-du-referentiel', acteur: 'utilisateur:2', le: '2026-12-16T12:00:00Z' },
  ],
};
const OPERATIONS = { code: 'operation-liste-confiance', libelle: 'Opération', langue: 'fr', valeurs: [
  { code: 'ajout', libelle: 'Ajout d\'une ancre', ordre: 1, attributs: {} }, { code: 'retrait', libelle: 'Retrait d\'une ancre', ordre: 2, attributs: {} }] };
const MOTIFS = { code: 'motif-liste-confiance', libelle: 'Motif', langue: 'fr', valeurs: [
  { code: 'nouvelle-ac', libelle: 'Nouvelle AC', ordre: 1, attributs: { operation: 'ajout' } },
  { code: 'compromission', libelle: 'Compromission', ordre: 2, attributs: { operation: 'retrait' } }] };

describe('Liste de confiance (écran)', () => {
  let http: HttpTestingController;
  let f: ComponentFixture<ListeConfiance>;
  let el: HTMLElement;

  beforeEach(() => spyOnProperty(navigator, 'language', 'get').and.returnValue('fr-CA'));
  afterEach(() => {
    el.remove();
    http.verify();
  });

  function ecran(liste: ListeEnVigueur | null, motifs = true): void {
    TestBed.configureTestingModule({ imports: [ListeConfiance], providers: fournisseursDeTest() });
    f = TestBed.createComponent(ListeConfiance);
    http = TestBed.inject(HttpTestingController);
    el = f.nativeElement;
    document.body.appendChild(el);
    f.detectChanges();
    http.expectOne('i18n/fr.json').flush({});
    expect(el.querySelector('.vs-chargement')).withContext('en attendant la réponse').not.toBeNull();
    const operations = http.expectOne(`${API}/referentiels/operation-liste-confiance?langue=fr`);
    const raisons = http.expectOne(`${API}/referentiels/motif-liste-confiance?langue=fr`);
    if (motifs) {
      operations.flush(OPERATIONS);
      raisons.flush(MOTIFS);
    } else {
      raisons.flush(null, { status: 503, statusText: 'Indisponible' });
    }
    rendre(liste);
  }

  function rendre(liste: ListeEnVigueur | null): void {
    const requete = http.expectOne({ method: 'GET', url: LISTE });
    if (liste === null) {
      requete.flush(null, { status: 500, statusText: 'Erreur' });
    } else {
      requete.flush(liste);
    }
    f.detectChanges();
  }

  const un = <T extends HTMLElement>(selecteur: string) => el.querySelector<T>(selecteur)!;
  const texte = (selecteur: string) => un(selecteur)?.textContent?.trim();
  const options = (selecteur: string) => Array.from(un<HTMLSelectElement>(selecteur).options).map((o) => o.value);

  function choisirMotif(selecteur: string, code: string): void {
    un<HTMLSelectElement>(selecteur).value = code;
    un(selecteur).dispatchEvent(new Event('change'));
    f.detectChanges();
  }

  async function joindre(...contenus: BlobPart[]): Promise<void> {
    const fichiers = new DataTransfer();
    if (contenus.length > 0) {
      fichiers.items.add(new File(contenus, 'ac.cer'));
    }
    un<HTMLInputElement>('#certificat-ac').files = fichiers.files;
    un('#certificat-ac').dispatchEvent(new Event('change'));
    await stabiliser();
  }

  async function stabiliser(): Promise<void> {
    await new Promise((r) => setTimeout(r, 30));
    f.detectChanges();
  }

  function cocher(): void {
    un('input[type=checkbox]').click();
    f.detectChanges();
  }

  function soumettre(selecteur: string): void {
    un(`${selecteur} button[type=submit]`).click();
    f.detectChanges();
  }

  const AJOUT = 'form.vs-carte';
  const RETRAIT = 'li form';

  it('montre les ancres en vigueur avec leur empreinte complète, et l\'historique du plus récent au plus ancien', () => {
    ecran(PLEINE);
    const ancres = el.querySelectorAll('ul.elements > li');
    expect(ancres.length).toBe(2);
    expect(ancres[0].querySelector('h3')?.textContent).toBe('CN=AC A');
    expect(ancres[0].querySelector('.empreinte')?.textContent).toBe(empreinteGroupee(A));
    expect(ancres[0].textContent).toContain('23 novembre 2036');
    expect(texte('.version')).toBe('listeConfiance.version 2');
    const versions = Array.from(el.querySelectorAll('ol.elements > li'));
    expect(versions.map((v) => v.querySelector('h3')?.textContent)).toEqual([
      'listeConfiance.version 2 — Ajout d\'une ancre', 'listeConfiance.version 1 — Ajout d\'une ancre']);
    expect(versions[0].textContent).withContext('code inconnu lisible').toContain('retire-du-referentiel');
    expect(versions[1].textContent).toContain('Nouvelle AC');
    expect(versions[1].textContent).toContain('utilisateur:1');
    expect(versions[1].querySelector('time')?.getAttribute('datetime')).toBe('2026-12-15T12:00:00Z');
    expect(versions[1].querySelector('time')?.textContent).toContain('15 décembre 2026');
    expect(el.querySelector('.vs-vide')).toBeNull();
  });

  it('dit qu\'une liste est vide, et ne propose que les motifs d\'ajout du référentiel', () => {
    ecran(VIDE);
    expect(Array.from(el.querySelectorAll('.vs-vide')).map((v) => v.textContent)).toEqual(['listeConfiance.vide', 'listeConfiance.historiqueVide']);
    expect(options('#motif-ajout')).toEqual(['', 'nouvelle-ac']);
    expect(texte('.lecture')).toBe('');
  });

  it('n\'ajoute une ancre qu\'une fois l\'empreinte comparée et le motif choisi', async () => {
    ecran(VIDE);
    soumettre(AJOUT);
    expect(texte('[role=alert]')).toBe('listeConfiance.aCorriger');
    expect(texte('#certificat-ac-aide')).toBe('listeConfiance.certificatRequis');
    expect(texte('#motif-ajout-erreur')).toBe('listeConfiance.motifRequis');

    const der = derDeTest();
    const lu = await lireCertificat(new Blob([der]));
    await joindre(der);
    expect(texte('#certificat-ac-aide')).toBe('listeConfiance.certificatAide');
    expect(texte('.lecture .empreinte')).toBe(empreinteGroupee(lu.empreinte));
    choisirMotif('#motif-ajout', 'nouvelle-ac');
    soumettre(AJOUT);
    expect(texte('#comparaison-erreur')).toBe('listeConfiance.comparaisonRequise');
    expect(un('input[type=checkbox]').getAttribute('aria-invalid')).toBe('true');

    cocher();
    soumettre(AJOUT);
    const envoi = http.expectOne(`${LISTE}/anchors`);
    expect(envoi.request.method).toBe('POST');
    expect(envoi.request.body).toEqual({ certificat: lu.pem, motif: 'nouvelle-ac' });
    expect(un<HTMLButtonElement>(`${AJOUT} button`).disabled).withContext('pas de double envoi').toBeTrue();
    envoi.flush(PLEINE.historique[0]);
    rendre(PLEINE);
    expect(texte('.bandeau.succes')).toBe('listeConfiance.ajoutee');
    expect(el.querySelector('[role=alert]')).toBeNull();
    expect(document.activeElement).withContext('focus au titre').toBe(un('h1'));
    expect(el.querySelectorAll('ul.elements > li').length).toBe(2);
    expect(un<HTMLInputElement>('#certificat-ac').value).withContext('formulaire remis à neuf').toBe('');
    expect(un<HTMLSelectElement>('#motif-ajout').value).toBe('');
    expect(el.querySelector('input[type=checkbox]')).toBeNull();
    expect(un<HTMLButtonElement>(`${AJOUT} button`).disabled).toBeFalse();
  });

  it('un autre fichier annule la comparaison déclarée ; un fichier refusé dit pourquoi', async () => {
    ecran(VIDE);
    await joindre(derDeTest());
    cocher();
    await joindre(derDeTest(300));
    expect(un<HTMLInputElement>('input[type=checkbox]').checked).toBeFalse();
    await joindre('pas un certificat');
    expect(texte('#certificat-ac-aide')).toBe('listeConfiance.certificatIllisible');
    expect(el.querySelector('input[type=checkbox]')).toBeNull();
    soumettre(AJOUT);
    expect(texte('#certificat-ac-aide')).withContext('le motif précis reste affiché').toBe('listeConfiance.certificatIllisible');
    await joindre();
    expect(texte('#certificat-ac-aide')).withContext('choix annulé').toBe('listeConfiance.certificatAide');
  });

  it('la lecture d\'un fichier remplacé entre-temps est ignorée ; une lecture impossible est signalée', async () => {
    ecran(VIDE);
    const lent = new File([derDeTest()], 'lent.cer');
    let liberer!: (b: ArrayBuffer) => void;
    spyOn(lent, 'arrayBuffer').and.returnValue(new Promise((r) => (liberer = r)));
    const ecranTeste = f.componentInstance as unknown as { choisir(c: { files: File[] }): Promise<void> };
    const champ = { files: [lent] };
    const lecture = ecranTeste.choisir(champ);
    champ.files = [new File([], 'autre.cer')];
    liberer(derDeTest().buffer);
    await lecture;
    f.detectChanges();
    expect(texte('.lecture')).toBe('');

    const illisible = new File([derDeTest()], 'retire.cer');
    spyOn(illisible, 'arrayBuffer').and.rejectWith(new DOMException('NotReadableError'));
    await ecranTeste.choisir({ files: [illisible] });
    f.detectChanges();
    expect(texte('#certificat-ac-aide')).toBe('listeConfiance.certificatIllisible');
  });

  it('retire une ancre avec un motif de retrait, après confirmation', () => {
    ecran(PLEINE);
    const boutons = el.querySelectorAll<HTMLButtonElement>('ul.elements > li > button');
    boutons[1].click();
    f.detectChanges();
    expect(Array.from(boutons).map((b) => b.getAttribute('aria-expanded'))).toEqual(['false', 'true']);
    expect(options('#motif-retrait')).toEqual(['', 'compromission']);
    soumettre(RETRAIT);
    expect(texte('#motif-retrait-erreur')).toBe('listeConfiance.motifRequis');
    expect(un('#motif-retrait').getAttribute('aria-describedby')).toBe('motif-retrait-erreur');
    choisirMotif('#motif-retrait', 'compromission');
    soumettre(RETRAIT);
    const envoi = http.expectOne(`${LISTE}/anchors/${B}/removal`);
    expect(envoi.request.body).toEqual({ motif: 'compromission' });
    envoi.flush({ ...PLEINE.historique[0], version: 3, operation: 'retrait', empreinte: B });
    rendre({ ...PLEINE, version: 3, ancres: [PLEINE.ancres[0]] });
    expect(texte('.bandeau.succes')).toBe('listeConfiance.retiree');
    expect(el.querySelector(RETRAIT)).toBeNull();
    expect(document.activeElement).toBe(un('h1'));
  });

  it('referme le retrait sans rien envoyer', () => {
    ecran(PLEINE);
    const bouton = un('ul.elements > li > button');
    bouton.click();
    f.detectChanges();
    expect(el.querySelector(RETRAIT)).not.toBeNull();
    bouton.click();
    f.detectChanges();
    expect(el.querySelector(RETRAIT)).toBeNull();
  });

  it('chaque refus du serveur dit quoi faire ; une liste périmée est relue', () => {
    const cas: [string | null, number, string, boolean][] = [
      ['ancre-deja-presente', 409, 'listeConfiance.dejaPresente', true], ['liste-modifiee-entre-temps', 409, 'listeConfiance.modifieeEntreTemps', true],
      ['ancre-absente', 404, 'listeConfiance.absente', true], ['certificat-non-ancre', 422, 'listeConfiance.nonAncre', false],
      ['motif-inapplicable', 422, 'listeConfiance.motifRequis', false], [null, 500, 'listeConfiance.erreurModification', false]];
    ecran(PLEINE);
    un('ul.elements > li > button').click();
    f.detectChanges();
    choisirMotif('#motif-retrait', 'compromission');
    for (const [type, status, message, relue] of cas) {
      soumettre(RETRAIT);
      http.expectOne(`${LISTE}/anchors/${A}/removal`).flush(type ? { type: `https://vinasign.ca/problemes/${type}` } : null, { status, statusText: 'Refus' });
      if (relue) {
        rendre(PLEINE);
      }
      f.detectChanges();
      expect(texte('[role=alert]')).withContext(String(type)).toBe(message);
      expect(un<HTMLButtonElement>(`${RETRAIT} button`).disabled).toBeFalse();
    }
  });

  it('une panne au chargement est signalée, sans formulaire', () => {
    ecran(null);
    expect(texte('[role=alert]')).toBe('listeConfiance.erreur');
    expect(el.querySelector('form')).toBeNull();
    expect(el.querySelector('.vs-chargement')).toBeNull();
  });

  it('sans référentiel des motifs, la liste reste lisible par ses codes et le dit', () => {
    ecran(PLEINE, false);
    expect(texte('[role=alert]')).toBe('listeConfiance.motifsIndisponibles');
    expect(el.querySelector('ol.elements h3')?.textContent).toContain('ajout');
    expect(options('#motif-ajout')).toEqual(['']);
  });
});
