import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { CertificatEmis, RevocationSuivie } from '../console.api';
import { CERTIFICAT, CONSOLE, ETATS, MOTIFS, monter, suivie, texte } from '../../essais';
import { Revocations } from './revocations';

describe('Révocations (écran 03, saisie)', () => {
  function ecran(enAttente: RevocationSuivie[] | null = []) {
    const m = monter(Revocations);
    m.http.expectOne(`${CONSOLE}/referentials/motif-revocation`).flush(MOTIFS);
    m.http.expectOne(`${CONSOLE}/referentials/etat-service-confiance`).flush(ETATS);
    const r = m.http.expectOne(`${CONSOLE}/revocations`);
    if (enAttente === null) {
      r.flush({}, { status: 500, statusText: 'Erreur' });
    } else {
      r.flush(enAttente);
    }
    m.f.detectChanges();
    const saisir = (selecteur: string, valeur: string) => {
      const champ = m.el.querySelector(selecteur) as HTMLInputElement;
      champ.value = valeur;
      champ.dispatchEvent(new Event('input'));
      m.f.detectChanges();
    };
    const soumettre = (indice: number) => {
      (m.el.querySelectorAll('form')[indice] as HTMLFormElement).dispatchEvent(new Event('submit'));
      m.f.detectChanges();
    };
    const motif = (code: string) => {
      (m.el.querySelector(`#motif-${code}`) as HTMLInputElement).dispatchEvent(new Event('change'));
      m.f.detectChanges();
    };
    return { ...m, saisir, soumettre, motif };
  }

  function rechercher(e: ReturnType<typeof ecran>, certificats: CertificatEmis[] | 'introuvable' | 'panne'): void {
    e.saisir('#numero', '4F:2A:91:0C:7D:13:E8:55');
    e.soumettre(0);
    const r = e.http.expectOne(`${CONSOLE}/certificates/${encodeURIComponent('4F:2A:91:0C:7D:13:E8:55')}`);
    if (certificats === 'introuvable') {
      r.flush({ type: 'https://vinasign.ca/problemes/confiance-introuvable' }, { status: 404, statusText: 'Not Found' });
    } else if (certificats === 'panne') {
      r.flush({}, { status: 502, statusText: 'Bad Gateway' });
    } else {
      r.flush(certificats);
    }
    e.f.detectChanges();
  }

  it('présente la progression, les motifs du référentiel avec leur description, et aucune liste à confirmer quand il n\'y en a pas', () => {
    const { el } = ecran();
    expect(el.querySelector('[aria-current=step]')?.textContent).toContain('revocation.etape.demande');
    expect(el.querySelector('.a-confirmer')).toBeNull();
    const radio = el.querySelector('#motif-compromission-cle') as HTMLInputElement;
    expect(texte(el.querySelector(`label[for=${radio.id}]`))).toBe('Compromission de la clé');
    expect(texte(el.querySelector(`#${radio.getAttribute('aria-describedby')}`))).toContain('clé privée');
    expect(el.querySelector('#compromission')).withContext('aucun motif choisi : pas de date').toBeNull();
    expect(texte(el.querySelector('button.danger'))).toBe('revocation.demander');
  });

  it('liste les révocations des autres à confirmer et les siennes à suivre ; une liste illisible reste vide', () => {
    const { el } = ecran([suivie('proposee', false), suivie('proposee', true, {})]);
    const lignes = el.querySelectorAll('.a-confirmer tbody tr');
    expect(texte(lignes[0])).toContain('4F:2A:91:0C:7D:13:E8:55');
    expect(texte(lignes[0])).toContain('Compromission de la clé');
    expect(texte(lignes[0])).toContain('A. Tremblay');
    expect(lignes[0].querySelector('a')?.getAttribute('href')).toBe('/revocations/r1');
    expect(texte(lignes[0].querySelector('a'))).toContain('revocation.relire');
    expect(texte(lignes[1])).toContain('revocation.vous');
    expect(texte(lignes[1].querySelector('a'))).toContain('revocation.suivre');
  });

  it('une liste des demandes illisible reste vide sans bloquer la saisie', () => {
    const { el } = ecran(null);
    expect(el.querySelector('.a-confirmer')).toBeNull();
    expect(el.querySelector('#numero')).not.toBeNull();
  });

  it('retrouve le certificat par son numéro et le montre ; la date n\'est demandée que si le motif l\'exige', () => {
    const e = ecran();
    rechercher(e, [CERTIFICAT]);
    const carte = e.el.querySelector('section[aria-labelledby=trouve-titre]')!;
    expect(texte(carte)).toContain('Clinique Rivière-Claire');
    expect(texte(carte)).toContain('signatures');
    expect(texte(carte.querySelector('.vs-pastille'))).toBe('✓ Valide');
    e.motif('remplace');
    expect(e.el.querySelector('#compromission')).toBeNull();
    e.motif('compromission-cle');
    expect(e.el.querySelector('#compromission')?.getAttribute('type')).toBe('datetime-local');
  });

  it('demande la révocation au nom de la personne et ouvre son suivi', () => {
    const e = ecran();
    const naviguer = spyOn(TestBed.inject(Router), 'navigate').and.resolveTo(true);
    rechercher(e, [CERTIFICAT]);
    e.motif('compromission-cle');
    e.saisir('#compromission', '2026-03-10T09:15');
    e.soumettre(1);
    const envoi = e.http.expectOne({ method: 'POST', url: `${CONSOLE}/revocations` });
    expect(envoi.request.body).toEqual({ autorite: 'signatures', numero: '4f2a910c7d13e855', motif: 'compromission-cle',
      dateCompromission: new Date('2026-03-10T09:15').toISOString() });
    expect((e.el.querySelector('button.danger') as HTMLButtonElement).disabled).toBeTrue();
    envoi.flush(suivie('proposee', true));
    expect(naviguer).toHaveBeenCalledWith(['/revocations', 'r1']);
  });

  it('un motif sans date n\'envoie pas de date', () => {
    const e = ecran();
    rechercher(e, [CERTIFICAT]);
    e.motif('remplace');
    e.soumettre(1);
    expect(e.http.expectOne({ method: 'POST', url: `${CONSOLE}/revocations` }).request.body).toEqual({ autorite: 'signatures', numero: '4f2a910c7d13e855', motif: 'remplace' });
  });

  it('dit quoi corriger avant tout envoi : certificat à chercher, motif, date manquante ou future', () => {
    const e = ecran();
    e.soumettre(1);
    expect(texte(e.el.querySelector('#numero-erreur'))).toBe('revocation.chercherDabord');
    expect(e.el.querySelector('#numero')?.getAttribute('aria-invalid')).toBe('true');
    expect(texte(e.el.querySelector('fieldset .erreur'))).toBe('revocation.motifRequis');
    rechercher(e, [CERTIFICAT]);
    e.motif('compromission-cle');
    e.soumettre(1);
    expect(texte(e.el.querySelector('#compromission ~ .erreur'))).toBe('revocation.dateRequise');
    e.saisir('#compromission', '2999-01-01T00:00');
    e.soumettre(1);
    expect(texte(e.el.querySelector('#compromission ~ .erreur'))).toBe('revocation.dateRequise');
    e.http.expectNone(`${CONSOLE}/revocations`);
  });

  it('refuse un numéro vide, signale un numéro inconnu et une panne de recherche', () => {
    const e = ecran();
    e.soumettre(0);
    expect(texte(e.el.querySelector('#numero-erreur'))).toBe('revocation.numeroRequis');
    rechercher(e, 'introuvable');
    expect(texte(e.el.querySelector('#numero-erreur'))).toBe('revocation.introuvable');
    rechercher(e, 'panne');
    expect(texte(e.el.querySelector('#numero-erreur'))).toBe('revocation.erreurRecherche');
  });

  it('plusieurs autorités pour un numéro : il faut choisir le certificat', () => {
    const e = ecran();
    rechercher(e, [CERTIFICAT, { ...CERTIFICAT, autorite: 'infrastructure', titulaire: 'CN=Serveur' }]);
    expect(e.el.querySelector('section[aria-labelledby=trouve-titre]')).toBeNull();
    e.motif('remplace');
    e.soumettre(1);
    expect(texte(e.el.querySelector('#numero-erreur'))).toBe('revocation.choisirCertificat');
    const choix = e.el.querySelectorAll('input[name=autorite]');
    (choix[1] as HTMLInputElement).dispatchEvent(new Event('change'));
    e.f.detectChanges();
    expect(texte(e.el.querySelector('section[aria-labelledby=trouve-titre]'))).toContain('Serveur');
  });

  it('un certificat déjà révoqué ne peut pas l\'être de nouveau', () => {
    const e = ecran();
    rechercher(e, [{ ...CERTIFICAT, etat: 'revoque', revoqueLe: '2027-03-01T00:00:00Z' }]);
    e.motif('remplace');
    e.soumettre(1);
    expect(texte(e.el.querySelector('#numero-erreur'))).toBe('revocation.dejaRevoque');
  });

  it('un certificat dont le serveur omet « revoqueLe » (nul non sérialisé) se révoque', () => {
    const e = ecran();
    const { revoqueLe: _omis, ...sansDate } = CERTIFICAT as typeof CERTIFICAT & { revoqueLe?: unknown };
    rechercher(e, [sansDate as typeof CERTIFICAT]);
    e.motif('remplace');
    e.soumettre(1);
    expect(e.el.querySelector('#numero-erreur')).toBeNull();
    e.http.expectOne({ method: 'POST', url: `${CONSOLE}/revocations` });
  });

  it('traduit le refus du service et rouvre le bouton ; « Annuler » vide le formulaire', () => {
    const e = ecran();
    rechercher(e, [CERTIFICAT]);
    e.motif('remplace');
    e.soumettre(1);
    e.http.expectOne({ method: 'POST', url: `${CONSOLE}/revocations` })
      .flush({ type: 'https://vinasign.ca/problemes/habilitation-insuffisante' }, { status: 403, statusText: 'Forbidden' });
    e.f.detectChanges();
    expect(texte(e.el.querySelector('.bandeau.erreur'))).toBe('refus.habilitation');
    expect((e.el.querySelector('button.danger') as HTMLButtonElement).disabled).toBeFalse();
    e.soumettre(1);
    e.http.expectOne({ method: 'POST', url: `${CONSOLE}/revocations` }).flush({}, { status: 500, statusText: 'Erreur' });
    e.f.detectChanges();
    expect(texte(e.el.querySelector('.bandeau.erreur'))).toBe('revocation.erreurEnvoi');
    (e.el.querySelector('form.colonne button[type=button]') as HTMLButtonElement).click();
    e.f.detectChanges();
    expect((e.el.querySelector('#numero') as HTMLInputElement).value).toBe('');
    expect(e.el.querySelector('section[aria-labelledby=trouve-titre]')).toBeNull();
    expect(e.el.querySelector('.bandeau.erreur')).toBeNull();
  });
});
