/** Mise en forme des mesures et des dates de la console, dans la langue courante ; l'unité reste dans le texte. */

/** Mesure absente : null, ou champ omis par le serveur (les nuls ne sont pas sérialisés). */
export function millisecondes(valeur: number | null | undefined, langue: string, signe = true): string {
  if (valeur == null) {
    return '—';
  }
  const nombre = new Intl.NumberFormat(langue, { maximumFractionDigits: 2, signDisplay: signe ? 'exceptZero' : 'auto' }).format(valeur);
  return `${nombre} ms`;
}

export function date(iso: string | null | undefined, langue: string): string {
  return iso == null ? '—' : new Intl.DateTimeFormat(langue, { dateStyle: 'medium', timeZone: 'UTC' }).format(new Date(iso));
}

export function dateHeure(iso: string | null | undefined, langue: string): string {
  return iso == null ? '—' : new Intl.DateTimeFormat(langue, { dateStyle: 'medium', timeStyle: 'short' }).format(new Date(iso));
}

/** Instant du journal, en UTC et à la seconde, comme il est chaîné. */
export function instantUtc(iso: string): string {
  return iso.replace('T', ' ').replace(/(\.\d+)?Z$/, '');
}

export function heure(iso: string, langue: string): string {
  return new Intl.DateTimeFormat(langue, { timeStyle: 'medium' }).format(new Date(iso));
}

/** Durée écoulée, en heures, minutes et secondes (« 10 h 42 min 07 s »). */
export function duree(depuis: string, maintenant: Date): string {
  const s = Math.max(0, Math.floor((maintenant.getTime() - new Date(depuis).getTime()) / 1000));
  const h = Math.floor(s / 3600);
  const m = Math.floor((s % 3600) / 60);
  const deux = (n: number) => String(n).padStart(2, '0');
  return h > 0 ? `${h} h ${deux(m)} min ${deux(s % 60)} s` : `${m} min ${deux(s % 60)} s`;
}

/** Numéro de série tel qu'il figure au certificat : octets en majuscules séparés par deux-points. */
export function numeroSerie(hex: string): string {
  const pair = hex.length % 2 === 0 ? hex : '0' + hex;
  return (pair.match(/../g) ?? []).join(':').toUpperCase();
}

/** Empreinte abrégée à l'écran ; l'empreinte complète reste dans le nom accessible et à l'export. */
export function empreinteAbregee(empreinte: string): string {
  return empreinte.length <= 10 ? empreinte : `${empreinte.slice(0, 4)}…${empreinte.slice(-4)}`;
}

/** Nom commun d'un nom distinctif (CN=…), à défaut le nom distinctif entier. */
export function nomCommun(dn: string): string {
  return /(?:^|,)\s*CN=([^,]+)/.exec(dn)?.[1]?.trim() ?? dn;
}
