import { TestBed } from '@angular/core/testing';
import { HttpTestingController } from '@angular/common/http/testing';
import { fournisseursDeTest } from '../../../../commun/src/test-outils';
import { CleOrganisation, VueCle } from './cle-organisation';

const API = 'https://api.essai/api/v1/organisation/data-key';
const CLE: VueCle = { coffre: 'azure-key-vault', uriCle: 'https://coffre.vault.azure.net/keys/cle', version: 2, creeeLe: '2026-12-10T12:00:00Z' };
const COFFRES = { code: 'coffre-cles', libelle: 'Coffre de la clé', langue: 'fr', valeurs: [
  { code: 'plateforme', libelle: 'Coffre de la plateforme', ordre: 1, attributs: {} },
  { code: 'azure-key-vault', libelle: 'Azure Key Vault', ordre: 2, attributs: {} }] };

describe('Clé de l\'organisation (écran)', () => {
  let http: HttpTestingController;

  beforeEach(() => spyOnProperty(navigator, 'language', 'get').and.returnValue('fr-CA'));
  afterEach(() => http.verify());

  async function ecran(reponse: VueCle | number, coffres: object | null = COFFRES): Promise<{ el: HTMLElement; detecter: () => Promise<void> }> {
    TestBed.configureTestingModule({ imports: [CleOrganisation], providers: fournisseursDeTest() });
    const f = TestBed.createComponent(CleOrganisation);
    http = TestBed.inject(HttpTestingController);
    f.detectChanges();
    http.expectOne('i18n/fr.json').flush({});
    const requete = http.expectOne(API);
    if (typeof reponse === 'number') {
      requete.flush({}, { status: reponse, statusText: 'Erreur' });
    } else {
      requete.flush(reponse);
    }
    const detecter = async () => {
      f.detectChanges();
      await f.whenStable();
      http.match((r) => r.url.endsWith('/referentiels/coffre-cles')).forEach((r) =>
        coffres ? r.flush(coffres) : r.flush({}, { status: 503, statusText: 'x' }));
      f.detectChanges();
    };
    await detecter();
    return { el: f.nativeElement as HTMLElement, detecter };
  }

  function soumettre(el: HTMLElement): void {
    el.querySelector('form')!.dispatchEvent(new Event('submit'));
  }

  it('présente la clé retenue avec le libellé de son coffre, jamais la clé de données', async () => {
    const { el } = await ecran(CLE);
    const texte = el.querySelector('.actuelle')!.textContent!;
    expect(texte).toContain('Azure Key Vault');
    expect(texte).toContain('https://coffre.vault.azure.net/keys/cle');
    expect(texte).toContain('2');
    expect(el.querySelector('button[type="submit"]')!.textContent).toContain('cle.changer');
  });

  it('sans clé retenue, le dit et propose d\'en retenir une', async () => {
    const { el } = await ecran(404);
    expect(el.querySelector('.actuelle')!.textContent).toContain('cle.aucune');
    expect(el.querySelector('button[type="submit"]')!.textContent).toContain('cle.retenir');
  });

  it('signale l\'échec du chargement, et garde le code du coffre si son référentiel manque', async () => {
    const echec = await ecran(500);
    expect(echec.el.querySelector('[role="alert"]')!.textContent).toContain('cle.erreur');
    expect(echec.el.querySelector('form')).toBeNull();
    TestBed.resetTestingModule();
    const sansLibelles = await ecran(CLE, null);
    expect(sansLibelles.el.querySelector('.actuelle')!.textContent).toContain('azure-key-vault');
  });

  it('dit quoi corriger sans appeler le serveur, puis retient la clé saisie', async () => {
    const { el, detecter } = await ecran(404);
    const liste = el.querySelector('select') as HTMLSelectElement;
    expect(liste.value).toBe('plateforme');
    soumettre(el);
    await detecter();
    expect(el.querySelector('[role="alert"]')!.textContent).toContain('cle.aCorriger');
    expect(el.querySelector('#cle-uri')!.getAttribute('aria-invalid')).toBe('true');
    expect(el.querySelector('#cle-uri-aide')!.textContent).toContain('cle.uriRequise');
    liste.value = 'azure-key-vault';
    liste.dispatchEvent(new Event('change'));
    const uri = el.querySelector('#cle-uri') as HTMLInputElement;
    uri.value = ' https://coffre.vault.azure.net/keys/cle ';
    uri.dispatchEvent(new Event('input'));
    await detecter();
    soumettre(el);
    const put = http.expectOne((r) => r.method === 'PUT' && r.url === API);
    expect(put.request.body).toEqual({ coffre: 'azure-key-vault', uriCle: 'https://coffre.vault.azure.net/keys/cle' });
    put.flush(CLE);
    await detecter();
    expect(el.querySelector('[role="status"]')!.textContent).toContain('cle.retenue');
    expect(el.querySelector('.actuelle')!.textContent).toContain('Azure Key Vault');
    expect(uri.value).toBe('');
  });

  it('explique un refus du serveur par son type, et retombe sur un message général', async () => {
    const { el, detecter } = await ecran(404);
    const uri = el.querySelector('#cle-uri') as HTMLInputElement;
    uri.value = 'https://coffre.vault.azure.net/keys/cle';
    uri.dispatchEvent(new Event('input'));
    soumettre(el);
    http.expectOne((r) => r.method === 'PUT').flush({ type: 'https://vinasign.ca/problemes/cle-organisation-inaccessible' }, { status: 422, statusText: 'x' });
    await detecter();
    expect(el.querySelector('[role="alert"]')!.textContent).toContain('cle.inaccessible');
    soumettre(el);
    http.expectOne((r) => r.method === 'PUT').flush('', { status: 500, statusText: 'x' });
    await detecter();
    expect(el.querySelector('[role="alert"]')!.textContent).toContain('cle.erreurEnregistrement');
  });

  it('refuse un coffre non choisi', async () => {
    const { el, detecter } = await ecran(404, { ...COFFRES, valeurs: [] });
    const uri = el.querySelector('#cle-uri') as HTMLInputElement;
    uri.value = 'https://coffre.vault.azure.net/keys/cle';
    uri.dispatchEvent(new Event('input'));
    soumettre(el);
    await detecter();
    expect(el.querySelector('.message-champ.erreur-champ')!.textContent).toContain('cle.coffreRequis');
  });
});
