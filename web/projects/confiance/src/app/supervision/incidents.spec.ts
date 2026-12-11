import { TestBed } from '@angular/core/testing';
import { SessionPortail } from '@vinasign/commun';
import { CAUSES_INCIDENT, CONSOLE, incident, monter, siteA, siteB, texte } from '../../essais';
import { IncidentSuivi } from '../console.api';
import { Incidents } from './incidents';

describe('Incidents (écran 01, « Ouvrir l\'incident »)', () => {
  let attache: HTMLElement | null = null;
  afterEach(() => attache?.remove());

  function ecran(ouverts: IncidentSuivi[] | null = [], officier = true) {
    const m = monter(Incidents, { sites: [siteA(), siteB()] });
    attache = document.body.appendChild(m.el);
    spyOn(TestBed.inject(SessionPortail), 'aLeRole').and.callFake((r: string) => officier && r === 'officier-securite');
    m.http.expectOne(`${CONSOLE}/referentials/cause-incident-confiance`).flush(CAUSES_INCIDENT);
    const liste = m.http.expectOne(`${CONSOLE}/incidents`);
    if (ouverts === null) {
      liste.flush({}, { status: 500, statusText: 'Erreur' });
    } else {
      liste.flush(ouverts);
    }
    m.f.detectChanges();
    const ouvrir = () => { (m.el.querySelector('.entete-incidents button') as HTMLButtonElement).click(); m.f.detectChanges(); };
    const saisir = (selecteur: string, valeur: string, evenement = 'input') => {
      const champ = m.el.querySelector(selecteur) as HTMLInputElement;
      champ.value = valeur;
      champ.dispatchEvent(new Event(evenement));
    };
    const soumettre = () => { (m.el.querySelector('form button[type=submit]') as HTMLButtonElement).click(); m.f.detectChanges(); };
    return { ...m, ouvrir, saisir, soumettre };
  }

  it('liste les incidents ouverts, sous le nom de la personne ou « vous », avec la procédure quand la cause est une clé', () => {
    const { el } = ecran([incident('cle-racine', false, { section: '3.5', adresse: 'https://plan.essai#procedure-3-5' }),
      incident('autre', true), incident('cle-delegue-ocsp', false, { section: '3.3' }), incident('derive-horloge', false, null, true)]);
    const lignes = el.querySelectorAll('tbody tr');
    expect(lignes.length).toBe(4);
    expect(texte(lignes[0].querySelector('td'))).toBe('Clé de la racine');
    expect(texte(lignes[0])).toContain('a · racine');
    expect(texte(lignes[0])).toContain('A. Tremblay,');
    expect(lignes[0].querySelector('a')?.getAttribute('href')).toBe('https://plan.essai#procedure-3-5');
    expect(lignes[0].querySelector('a')?.getAttribute('rel')).toBe('noopener');
    expect(texte(lignes[1])).toContain('autre');
    expect(texte(lignes[1])).toContain('incident.vous,');
    expect(texte(lignes[1])).toContain('— · —');
    expect(texte(lignes[1].querySelectorAll('td')[3])).toBe('—');
    expect(lignes[2].querySelector('a')).toBeNull();
    expect(texte(lignes[2].querySelectorAll('td')[3])).toBe('§ 3.3');
    expect(texte(lignes[3])).withContext('nom inconnu : l\'identifiant').toContain('officier-a,');
    expect(el.querySelectorAll('th[scope=col]').length).toBe(4);
  });

  it('sans incident, le dit', () => {
    expect(texte(ecran([]).el.querySelector('.vs-vide'))).toBe('incident.aucun');
  });

  it('une liste illisible se lit comme vide ; seul l\'officier de sécurité peut ouvrir un incident', () => {
    const { el } = ecran(null, false);
    expect(texte(el.querySelector('.vs-vide'))).toBe('incident.aucun');
    expect(el.querySelector('button')).toBeNull();
  });

  it('ouvre le formulaire en place, le focus sur son titre ; les causes viennent du référentiel avec leur description', () => {
    const { el, ouvrir } = ecran();
    ouvrir();
    const form = el.querySelector('form#incident-formulaire')!;
    expect(document.activeElement).toBe(el.querySelector('#incident-formulaire-titre'));
    expect(el.querySelector('.entete-incidents button')).withContext('le bouton laisse place au formulaire').toBeNull();
    expect(form.querySelector('fieldset legend')).not.toBeNull();
    const causes = Array.from(form.querySelectorAll('fieldset .choix'));
    expect(causes.map((c) => texte(c.querySelector('label')))).toEqual(['Clé de la racine', 'Dérive d\'horloge', 'autre']);
    expect(texte(causes[0].querySelector('.aide'))).toBe('La clé de la racine est compromise.');
    expect(texte(causes[2].querySelector('.aide'))).toBe('');
    expect(causes[0].querySelector('input')?.getAttribute('aria-describedby')).toBe('cause-cle-racine-description');
    expect(Array.from(form.querySelectorAll('#incident-site option')).map((o) => texte(o))).toEqual(['incident.nonPrecise', 'supervision.site a', 'supervision.site b']);
    expect(Array.from(form.querySelectorAll('#incident-autorite option')).map((o) => o.getAttribute('value'))).toEqual(['', 'racine', 'tsa-b']);
    expect(form.querySelector('textarea')?.getAttribute('maxlength')).toBe('500');
  });

  it('refuse une déclaration incomplète : erreurs reliées aux champs, focus sur le premier, rien n\'est envoyé', () => {
    const { el, ouvrir, soumettre, http, f } = ecran();
    ouvrir();
    soumettre();
    f.detectChanges();
    const cause = el.querySelector('fieldset')!;
    expect(cause.getAttribute('aria-invalid')).toBe('true');
    expect(cause.getAttribute('aria-describedby')).toBe('incident-cause-erreur');
    expect(texte(el.querySelector('#incident-cause-erreur'))).toBe('incident.causeRequise');
    const constat = el.querySelector('textarea')!;
    expect(constat.getAttribute('aria-invalid')).toBe('true');
    expect(constat.getAttribute('aria-describedby')).toBe('incident-description-aide incident-description-erreur');
    expect(texte(el.querySelector('#incident-description-erreur'))).toBe('incident.descriptionRequise');
    expect(texte(el.querySelector('form [role=alert]'))).toBe('incident.corriger');
    expect(document.activeElement).toBe(cause);
    http.expectNone(`${CONSOLE}/incidents`);
  });

  it('refuse un courriel dans le constat avant tout envoi', () => {
    const { el, ouvrir, saisir, soumettre, f, http } = ecran();
    ouvrir();
    (el.querySelector('#cause-autre') as HTMLInputElement).click();
    saisir('textarea', 'Signalé par x@y.ca');
    soumettre();
    f.detectChanges();
    expect(el.querySelector('fieldset')?.getAttribute('aria-invalid')).toBeNull();
    expect(texte(el.querySelector('#incident-description-erreur'))).toBe('incident.descriptionPersonnelle');
    expect(document.activeElement).toBe(el.querySelector('textarea'));
    http.expectNone(`${CONSOLE}/incidents`);
  });

  it('déclare l\'incident, l\'ajoute en tête de liste, annonce l\'ouverture et indique la procédure de la clé', () => {
    const { el, ouvrir, saisir, soumettre, http, f } = ecran([incident('autre', false)]);
    ouvrir();
    (el.querySelector('#cause-cle-racine') as HTMLInputElement).click();
    saisir('#incident-site', 'b', 'change');
    saisir('#incident-autorite', 'racine', 'change');
    saisir('textarea', '  Accès au coffre constaté  ');
    f.detectChanges();
    expect(texte(el.querySelector('#incident-description-aide'))).toContain('(28 / 500)');
    soumettre();
    const envoi = http.expectOne({ method: 'POST', url: `${CONSOLE}/incidents` });
    expect(envoi.request.body).toEqual({ cause: 'cle-racine', description: 'Accès au coffre constaté', site: 'b', autorite: 'racine' });
    expect((el.querySelector('form button[type=submit]') as HTMLButtonElement).disabled).toBeTrue();
    envoi.flush(incident('cle-racine', true, { section: '3.5', adresse: 'https://plan.essai#procedure-3-5' }));
    f.detectChanges();
    f.detectChanges();
    expect(el.querySelector('form')).toBeNull();
    expect(texte(el.querySelector('[role=status]'))).toBe('incident.ouvert');
    const bandeau = el.querySelector('.bandeau')!;
    expect(bandeau.classList).toContain('alerte');
    expect(texte(bandeau)).toContain('incident.procedureAide incident.procedure § 3.5');
    expect(bandeau.querySelector('a')?.getAttribute('href')).toBe('https://plan.essai#procedure-3-5');
    expect(el.querySelectorAll('tbody tr').length).toBe(2);
    expect(texte(el.querySelector('tbody tr'))).toContain('incident.vous');
    expect(document.activeElement).toBe(el.querySelector('.entete-incidents button'));
  });

  it('une procédure sans adresse ni section se nomme seule ; une cause sans clé renvoie à l\'exploitation habituelle', () => {
    const { el, ouvrir, saisir, soumettre, http, f } = ecran();
    for (const [cause, procedure, attendu] of [
      ['cle-racine', { section: null, adresse: null }, 'incident.procedureAide incident.procedure'],
      ['cle-racine', { section: '3.5', adresse: null }, 'incident.procedure § 3.5'],
      ['cle-racine', { section: null, adresse: 'https://plan.essai' }, 'incident.procedure'],
      ['autre', null, 'incident.sansProcedure']] as const) {
      ouvrir();
      (el.querySelector(`#cause-${cause}`) as HTMLInputElement).click();
      saisir('textarea', 'Constat');
      soumettre();
      const envoi = http.expectOne({ method: 'POST', url: `${CONSOLE}/incidents` });
      expect(envoi.request.body).toEqual({ cause, description: 'Constat' });
      envoi.flush(incident(cause, true, procedure));
      f.detectChanges();
      const bandeau = el.querySelector('.bandeau')!;
      expect(texte(bandeau)).toContain(attendu);
      expect(bandeau.classList).toContain(procedure === null ? 'succes' : 'alerte');
    }
  });

  it('un refus des services est dit sans fermer le formulaire ; « Annuler » le referme et rend le focus au bouton', () => {
    const { el, ouvrir, saisir, soumettre, http, f } = ecran();
    for (const [type, message] of [['parametres-confiance-invalides', 'incident.parametres'], ['habilitation-insuffisante', 'refus.habilitation'], ['', 'incident.erreurEnvoi']]) {
      ouvrir();
      (el.querySelector('#cause-autre') as HTMLInputElement).click();
      saisir('textarea', 'Constat');
      soumettre();
      http.expectOne(`${CONSOLE}/incidents`).flush({ type: `https://vinasign.ca/problemes/${type}` }, { status: 400, statusText: 'Refus' });
      f.detectChanges();
      expect(texte(el.querySelector('form .bandeau.erreur'))).toBe(message);
      expect((el.querySelector('form button[type=submit]') as HTMLButtonElement).disabled).toBeFalse();
      (el.querySelector('form button[type=button]') as HTMLButtonElement).click();
      f.detectChanges();
      f.detectChanges();
      expect(el.querySelector('form')).toBeNull();
      expect(document.activeElement).toBe(el.querySelector('.entete-incidents button'));
    }
  });

  it('un incident ouvert avant la lecture de la liste en devient le premier élément', () => {
    const m = monter(Incidents);
    m.f.componentInstance.ouvrir();
    m.f.detectChanges();
    m.http.expectOne(`${CONSOLE}/referentials/cause-incident-confiance`).flush(CAUSES_INCIDENT);
    m.f.detectChanges();
    (m.el.querySelector('#cause-autre') as HTMLInputElement).click();
    const constat = m.el.querySelector('textarea')!;
    constat.value = 'Constat';
    constat.dispatchEvent(new Event('input'));
    (m.el.querySelector('form button[type=submit]') as HTMLButtonElement).click();
    m.http.expectOne({ method: 'POST', url: `${CONSOLE}/incidents` }).flush(incident('autre', true));
    m.f.detectChanges();
    expect(m.el.querySelectorAll('tbody tr').length).toBe(1);
  });

  it('ouvert depuis la carte d\'un site, le formulaire a déjà ce site choisi', () => {
    const { f, el } = ecran();
    f.componentInstance.ouvrir('b');
    f.detectChanges();
    expect((el.querySelector('#incident-site') as HTMLSelectElement).value).toBe('b');
  });
});
