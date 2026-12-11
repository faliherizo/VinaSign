import { HttpClient } from '@angular/common/http';
import { Component, effect, inject, signal } from '@angular/core';
import { CONFIGURATION, LangueService, Referentiel, ReferentielService, TraductionService } from '@vinasign/commun';

/** Fichier téléchargeable chez les services de confiance ; `taille` en octets, absente si non annoncée. */
export interface FichierPublie {
  adresse: string;
  taille: number | null;
}

export interface CertificatPublie {
  code: string;
  nom: string;
  /** SHA-256 du certificat DER, en hexadécimal minuscule. */
  empreinteSha256: string;
  fin: string;
  fichier: FichierPublie;
}

export interface RevocationPubliee {
  autorite: string;
  prochaineMiseAJour: string | null;
  fichier: FichierPublie;
}

export interface PolitiquePubliee {
  code: string;
  version: string | null;
  date: string | null;
  fichier: FichierPublie;
}

/** Forme rendue par GET /api/v1/trust-anchors (VS-175) ; `publiees` faux tant qu'aucun service n'est relié. */
export interface AncresPubliees {
  publiees: boolean;
  certificats: CertificatPublie[];
  revocations: RevocationPubliee[];
  politiques: PolitiquePubliee[];
}

/** Référentiel qui nomme chaque document de politique, par son code de publication. */
export const REFERENTIEL_POLITIQUES = 'politique-publiee';

const HEURE = 3_600_000;
const DEUX_JOURS = 48 * HEURE;

/** « 3A:9F:C1:… » : l'empreinte en majuscules, groupée par deux caractères, comme l'affichent les outils de certificats. */
export function empreinteGroupee(hex: string): string {
  return (hex.toUpperCase().match(/.{1,2}/g) ?? []).join(':');
}

/** Nom du fichier au bout de l'adresse : « racine.cer ». */
export function nomFichier(adresse: string): string {
  return new URL(adresse).pathname.split('/').pop()!;
}

/**
 * Page publique « Ancres de confiance » (VS-175) : certificats d'AC de l'ICP Vina et leur empreinte, listes de
 * révocation, politiques, et la marche à suivre pour installer la racine dans Adobe Reader. Comparer l'empreinte avant
 * toute installation est la consigne principale : l'empreinte est affichée en entier et se copie d'un geste. Les fichiers
 * se téléchargent à l'adresse publique des services de confiance.
 */
@Component({
  selector: 'app-ancres',
  templateUrl: './ancres.html',
  styleUrl: './ancres.css',
})
export class Ancres {
  private readonly http = inject(HttpClient);
  private readonly api = inject(CONFIGURATION).apiUrl + '/api/v1/trust-anchors';
  private readonly referentiels = inject(ReferentielService);
  protected readonly langues = inject(LangueService);
  protected readonly i18n = inject(TraductionService);
  protected readonly ancres = signal<AncresPubliees | null>(null);
  protected readonly erreur = signal(false);
  protected readonly politiques = signal<Referentiel | null>(null);
  /** Message après une copie d'empreinte, annoncé par une région polie. */
  protected readonly copie = signal('');
  protected readonly empreinte = empreinteGroupee;
  protected readonly fichier = nomFichier;

  constructor() {
    this.http.get<AncresPubliees>(this.api).subscribe({
      next: (a) => this.ancres.set(a),
      error: () => this.erreur.set(true),
    });
    effect(() => {
      this.referentiels.referentiel(REFERENTIEL_POLITIQUES, this.langues.langue()).subscribe({
        next: (r) => this.politiques.set(r),
        error: () => this.politiques.set(null),
      });
    });
  }

  /** Libellé du référentiel dans la langue courante ; à défaut, le code publié. */
  protected libellePolitique(code: string): string {
    return this.politiques()?.valeurs.find((v) => v.code === code)?.libelle ?? code;
  }

  /** Date AAAA-MM-JJ, comparable telle quelle à celle du procès-verbal de cérémonie. */
  protected date(iso: string): string {
    return iso.slice(0, 10);
  }

  /** « 1,2 Ko » ; vide si la taille n'est pas annoncée. */
  protected taille(f: FichierPublie): string {
    if (f.taille === null) {
      return '';
    }
    const langue = this.langues.langue();
    if (f.taille < 1024) {
      return new Intl.NumberFormat(langue, { style: 'unit', unit: 'byte', unitDisplay: 'short' }).format(f.taille);
    }
    return new Intl.NumberFormat(langue, { style: 'unit', unit: 'kilobyte', unitDisplay: 'short', maximumFractionDigits: 1 })
      .format(f.taille / 1024);
  }

  /** Format et taille, entre parenthèses après le nom du fichier. */
  protected format(type: string, f: FichierPublie): string {
    const taille = this.taille(f);
    return `(${this.i18n.t(type)}${taille ? ', ' + taille : ''})`;
  }

  /** « dans 5 h » sous deux jours ; sinon la date ; « non annoncée » si la liste n'en donne pas. */
  protected prochaine(r: RevocationPubliee): string {
    if (r.prochaineMiseAJour === null) {
      return this.i18n.t('ancres.sansEcheance');
    }
    const ecart = new Date(r.prochaineMiseAJour).getTime() - Date.now();
    if (ecart > 0 && ecart < DEUX_JOURS) {
      return new Intl.RelativeTimeFormat(this.langues.langue(), { numeric: 'auto', style: 'short' }).format(Math.max(1, Math.round(ecart / HEURE)), 'hour');
    }
    return this.date(r.prochaineMiseAJour);
  }

  protected version(p: PolitiquePubliee): string {
    if (p.version === null) {
      return p.date === null ? this.i18n.t('ancres.versionNonIndiquee') : p.date;
    }
    return p.date === null ? p.version : `${p.version} — ${p.date}`;
  }

  /** Copie l'empreinte complète, groupée comme à l'écran, pour la coller dans l'outil de comparaison. */
  protected copier(c: CertificatPublie): void {
    this.copie.set('');
    navigator.clipboard.writeText(empreinteGroupee(c.empreinteSha256)).then(
      () => this.copie.set(`${this.i18n.t('ancres.copiee')} ${c.nom}`),
      () => this.copie.set(this.i18n.t('ancres.copieImpossible')),
    );
  }
}
