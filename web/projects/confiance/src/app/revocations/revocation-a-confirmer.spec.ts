import { CERTIFICAT, CONSOLE, ETATS, MOTIFS, monter, suivie, texte } from '../../essais';
import { RevocationAConfirmer } from './revocation-a-confirmer';
import { RevocationSuivie } from '../console.api';

describe('Révocation à confirmer (écran 03, second contrôle)', () => {
  function ecran(vue: RevocationSuivie | 'introuvable', certificat: 'ok' | 'panne' = 'ok') {
    const m = monter(RevocationAConfirmer, { id: 'r1' });
    m.http.expectOne(`${CONSOLE}/referentials/motif-revocation`).flush(MOTIFS);
    m.http.expectOne(`${CONSOLE}/referentials/etat-service-confiance`).flush(ETATS);
    const r = m.http.expectOne(`${CONSOLE}/revocations/r1`);
    if (vue === 'introuvable') {
      r.flush({ type: 'https://vinasign.ca/problemes/confiance-introuvable' }, { status: 404, statusText: 'Not Found' });
    } else {
      r.flush(vue);
      const c = m.http.expectOne(`${CONSOLE}/certificates/${vue.operation.parametres['numero'] ?? ''}`);
      if (certificat === 'ok') {
        c.flush([{ ...CERTIFICAT, autorite: 'infrastructure', titulaire: 'CN=Autre' }, CERTIFICAT]);
      } else {
        c.flush({}, { status: 502, statusText: 'Bad Gateway' });
      }
    }
    m.f.detectChanges();
    return m;
  }

  it('la seconde personne voit qui a demandé, relit le certificat et le motif, puis confirme', () => {
    const { el, http, f } = ecran(suivie('proposee', false, { autorite: 'signatures', numero: '4f2a910c7d13e855', motif: 'compromission-cle',
      dateCompromission: '2027-03-10T09:15:00Z' }));
    expect(el.querySelector('[aria-current=step]')?.textContent).toContain('revocation.etape.controle');
    expect(el.querySelector('.etapes li')?.textContent).toContain('revocation.faite');
    expect(texte(el.querySelector('.bandeau.info strong'))).toContain('controle.demandeePar A. Tremblay');
    const recap = texte(el.querySelector('.recapitulatif'));
    expect(recap).toContain('4F:2A:91:0C:7D:13:E8:55');
    expect(recap).toContain('Clinique Rivière-Claire');
    expect(recap).toContain('Compromission de la clé');
    expect(recap).toContain('revocation.dateCompromission');
    expect(recap).toContain('controle.expire');
    (el.querySelector('button.danger') as HTMLButtonElement).click();
    f.detectChanges();
    expect((el.querySelector('button.danger') as HTMLButtonElement).disabled).toBeTrue();
    http.expectOne({ method: 'POST', url: `${CONSOLE}/revocations/r1/confirmation` }).flush(suivie('approuvee', false));
    f.detectChanges();
    expect(texte(el.querySelector('.bandeau.succes strong'))).toContain('controle.confirmeePar M. Roy');
    expect(el.querySelector('[role=status]')?.textContent).toBe('controle.confirmee');
    expect(el.querySelector('button.danger')).toBeNull();
    expect(el.querySelector('[aria-current=step]')?.textContent).toContain('revocation.etape.publiee');
  });

  it('la seconde personne peut rejeter ; rien n\'est publié', () => {
    const { el, http, f } = ecran(suivie('proposee', false));
    (el.querySelectorAll('.vs-actions button')[1] as HTMLButtonElement).click();
    http.expectOne({ method: 'POST', url: `${CONSOLE}/revocations/r1/rejection` }).flush(suivie('rejetee', false));
    f.detectChanges();
    expect(texte(el.querySelector('.bandeau strong'))).toContain('controle.rejeteePar M. Roy');
    expect(texte(el.querySelector('.bandeau p'))).toBe('controle.rienPublie');
    expect(el.querySelector('[role=status]')?.textContent).toBe('controle.rejetee');
  });

  it('la personne qui a demandé ne peut pas décider : l\'écran le dit et n\'offre pas les boutons', () => {
    const { el } = ecran(suivie('proposee', true));
    expect(texte(el.querySelector('.bandeau.alerte strong'))).toBe('controle.parMoiTitre');
    expect(el.querySelector('button')).toBeNull();
    expect(el.querySelector('.vs-actions a')?.getAttribute('href')).toBe('/revocations');
  });

  it('un refus du service est traduit, le bouton rouvert', () => {
    const { el, http, f } = ecran(suivie('proposee', false));
    (el.querySelector('button.danger') as HTMLButtonElement).click();
    http.expectOne(`${CONSOLE}/revocations/r1/confirmation`).flush({ type: 'x/operation-deja-decidee' }, { status: 409, statusText: 'Conflict' });
    f.detectChanges();
    expect(texte(el.querySelector('[role=alert]'))).toBe('refus.dejaDecidee');
    (el.querySelector('button.danger') as HTMLButtonElement).click();
    http.expectOne(`${CONSOLE}/revocations/r1/confirmation`).flush({}, { status: 500, statusText: 'Erreur' });
    f.detectChanges();
    expect(texte(el.querySelector('[role=alert]'))).toBe('controle.erreurDecision');
    expect((el.querySelector('button.danger') as HTMLButtonElement).disabled).toBeFalse();
  });

  it('une demande expirée est close ; un certificat illisible laisse un tiret', () => {
    const { el } = ecran(suivie('expiree', false), 'panne');
    expect(texte(el.querySelector('.bandeau strong'))).toBe('controle.close');
    expect(texte(el.querySelector('.recapitulatif'))).toContain('revocation.titulaire —');
    expect(texte(el.querySelector('.recapitulatif'))).not.toContain('controle.expire');
  });

  it('une demande sans paramètres ni noms connus montre les identifiants', () => {
    const vue = suivie('approuvee', false, {});
    const { el } = ecran({ ...vue, proposeurNom: null, decideurNom: null });
    expect(texte(el.querySelector('.bandeau.succes strong'))).toContain('officier-b');
  });

  it('une demande introuvable est signalée', () => {
    const { el } = ecran('introuvable');
    expect(texte(el.querySelector('[role=alert]'))).toBe('refus.introuvable');
    expect(el.querySelector('.recapitulatif')).toBeNull();
  });

  it('une demande d\'un autre officier, sans nom connu, nomme son identifiant', () => {
    const vue = suivie('proposee', false);
    const { el } = ecran({ ...vue, proposeurNom: null });
    expect(texte(el.querySelector('.bandeau.info strong'))).toContain('officier-a');
  });

  it('un rejet décidé sans nom connu nomme l\'identifiant du décideur', () => {
    const { el } = ecran({ ...suivie('rejetee', false), decideurNom: null });
    expect(texte(el.querySelector('.bandeau strong'))).toContain('officier-b');
  });
});
