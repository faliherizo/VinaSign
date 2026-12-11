import { SEAL_REQUESTS, demandeCachet, monter, texte } from '../../essais';
import { Demandes } from './demandes';

describe('Demandes (écran 02, liste)', () => {
  it('liste les demandes en attente ; celle que la personne a saisie est signalée d\'emblée', () => {
    const { el, http, f } = monter(Demandes);
    expect(texte(el.querySelector('.vs-chargement'))).toBe('chargement');
    http.expectOne(SEAL_REQUESTS).flush([demandeCachet(), demandeCachet(true, { id: 'd2', sujet: 'O=Centre Horizon' })]);
    f.detectChanges();
    expect(texte(el.querySelector('.aide'))).toBe('2 demandes.attendentPlusieurs');
    const lignes = el.querySelectorAll('tbody tr');
    expect(texte(lignes[0].querySelector('a'))).toBe('Clinique Rivière-Claire');
    expect(lignes[0].querySelector('a')?.getAttribute('href')).toBe('/demandes/d1');
    expect(texte(lignes[0])).toContain('cachet-organisation');
    expect(texte(lignes[0].querySelector('.vs-pastille'))).toBe('• demandes.aApprouver');
    expect(texte(lignes[1].querySelector('a'))).withContext('sans CN : le nom distinctif entier').toBe('O=Centre Horizon');
    expect(texte(lignes[1].querySelector('.vs-pastille'))).toBe('! demandes.parVous');
    expect(lignes[1].querySelector('td')?.getAttribute('data-libelle')).toBe('demandes.organisation');
  });

  it('sans demande, le dit au singulier comme au pluriel', () => {
    const { el, http, f } = monter(Demandes);
    http.expectOne(SEAL_REQUESTS).flush([]);
    f.detectChanges();
    expect(texte(el.querySelector('.aide'))).toBe('0 demandes.attendent');
    expect(texte(el.querySelector('.vs-vide'))).toBe('demandes.aucune');
  });

  it('cachets inactifs ou panne : un message, sans liste', () => {
    const { el, http, f } = monter(Demandes);
    http.expectOne(SEAL_REQUESTS).flush({ type: 'https://vinasign.ca/problemes/cachets-organisation-inactifs' }, { status: 404, statusText: 'Introuvable' });
    f.detectChanges();
    expect(texte(el.querySelector('[role=alert]'))).toBe('demandes.inactif');
    expect(el.querySelector('table, .vs-chargement')).toBeNull();
  });

  it('une autre panne reste générique', () => {
    const { el, http, f } = monter(Demandes);
    http.expectOne(SEAL_REQUESTS).flush(null, { status: 500, statusText: 'Erreur' });
    f.detectChanges();
    expect(texte(el.querySelector('[role=alert]'))).toBe('demandes.erreur');
  });
});
