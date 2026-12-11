import { SEAL_REQUESTS, demandeCachet, monter, texte } from '../../essais';
import { DemandeCachet } from '../console.api';
import { DemandeADecider } from './demande-a-decider';

describe('Demande à décider (écran 02, détail)', () => {
  let attache: HTMLElement | null = null;
  afterEach(() => attache?.remove());

  const MOTIFS = [{ code: 'nom-non-conforme', libelles: { fr: 'Nom distinctif non conforme', en: 'Non-compliant name' } },
    { code: 'sans-libelle', libelles: {} }, { code: 'anglais', libelles: { en: 'English only' } }];

  function ecran(demande: DemandeCachet | null = demandeCachet(), motifs: object | null = MOTIFS) {
    const m = monter(DemandeADecider, { id: 'd1' });
    attache = document.body.appendChild(m.el);
    const lecture = m.http.expectOne(`${SEAL_REQUESTS}/refusal-reasons`);
    if (motifs === null) {
      lecture.flush(null, { status: 500, statusText: 'Erreur' });
    } else {
      lecture.flush(motifs);
    }
    const d = m.http.expectOne(`${SEAL_REQUESTS}/d1`);
    if (demande === null) {
      d.flush({ type: 'https://vinasign.ca/problemes/cachet-sans-demande-en-attente' }, { status: 404, statusText: 'Introuvable' });
    } else {
      d.flush(demande);
    }
    m.f.detectChanges();
    const bouton = (texteBouton: string) => Array.from(m.el.querySelectorAll('button')).find((b) => texte(b) === texteBouton) as HTMLButtonElement;
    return { ...m, bouton };
  }

  it('montre tout ce qu\'il faut pour décider, puis offre l\'approbation et le refus motivé', () => {
    const { el, bouton } = ecran();
    expect(texte(el.querySelector('h2'))).toBe('Clinique Rivière-Claire — demandes.cachet');
    const lignes = texte(el.querySelector('dl'));
    expect(lignes).toContain('✓ demandes.oui, 1 mars 2027');
    expect(lignes).toContain('CN=Clinique Rivière-Claire,O=Clinique Rivière-Claire,C=CA');
    expect(lignes).toContain('signatures');
    expect(lignes).toContain('cachet-organisation');
    expect(lignes).toContain('demandes.cleDansLeModule');
    expect(lignes).toContain('A. Tremblay,');
    expect(el.querySelector('#raison')).toBeNull();
    expect(bouton('demandes.approuver').disabled).toBeFalse();
    expect(bouton('demandes.approuver').getAttribute('aria-describedby')).toBeNull();
    expect(Array.from(el.querySelectorAll('#motif-refus option')).map((o) => texte(o)))
      .toEqual(['demandes.choisirMotif', 'Nom distinctif non conforme', 'sans-libelle', 'English only']);
    expect(el.querySelector('[role=status]')?.classList).toContain('visuellement-masque');
  });

  it('qui demande n\'approuve pas : le bandeau le dit avant le clic, l\'approbation est désactivée et le refus retiré', () => {
    const { el, bouton } = ecran(demandeCachet(true, { organisationVerifieeLe: null, cleDansLeModule: false, demandeurNom: null }));
    const raison = el.querySelector('#raison')!;
    expect(raison.classList).toContain('alerte');
    expect(texte(raison.querySelector('strong'))).toBe('demandes.raison.memePersonne');
    expect(bouton('demandes.approuver').disabled).toBeTrue();
    expect(bouton('demandes.approuver').getAttribute('aria-describedby')).toBe('raison');
    expect(el.querySelector('form')).toBeNull();
    const lignes = texte(el.querySelector('dl'));
    expect(lignes).toContain('! demandes.non');
    expect(lignes).toContain('demandes.cleAbsente');
    expect(lignes).toContain('demandes.vous (personnel:operateur-a),');
    expect(el.querySelector('a[href="/demandes"]')).not.toBeNull();
  });

  it('une autre raison du serveur reste dite, sans détail', () => {
    const { el } = ecran(demandeCachet(false, { peutDecider: false, raison: 'autre-chose' }));
    expect(texte(el.querySelector('#raison strong'))).toBe('demandes.raison.autre');
  });

  it('approuve : la décision est annoncée et les actions retirées', () => {
    const { el, bouton, http, f } = ecran();
    bouton('demandes.approuver').click();
    const envoi = http.expectOne({ method: 'POST', url: `${SEAL_REQUESTS}/d1/approval` });
    f.detectChanges();
    expect(bouton('demandes.approuver').disabled).toBeTrue();
    envoi.flush(null, { status: 204, statusText: 'No Content' });
    f.detectChanges();
    const statut = el.querySelector('[role=status]')!;
    expect(texte(statut)).toBe('demandes.approuvee');
    expect(statut.classList).toContain('succes');
    expect(el.querySelector('.decision')).toBeNull();
  });

  it('refuser sans motif : erreur reliée au champ et focus dessus ; avec motif, le refus est envoyé', () => {
    const { el, bouton, http, f } = ecran();
    bouton('demandes.refuser').click();
    f.detectChanges();
    const champ = el.querySelector('#motif-refus') as HTMLSelectElement;
    expect(champ.getAttribute('aria-invalid')).toBe('true');
    expect(champ.getAttribute('aria-describedby')).toBe('motif-refus-erreur');
    expect(texte(el.querySelector('#motif-refus-erreur'))).toBe('demandes.motifRequis');
    expect(document.activeElement).toBe(champ);
    http.expectNone(`${SEAL_REQUESTS}/d1/refusal`);

    champ.value = 'nom-non-conforme';
    champ.dispatchEvent(new Event('change'));
    f.detectChanges();
    expect(champ.getAttribute('aria-invalid')).toBeNull();
    bouton('demandes.refuser').click();
    const envoi = http.expectOne({ method: 'POST', url: `${SEAL_REQUESTS}/d1/refusal` });
    expect(envoi.request.body).toEqual({ motif: 'nom-non-conforme' });
    envoi.flush(null, { status: 204, statusText: 'No Content' });
    f.detectChanges();
    expect(texte(el.querySelector('[role=status]'))).toBe('demandes.refusee');
  });

  it('un refus de l\'autorité est traduit ; un autre reste générique', () => {
    const { el, bouton, http, f } = ecran();
    for (const [type, message] of [['approbateur-non-distinct', 'demandes.refus.nonDistinct'], ['demande-deja-decidee', 'demandes.refus.dejaDecidee'],
      ['motif-refus-inconnu', 'demandes.refus.motifInconnu'], ['', 'demandes.erreurDecision']]) {
      bouton('demandes.approuver').click();
      http.expectOne(`${SEAL_REQUESTS}/d1/approval`).flush({ type: `https://vinasign.ca/problemes/${type}` }, { status: 409, statusText: 'Conflit' });
      f.detectChanges();
      expect(texte(el.querySelector('[role=alert]'))).toBe(message);
      expect(bouton('demandes.approuver').disabled).toBeFalse();
    }
  });

  it('une demande qui n\'attend plus est dite ; sans motifs lisibles, la liste reste vide', () => {
    const { el } = ecran(null, null);
    expect(texte(el.querySelector('[role=alert]'))).toBe('demandes.refus.plusEnAttente');
    expect(el.querySelector('section')).toBeNull();
  });
});
