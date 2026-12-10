import { TestBed } from '@angular/core/testing';
import { HttpTestingController } from '@angular/common/http/testing';
import { Router, provideRouter } from '@angular/router';
import { fournisseursDeTest } from '../../../../commun/src/test-outils';
import { SessionPortail } from '../connexion/session-portail';
import { CLE_IDEMPOTENCE } from '../enveloppes/nouvelle-enveloppe';
import { Modeles } from './modeles';
import { VueModele } from './modeles.service';

const API = 'https://api.essai/api/v1';
const MODELE: VueModele = { id: 'm-1', version: 3, nom: 'Bail', mode: 'document', champs: [], creeLe: '2026-12-10T12:00:00Z',
  roles: [{ code: 'locataire', ordre: 1, type: 'invite', niveau: null }, { code: 'bailleur', ordre: 2, type: 'invite', niveau: 'avance' }] };

describe('Modèles (écran)', () => {
  let http: HttpTestingController;
  let el: HTMLElement;
  let detecter: () => void;
  let navigation: jasmine.Spy;

  function referentiels(): void {
    for (const type of ['mode-enveloppe', 'langue', 'type-signataire', 'niveau-authentification']) {
      http.match((r) => r.url === `${API}/referentiels/${type}`).forEach((r) => r.flush({ code: type, libelle: type, langue: 'fr',
        valeurs: [{ code: type + '-a', libelle: type + '-a', ordre: 1, attributs: {} }] }));
    }
    detecter();
  }

  function ecran(roles: string[], liste: VueModele[] | number = [MODELE]): void {
    spyOnProperty(navigator, 'language', 'get').and.returnValue('fr-CA');
    const session = { aLeRole: (r: string) => roles.includes(r) } as unknown as SessionPortail;
    TestBed.configureTestingModule({ imports: [Modeles], providers: [...fournisseursDeTest(), provideRouter([]),
      { provide: SessionPortail, useValue: session }, { provide: CLE_IDEMPOTENCE, useValue: () => 'cle-essai' }] });
    navigation = spyOn(TestBed.inject(Router), 'navigate').and.resolveTo(true);
    const f = TestBed.createComponent(Modeles);
    http = TestBed.inject(HttpTestingController);
    detecter = () => f.detectChanges();
    detecter();
    http.expectOne('i18n/fr.json').flush({});
    const requete = http.expectOne(`${API}/templates`);
    if (typeof liste === 'number') {
      requete.flush({}, { status: liste, statusText: 'Erreur' });
    } else {
      requete.flush(liste);
    }
    detecter();
    el = f.nativeElement as HTMLElement;
    referentiels();
  }

  function saisir(selecteur: string, valeur: string): void {
    const champ = el.querySelector(selecteur) as HTMLInputElement;
    champ.value = valeur;
    champ.dispatchEvent(new Event('input'));
  }

  function joindre(): void {
    const champ = el.querySelector('input[type=file]') as HTMLInputElement;
    const transfert = new DataTransfer();
    transfert.items.add(new File(['%PDF-1.7'], 'bail.pdf', { type: 'application/pdf' }));
    champ.files = transfert.files;
    champ.dispatchEvent(new Event('change'));
  }

  function soumettre(classe: string): void {
    el.querySelector(`form.${classe}`)!.dispatchEvent(new Event('submit'));
    detecter();
  }

  afterEach(() => http.verify());

  it('liste les modèles ; l\'auditeur les consulte sans pouvoir en créer ni les utiliser', () => {
    ecran(['auditeur']);
    expect(el.querySelector('.cartes')!.textContent).toContain('Bail');
    expect(el.querySelector('.cartes dl')!.textContent).toContain('3');
    expect(el.querySelector('form')).toBeNull();
    expect(el.querySelector('.cartes button')).toBeNull();
  });

  it('dit qu\'il n\'y a aucun modèle', () => {
    ecran(['auditeur'], []);
    expect(el.querySelector('.aucun')).not.toBeNull();
  });

  it('dit que le chargement a échoué', () => {
    ecran(['auditeur'], 503);
    expect(el.querySelector('[role=alert]')!.textContent).toContain('modeles.erreur.chargement');
  });

  it('enregistre un modèle : ordre des rôles par position, niveau vide envoyé comme absent', () => {
    ecran(['preparateur'], []);
    saisir('input[name=nom]', ' Bail ');
    saisir('input[name=role0]', ' locataire ');
    (el.querySelector('form.creation fieldset > button') as HTMLButtonElement).click();
    detecter();
    referentiels();
    saisir('input[name=role1]', 'bailleur');
    (el.querySelectorAll('select')[4] as HTMLSelectElement).value = 'niveau-authentification-a';
    el.querySelectorAll('select')[4].dispatchEvent(new Event('change'));
    soumettre('creation');
    soumettre('creation');
    const requete = http.expectOne(`${API}/templates`);
    expect(requete.request.method).toBe('POST');
    expect(requete.request.body).toEqual({ nom: 'Bail', mode: 'mode-enveloppe-a', champs: [], roles: [
      { code: 'locataire', ordre: 1, type: 'type-signataire-a', niveau: null },
      { code: 'bailleur', ordre: 2, type: 'type-signataire-a', niveau: 'niveau-authentification-a' }] });
    requete.flush(MODELE);
    detecter();
    expect(el.querySelector('.cartes')!.textContent).toContain('Bail');
    expect(el.querySelector('[role=status]')!.textContent).toContain('modeles.enregistre');
    expect((el.querySelector('input[name=nom]') as HTMLInputElement).value).toBe('');
  });

  it('retire un rôle de la saisie', () => {
    ecran(['preparateur'], []);
    (el.querySelector('form.creation fieldset > button') as HTMLButtonElement).click();
    detecter();
    referentiels();
    expect(el.querySelectorAll('form.creation [role=group]').length).toBe(2);
    (el.querySelector('form.creation [role=group] button') as HTMLButtonElement).click();
    detecter();
    expect(el.querySelectorAll('form.creation [role=group]').length).toBe(1);
  });

  it('explique un modèle refusé, et retombe sur le message générique pour un problème non prévu', () => {
    ecran(['preparateur'], []);
    soumettre('creation');
    http.expectOne(`${API}/templates`).flush({ type: 'https://vinasign/problemes/modele-invalide' }, { status: 422, statusText: 'x' });
    detecter();
    expect(el.querySelector('[role=alert]')!.textContent).toContain('modeles.erreur.invalide');
    soumettre('creation');
    http.expectOne(`${API}/templates`).flush(null, { status: 500, statusText: 'x' });
    detecter();
    expect(el.querySelector('[role=alert]')!.textContent).toContain('modeles.erreur.generique');
  });

  it('crée une enveloppe à partir d\'un modèle en nommant la personne de chaque rôle, y dépose le document, puis ouvre l\'enveloppe', () => {
    ecran(['preparateur']);
    (el.querySelector('.cartes button') as HTMLButtonElement).click();
    detecter();
    referentiels();
    expect(el.querySelectorAll('form.utilisation [role=group]').length).toBe(2);
    saisir('form.utilisation input[name=reference]', ' BAIL-7 ');
    saisir('form.utilisation input[name=echeance]', '2026-12-31');
    saisir('input[name=nom0]', ' Zoé ');
    saisir('input[name=courriel0]', ' zoe@exemple.ca ');
    saisir('input[name=nom1]', 'Léo');
    joindre();
    soumettre('utilisation');
    soumettre('utilisation');
    const requete = http.expectOne(`${API}/templates/m-1/envelopes`);
    expect(requete.request.headers.get('Idempotency-Key')).toBe('cle-essai');
    expect(requete.request.body).toEqual({ externalReference: 'BAIL-7', expiresAt: new Date('2026-12-31T23:59:59').toISOString(), version: 3,
      signataires: [{ role: 'locataire', nom: 'Zoé', courriel: 'zoe@exemple.ca', langue: 'fr' },
        { role: 'bailleur', nom: 'Léo', courriel: '', langue: 'fr' }] });
    requete.flush({ id: 'e-9', referenceExterne: 'BAIL-7', statut: 'brouillon' });
    http.expectOne(`${API}/envelopes/e-9/documents`).flush({ id: 'd-1', url: 'https://depot.essai/d-1', expireLe: '2026-12-10T13:00:00Z' });
    const depot = http.expectOne('https://depot.essai/d-1');
    expect(depot.request.body).toEqual(jasmine.any(File));
    depot.flush(null);
    http.expectOne(`${API}/envelopes/e-9/documents/d-1/confirmation`).flush({ id: 'e-9', referenceExterne: 'BAIL-7', statut: 'brouillon' });
    expect(navigation).toHaveBeenCalledWith(['/enveloppes', 'e-9']);
  });

  it('exige une échéance et un document, signale une référence déjà prise et permet d\'annuler', () => {
    ecran(['preparateur']);
    (el.querySelector('.cartes button') as HTMLButtonElement).click();
    detecter();
    referentiels();
    soumettre('utilisation');
    expect(el.querySelector('[role=alert]')!.textContent).toContain('modeles.erreur.echeance');
    saisir('form.utilisation input[name=echeance]', '2026-12-31');
    soumettre('utilisation');
    expect(el.querySelector('[role=alert]')!.textContent).toContain('modeles.erreur.document');
    joindre();
    soumettre('utilisation');
    http.expectOne(`${API}/templates/m-1/envelopes`).flush({ type: 'urn:x/reference-externe-deja-utilisee' }, { status: 409, statusText: 'x' });
    detecter();
    expect(el.querySelector('[role=alert]')!.textContent).toContain('modeles.erreur.reference');
    (el.querySelector('form.utilisation .barre-envoi button[type=button]') as HTMLButtonElement).click();
    detecter();
    expect(el.querySelector('form.utilisation')).toBeNull();
  });
});
