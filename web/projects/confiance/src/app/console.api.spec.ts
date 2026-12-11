import { TestBed } from '@angular/core/testing';
import { HttpTestingController } from '@angular/common/http/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { fournisseursDeTest } from '../../../commun/src/test-outils';
import { ConsoleApi, typeProbleme } from './console.api';
import { CONSOLE } from '../essais';

describe('ConsoleApi', () => {
  let api: ConsoleApi;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: fournisseursDeTest() });
    api = TestBed.inject(ConsoleApi);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('lit supervision, référentiels, certificats et révocations sous /api/v1/platform/trust', () => {
    api.supervision().subscribe();
    api.referentiel('motif-revocation').subscribe();
    api.certificats('4F:2A').subscribe();
    api.enAttente().subscribe();
    api.revocation('r 1').subscribe();
    http.expectOne(`${CONSOLE}/supervision`);
    http.expectOne(`${CONSOLE}/referentials/motif-revocation`);
    http.expectOne(`${CONSOLE}/certificates/4F%3A2A`);
    http.expectOne(`${CONSOLE}/revocations`);
    http.expectOne(`${CONSOLE}/revocations/r%201`);
  });

  it('demande, confirme et rejette une révocation', () => {
    api.demander({ autorite: 'signatures', numero: '4f2a', motif: 'remplace' }).subscribe();
    api.confirmer('r1').subscribe();
    api.rejeter('r1').subscribe();
    expect(http.expectOne({ method: 'POST', url: `${CONSOLE}/revocations` }).request.body).toEqual({ autorite: 'signatures', numero: '4f2a', motif: 'remplace' });
    expect(http.expectOne({ method: 'POST', url: `${CONSOLE}/revocations/r1/confirmation` }).request.body).toBeNull();
    http.expectOne({ method: 'POST', url: `${CONSOLE}/revocations/r1/rejection` });
  });

  it('ne transmet au journal que les filtres renseignés, et exporte en binaire', () => {
    api.journal({ operation: 'crl-publiee', du: '', au: '2027-03-10', avant: 42 }).subscribe();
    api.journal({}).subscribe();
    api.verification().subscribe();
    api.exporter().subscribe();
    expect(http.expectOne((r) => r.url === `${CONSOLE}/journal` && r.params.keys().length === 3).request.params.toString())
      .toBe('operation=crl-publiee&au=2027-03-10&avant=42');
    http.expectOne((r) => r.url === `${CONSOLE}/journal` && r.params.keys().length === 0);
    http.expectOne(`${CONSOLE}/journal/verification`);
    expect(http.expectOne(`${CONSOLE}/journal/export`).request.responseType).toBe('blob');
  });

  it('soumet le contenu brut d\'un export, en JSON, pour vérification', () => {
    api.verifierExport('{"format":"vinasign-journal-confiance/2"}').subscribe();
    const r = http.expectOne({ method: 'POST', url: `${CONSOLE}/journal/export/verification` });
    expect(r.request.body).toBe('{"format":"vinasign-journal-confiance/2"}');
    expect(r.request.headers.get('Content-Type')).toBe('application/json');
  });

  it('extrait le type d\'un problème RFC 9457, vide sinon', () => {
    expect(typeProbleme(new HttpErrorResponse({ error: { type: 'https://vinasign.ca/problemes/meme-personne' } }))).toBe('meme-personne');
    expect(typeProbleme(new HttpErrorResponse({ error: 'texte' }))).toBe('');
    expect(typeProbleme(null)).toBe('');
  });
});
