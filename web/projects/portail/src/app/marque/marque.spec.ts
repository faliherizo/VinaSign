import { TestBed } from '@angular/core/testing';
import { HttpTestingController } from '@angular/common/http/testing';
import { fournisseursDeTest } from '../../../../commun/src/test-outils';
import { MarqueOrganisation, VueMarque } from './marque';
import { contraste } from './contraste';

const API = 'https://api.essai/api/v1/branding';
const PNG = new Uint8Array([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]);
const MARQUE: VueMarque = { nomAffiche: 'Clinique A', couleurPrimaire: '#1d4ed8', logo: 'iVBORw0KGgo=', sousDomaine: 'clinique-a' };

describe('Marque de l\'organisation (écran)', () => {
  let http: HttpTestingController;

  beforeEach(() => spyOnProperty(navigator, 'language', 'get').and.returnValue('fr-CA'));
  afterEach(() => http.verify());

  function ecran(reponse: VueMarque | number): { el: HTMLElement; detecter: () => void } {
    TestBed.configureTestingModule({ imports: [MarqueOrganisation], providers: fournisseursDeTest() });
    const f = TestBed.createComponent(MarqueOrganisation);
    http = TestBed.inject(HttpTestingController);
    f.detectChanges();
    http.expectOne('i18n/fr.json').flush({});
    const requete = http.expectOne(API);
    if (typeof reponse === 'number') {
      requete.flush({}, { status: reponse, statusText: 'Erreur' });
    } else {
      requete.flush(reponse);
    }
    f.detectChanges();
    return { el: f.nativeElement as HTMLElement, detecter: () => f.detectChanges() };
  }

  function saisir(el: HTMLElement, selecteur: string, valeur: string): void {
    const champ = el.querySelector(selecteur) as HTMLInputElement;
    champ.value = valeur;
    champ.dispatchEvent(new Event('input'));
  }

  function soumettre(el: HTMLElement, detecter: () => void): void {
    el.querySelector('form')!.dispatchEvent(new Event('submit'));
    detecter();
  }

  async function deposer(el: HTMLElement, detecter: () => void, octets: Uint8Array<ArrayBuffer>): Promise<void> {
    const champ = el.querySelector('#marque-logo') as HTMLInputElement;
    const fichiers = new DataTransfer();
    fichiers.items.add(new File([octets], 'logo.png', { type: 'image/png' }));
    champ.files = fichiers.files;
    const avant = el.innerHTML;
    champ.dispatchEvent(new Event('change'));
    // La lecture du fichier est asynchrone : on attend que l'écran en rende le résultat, un délai fixe échouait sous charge.
    for (let essai = 0; essai < 200 && el.innerHTML === avant; essai++) {
      await new Promise((fin) => setTimeout(fin, 10));
      detecter();
    }
  }

  it('reprend la marque enregistrée, chaque champ relié à son libellé', () => {
    const { el } = ecran(MARQUE);
    expect((el.querySelector('#marque-nom') as HTMLInputElement).value).toBe('Clinique A');
    expect((el.querySelector('#marque-couleur') as HTMLInputElement).value).toBe('#1d4ed8');
    expect((el.querySelector('#marque-sous-domaine') as HTMLInputElement).value).toBe('clinique-a');
    expect(el.querySelector('.logo img')?.getAttribute('src')).toBe('data:image/png;base64,iVBORw0KGgo=');
    el.querySelectorAll('label').forEach((l) => expect(el.querySelector(`#${l.getAttribute('for')}`)).withContext(l.textContent!).not.toBeNull());
    expect(el.querySelector('#marque-contraste')?.textContent).toContain('marque.contrasteConforme');
    expect(el.querySelector('#marque-contraste')?.textContent).toContain(':1');
    expect(el.querySelector('.apercu')?.textContent).toContain('marque.exemple');
  });

  it('sans marque définie, le formulaire part vide', () => {
    const { el } = ecran(404);
    expect((el.querySelector('#marque-nom') as HTMLInputElement).value).toBe('');
    expect((el.querySelector('#marque-sous-domaine') as HTMLInputElement).value).toBe('');
    expect(el.querySelector('.logo')).toBeNull();
    expect(el.querySelector('[role=alert]')).toBeNull();
  });

  it('une panne au chargement est annoncée et le formulaire n\'est pas offert', () => {
    const { el } = ecran(500);
    expect(el.querySelector('[role=alert]')?.textContent).toContain('marque.erreur');
    expect(el.querySelector('form')).toBeNull();
  });

  it('annonce le contraste calculé : insuffisant sans texte d\'aperçu, format invalide sans aperçu', () => {
    const { el, detecter } = ecran(MARQUE);
    saisir(el, '#marque-couleur', ' #FFFF00 ');
    detecter();
    expect(el.querySelector('#marque-contraste')?.textContent).toContain('marque.contrasteInsuffisant');
    expect(el.querySelector('.apercu')?.textContent?.trim()).withContext('aucun texte illisible').toBe('');
    saisir(el, '#marque-couleur', 'bleu');
    detecter();
    expect(el.querySelector('#marque-contraste')?.textContent).toContain('marque.couleurFormat');
    expect(el.querySelector('.apercu')).toBeNull();
    expect((el.querySelector('input[type=color]') as HTMLInputElement).value).toBe('#000000');
    const palette = el.querySelector('input[type=color]') as HTMLInputElement;
    palette.value = '#14532d';
    palette.dispatchEvent(new Event('input'));
    detecter();
    expect((el.querySelector('#marque-couleur') as HTMLInputElement).value).toBe('#14532d');
  });

  it('refuse d\'envoyer une saisie à corriger et dit quoi corriger sur chaque champ', () => {
    const { el, detecter } = ecran(404);
    saisir(el, '#marque-couleur', '#ffff00');
    saisir(el, '#marque-sous-domaine', '-mauvais');
    soumettre(el, detecter);
    expect(el.querySelector('[role=alert]')?.textContent).toContain('marque.aCorriger');
    expect(el.querySelector('#marque-nom')?.getAttribute('aria-invalid')).toBe('true');
    expect(el.querySelector('#marque-nom-erreur')?.textContent).toContain('marque.nomRequis');
    expect(el.querySelector('#marque-couleur')?.getAttribute('aria-invalid')).toBe('true');
    expect(el.querySelector('#marque-sous-domaine-aide')?.textContent).toContain('marque.sousDomaineFormat');
    saisir(el, '#marque-couleur', 'rouge');
    soumettre(el, detecter);
    expect(el.querySelector('#marque-couleur')?.getAttribute('aria-invalid')).toBe('true');
    saisir(el, '#marque-nom', 'x'.repeat(81));
    soumettre(el, detecter);
    expect(el.querySelector('#marque-nom-erreur')).not.toBeNull();
  });

  it('enregistre la marque, logo PNG compris, et le confirme', async () => {
    const { el, detecter } = ecran(404);
    saisir(el, '#marque-nom', ' Clinique B ');
    saisir(el, '#marque-couleur', '#14532d');
    await deposer(el, detecter, PNG);
    expect(el.querySelector('.logo img')?.getAttribute('src')).toBe('data:image/png;base64,iVBORw0KGgo=');
    soumettre(el, detecter);
    const requete = http.expectOne(API);
    expect(requete.request.method).toBe('PUT');
    expect(requete.request.body).toEqual({ nomAffiche: 'Clinique B', couleurPrimaire: '#14532d', logo: 'iVBORw0KGgo=', sousDomaine: null });
    expect((el.querySelector('button[type=submit]') as HTMLButtonElement).disabled).toBeTrue();
    requete.flush({ ...MARQUE, nomAffiche: 'Clinique B' });
    detecter();
    expect(el.querySelector('[role=status]')?.textContent).toContain('marque.enregistree');
  });

  it('refuse un logo qui n\'est pas un PNG ou qui dépasse 100 Ko, et retire le logo sur demande', async () => {
    const { el, detecter } = ecran(MARQUE);
    await deposer(el, detecter, new Uint8Array([0x47, 0x49, 0x46, 0x38]));
    expect(el.querySelector('#marque-logo')?.getAttribute('aria-invalid')).toBe('true');
    expect(el.querySelector('#marque-logo-aide')?.textContent).toContain('marque.logoInvalide');
    soumettre(el, detecter);
    expect(el.querySelector('[role=alert]')?.textContent).toContain('marque.aCorriger');
    const gros = new Uint8Array(100_001);
    gros.set(PNG);
    await deposer(el, detecter, gros);
    expect(el.querySelector('#marque-logo-aide')?.textContent).toContain('marque.logoInvalide');
    const champ = el.querySelector('#marque-logo') as HTMLInputElement;
    champ.value = '';
    champ.dispatchEvent(new Event('change'));
    detecter();
    expect(el.querySelector('#marque-logo')?.getAttribute('aria-invalid')).toBeNull();
    (el.querySelector('.logo button') as HTMLButtonElement).click();
    detecter();
    expect(el.querySelector('.logo')).toBeNull();
    soumettre(el, detecter);
    expect(http.expectOne(API).request.body.logo).toBeNull();
  });

  it('explique chaque refus du serveur', () => {
    const { el, detecter } = ecran(MARQUE);
    const cas: [Record<string, unknown>, string][] = [
      [{ type: 'https://vinasign.ca/problemes/sous-domaine-pris' }, 'marque.sousDomainePris'],
      [{ type: 'https://vinasign.ca/problemes/marque-invalide' }, 'marque.invalide'],
      [{}, 'marque.erreurEnregistrement'],
    ];
    for (const [corps, message] of cas) {
      soumettre(el, detecter);
      http.expectOne(API).flush(corps, { status: 409, statusText: 'Conflit' });
      detecter();
      expect(el.querySelector('[role=alert]')?.textContent).toContain(message);
      expect((el.querySelector('button[type=submit]') as HTMLButtonElement).disabled).toBeFalse();
    }
  });
});

describe('Contraste WCAG', () => {
  it('calcule le rapport comme le serveur, dans les deux sens', () => {
    expect(contraste('#000000', '#ffffff')).toBeCloseTo(21, 5);
    expect(contraste('#ffffff', '#ffffff')).toBeCloseTo(1, 5);
    expect(contraste('#1d4ed8', '#ffffff')).toBeCloseTo(contraste('#ffffff', '#1d4ed8'), 10);
    expect(contraste('#767676', '#ffffff')).toBeGreaterThan(4.5);
    expect(contraste('#777777', '#ffffff')).toBeLessThan(4.5);
    expect(contraste('#020202', '#000000')).toBeGreaterThan(1);
  });
});
