import { date, dateHeure, duree, empreinteAbregee, heure, instantUtc, millisecondes, nomCommun, numeroSerie } from './formats';

describe('formats de la console', () => {
  it('garde l\'unité et le signe des mesures, un tiret pour une mesure inconnue', () => {
    expect(millisecondes(0.38, 'fr')).toBe('+0,38 ms');
    expect(millisecondes(-0.5, 'en')).toBe('-0.5 ms');
    expect(millisecondes(100, 'fr', false)).toBe('100 ms');
    expect(millisecondes(0, 'fr')).toBe('0 ms');
    expect(millisecondes(null, 'fr')).toBe('—');
    expect(millisecondes(undefined, 'fr')).toBe('—');
  });

  it('écrit dates et heures dans la langue, un tiret pour une date absente', () => {
    expect(date('2046-12-18T00:00:00Z', 'fr')).toContain('2046');
    expect(date(null, 'fr')).toBe('—');
    expect(date(undefined, 'fr')).toBe('—');
    expect(dateHeure(undefined, 'fr')).toBe('—');
    expect(dateHeure('2027-03-10T09:31:00Z', 'en')).toContain('2027');
    expect(dateHeure(null, 'fr')).toBe('—');
    expect(heure('2027-03-10T09:31:00Z', 'fr')).toMatch(/\d{2}:\d{2}:\d{2}/);
  });

  it('rend l\'instant chaîné du journal en UTC, à la seconde', () => {
    expect(instantUtc('2027-03-10T14:31:02Z')).toBe('2027-03-10 14:31:02');
    expect(instantUtc('2027-03-10T14:31:02.123456Z')).toBe('2027-03-10 14:31:02');
  });

  it('compte une durée en heures, minutes et secondes, jamais négative', () => {
    const maintenant = new Date('2027-03-10T21:00:00Z');
    expect(duree('2027-03-10T10:17:53Z', maintenant)).toBe('10 h 42 min 07 s');
    expect(duree('2027-03-10T20:58:05Z', maintenant)).toBe('1 min 55 s');
    expect(duree('2027-03-10T22:00:00Z', maintenant)).toBe('0 min 00 s');
  });

  it('écrit le numéro de série comme au certificat et abrège les empreintes', () => {
    expect(numeroSerie('4f2a910c7d13e855')).toBe('4F:2A:91:0C:7D:13:E8:55');
    expect(numeroSerie('f2a')).toBe('0F:2A');
    expect(numeroSerie('')).toBe('');
    expect(empreinteAbregee('9c1e00000000a04b')).toBe('9c1e…a04b');
    expect(empreinteAbregee('abc')).toBe('abc');
  });

  it('nomme une autorité par le CN de son nom distinctif, à défaut par le nom entier', () => {
    expect(nomCommun('CN=Racine VinaSign,O=Vina,C=CA')).toBe('Racine VinaSign');
    expect(nomCommun('O=Vina, CN= AC Signatures ')).toBe('AC Signatures');
    expect(nomCommun('O=Vina')).toBe('O=Vina');
  });
});
