import { Injectable, Signal, inject, signal } from '@angular/core';
import { LangueService } from '@vinasign/commun';
import { ConsoleApi, ValeurConfiance } from './console.api';

/** Tonalités d'affichage portées par l'attribut « tonalite » du référentiel des états ; le symbole double la couleur. */
export type Tonalite = 'succes' | 'alerte' | 'erreur' | 'neutre';
const SYMBOLES: Record<Tonalite, string> = { succes: '✓', alerte: '!', erreur: '✕', neutre: '•' };

/**
 * Référentiels des services de confiance (états, motifs, types d'opération), chargés une fois par type. Libellés,
 * descriptions et tonalités en viennent : l'écran n'écrit aucune valeur de liste.
 */
@Injectable({ providedIn: 'root' })
export class ReferentielsConsole {
  private readonly api = inject(ConsoleApi);
  private readonly langues = inject(LangueService);
  private readonly charges = new Map<string, Signal<readonly ValeurConfiance[]>>();

  valeurs(type: string): Signal<readonly ValeurConfiance[]> {
    let valeurs = this.charges.get(type);
    if (valeurs === undefined) {
      const lues = signal<readonly ValeurConfiance[]>([]);
      this.api.referentiel(type).subscribe({ next: (v) => lues.set(v), error: () => this.charges.delete(type) });
      valeurs = lues.asReadonly();
      this.charges.set(type, valeurs);
    }
    return valeurs;
  }

  valeur(type: string, code: string): ValeurConfiance | undefined {
    return this.valeurs(type)().find((v) => v.code === code);
  }

  /** Libellé dans la langue courante, sinon dans une autre, sinon le code : une valeur reste toujours nommée. */
  libelle(type: string, code: string): string {
    const v = this.valeur(type, code);
    return v === undefined ? code : this.libelleDe(v);
  }

  libelleDe(v: ValeurConfiance): string {
    return v.libelles[this.langues.langue()] ?? Object.values(v.libelles)[0] ?? v.code;
  }

  /** Description par langue, portée par l'attribut « description » suivi du code de langue (descriptionFr…). */
  description(v: ValeurConfiance): string {
    const langue = this.langues.langue();
    const cle = 'description' + langue.charAt(0).toUpperCase() + langue.slice(1);
    const texte = v.attributs[cle];
    return typeof texte === 'string' ? texte : '';
  }

  tonalite(code: string): Tonalite {
    const t = this.valeur('etat-service-confiance', code)?.attributs['tonalite'];
    return typeof t === 'string' && t in SYMBOLES ? (t as Tonalite) : 'neutre';
  }

  /** État affiché : symbole et libellé, la couleur n'étant qu'un redoublement (1.4.1). */
  etat(code: string): { readonly tonalite: Tonalite; readonly texte: string } {
    const tonalite = this.tonalite(code);
    return { tonalite, texte: `${SYMBOLES[tonalite]} ${this.libelle('etat-service-confiance', code)}` };
  }
}
