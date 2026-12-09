#!/usr/bin/env python3
"""Génère les maquettes SVG de la piste Confiance (VS-E15 à VS-E20).

Une maquette est décrite par des blocs (titre, texte, carte, tableau, champ, boutons…) et rendue à deux largeurs de
référence : portable (1280 px) et téléphone (390 px). Les couleurs sont celles des jetons du thème clair
(web/projects/commun/styles/jetons.css) : la maquette montre ce que l'écran rendra, contrastes compris.

Les valeurs affichées (motifs, fournisseurs, juridictions, types d'opération) sont des exemples : à l'écran, elles
viennent des référentiels de l'API, jamais du code (règle « tout est dynamique »).

Usage : python3 docs/maquettes/confiance/generer.py   (réécrit les SVG du dossier svg/)
"""
from html import escape
from pathlib import Path

J = {
    "fond": "#f4f6f9", "surface": "#ffffff", "surface_alt": "#eaeff5", "texte": "#172231", "doux": "#4a5768",
    "bordure": "#6c7889", "separateur": "#d5dce5", "primaire": "#0b57a4", "sur_primaire": "#ffffff",
    "primaire_doux": "#e6f0fa", "lien": "#0a4f96", "erreur": "#b0241c", "erreur_fond": "#fcefee",
    "succes": "#1b6a34", "succes_fond": "#ebf6ee", "alerte": "#8a4600", "alerte_fond": "#fff3df",
    "info_fond": "#e8f1fb", "desactive_fond": "#e3e8ee", "desactive_texte": "#4f5b6b",
}
ETATS = {
    "succes": (J["succes_fond"], J["succes"], "✓"), "erreur": (J["erreur_fond"], J["erreur"], "✕"),
    "alerte": (J["alerte_fond"], J["alerte"], "!"), "info": (J["info_fond"], J["primaire"], "i"),
    "neutre": (J["surface_alt"], J["texte"], "•"),
}
POLICE = "system-ui, -apple-system, 'Segoe UI', Roboto, Arial, sans-serif"
CHASSE_FIXE = "ui-monospace, Menlo, Consolas, monospace"
ECART = 24


def largeur_texte(texte, taille, gras=False):
    return len(texte) * taille * (0.56 if gras else 0.52)


def couper(texte, largeur, taille, gras=False):
    maximum = max(8, int(largeur / (taille * (0.56 if gras else 0.52))))
    lignes, courante = [], ""
    for mot in texte.split():
        essai = f"{courante} {mot}".strip()
        if len(essai) > maximum and courante:
            lignes.append(courante)
            courante = mot
        else:
            courante = essai
    return lignes + ([courante] if courante else [])


def largeur_pastille(contenu):
    return len(contenu) * 14 * 0.6 + 36


def largeur_minimale(valeur):
    """Largeur sous laquelle une cellule déborderait : pastille entière, ou mot le plus long."""
    if isinstance(valeur, tuple) and valeur[0] == "pastille":
        return largeur_pastille(valeur[2]) + 24
    texte = valeur[-1] if isinstance(valeur, tuple) else str(valeur)
    taille = 13 if isinstance(valeur, tuple) and valeur[0] == "code" else 15
    facteur = 0.62 if taille == 13 else 0.55
    return max((len(m) for m in texte.split()), default=0) * taille * facteur + 24


class Toile:
    def __init__(self, largeur):
        self.largeur = largeur
        self.telephone = largeur < 600
        self.elements = []

    def rect(self, x, y, l, h, fond, trait=None, rayon=0, pointille=False, epaisseur=1):
        t = f' stroke="{trait}" stroke-width="{epaisseur}"' if trait else ""
        p = ' stroke-dasharray="8 6"' if pointille else ""
        self.elements.append(f'<rect x="{x:.0f}" y="{y:.0f}" width="{l:.0f}" height="{h:.0f}" rx="{rayon}" '
                             f'fill="{fond}"{t}{p}/>')

    def texte(self, x, y, contenu, taille=16, couleur=None, gras=False, ancre="start", police=POLICE, souligne=False):
        attributs = ' font-weight="700"' if gras else ""
        attributs += ' text-decoration="underline"' if souligne else ""
        self.elements.append(f'<text x="{x:.0f}" y="{y:.0f}" font-family="{police}" font-size="{taille}" '
                             f'fill="{couleur or J["texte"]}" text-anchor="{ancre}"{attributs}>{escape(contenu)}</text>')

    def ligne(self, x1, y1, x2, y2, couleur, epaisseur=1):
        self.elements.append(f'<line x1="{x1:.0f}" y1="{y1:.0f}" x2="{x2:.0f}" y2="{y2:.0f}" stroke="{couleur}" '
                             f'stroke-width="{epaisseur}"/>')

    def paragraphe(self, x, y, l, contenu, taille=16, couleur=None, gras=False, interligne=1.5):
        lignes = couper(contenu, l, taille, gras)
        for i, morceau in enumerate(lignes):
            self.texte(x, y + taille + i * taille * interligne, morceau, taille, couleur, gras)
        return len(lignes) * taille * interligne


# ---------------------------------------------------------------------------------------------------------- blocs
def pastille(t, x, y, etat, contenu):
    fond, couleur, symbole = ETATS[etat]
    libelle = f"{symbole} {contenu}"
    l = largeur_pastille(contenu)
    t.rect(x, y, l, 26, fond, couleur, 13)
    t.texte(x + 10, y + 18, libelle, 14, couleur, True)
    return l


def cellule(t, x, y, l, valeur):
    """Rend une valeur de cellule : texte, ("pastille", état, texte), ("lien", texte), ("code", texte)."""
    if isinstance(valeur, tuple) and valeur[0] == "pastille":
        pastille(t, x, y - 2, valeur[1], valeur[2])
        return 26
    if isinstance(valeur, tuple) and valeur[0] == "lien":
        return t.paragraphe(x, y - 4, l, valeur[1], 15, J["lien"]) or 22
    if isinstance(valeur, tuple) and valeur[0] == "code":
        lignes = couper(valeur[1], l, 13)
        for i, morceau in enumerate(lignes):
            t.texte(x, y + 12 + i * 20, morceau, 13, J["texte"], police=CHASSE_FIXE)
        return len(lignes) * 20
    return t.paragraphe(x, y - 4, l, str(valeur), 15)


def hauteur_cellule(t, l, valeur):
    sonde = Toile(t.largeur)
    return cellule(sonde, 0, 0, l, valeur)


def b_titre(t, x, y, l, niveau, contenu, sous=None):
    taille = {1: 26 if t.telephone else 32, 2: 22, 3: 18}[niveau]
    h = t.paragraphe(x, y - 4, l, contenu, taille, gras=True, interligne=1.25)
    if sous:
        h += 4 + t.paragraphe(x, y + h, l, sous, 16, J["doux"])
    return h + 8


def b_texte(t, x, y, l, contenu, doux=False):
    return t.paragraphe(x, y - 4, l, contenu, 16, J["doux"] if doux else None)


def b_bandeau(t, x, y, l, etat, titre, contenu=""):
    fond, couleur, symbole = ETATS[etat]
    interieur = l - 6 - 32
    sonde = Toile(t.largeur)
    h = sonde.paragraphe(0, 0, interieur, f"{symbole}  {titre}", 16, gras=True)
    h += sonde.paragraphe(0, 0, interieur, contenu, 15) + 4 if contenu else 0
    t.rect(x, y, l, h + 32, fond, None, 4)
    t.rect(x, y, 6, h + 32, couleur)
    hh = t.paragraphe(x + 22, y + 12, interieur, f"{symbole}  {titre}", 16, couleur if etat != "info" else J["texte"], True)
    if contenu:
        t.paragraphe(x + 22, y + 16 + hh, interieur, contenu, 15)
    return h + 32


def b_carte(t, x, y, l, titre, lignes=(), pied=None, accent=None):
    marge = 16 if t.telephone else 24
    interieur = l - 2 * marge
    empile = interieur < 420
    sonde = Toile(t.largeur)
    h = marge + b_titre(sonde, 0, 0, interieur, 3, titre)
    hauteurs = []
    for libelle, valeur in lignes:
        if empile:
            hl = 20 + hauteur_cellule(t, interieur, valeur) + 10
        else:
            hl = max(sonde.paragraphe(0, 0, interieur * .42, libelle, 15), hauteur_cellule(t, interieur * .56, valeur)) + 12
        hauteurs.append(hl)
    h += sum(hauteurs) + (52 if pied else 0) + marge - 8
    t.rect(x, y, l, h, J["surface"], J["separateur"], 8)
    if accent:
        t.rect(x, y, l, 6, ETATS[accent][1], None, 3)
    cy = y + marge + b_titre(t, x + marge, y + marge, interieur, 3, titre)
    for (libelle, valeur), hl in zip(lignes, hauteurs):
        if empile:
            t.texte(x + marge, cy + 14, libelle, 14, J["doux"])
            cellule(t, x + marge, cy + 22, interieur, valeur)
        else:
            t.paragraphe(x + marge, cy - 4, interieur * .42, libelle, 15, J["doux"])
            cellule(t, x + marge + interieur * .44, cy, interieur * .56, valeur)
        cy += hl
    if pied:
        b_boutons(t, x + marge, cy + 4, interieur, pied)
    return h


def b_tableau(t, x, y, l, entetes, lignes, legende=None):
    h0 = 0
    if legende:
        h0 = t.paragraphe(x, y - 4, l, legende, 15, J["doux"]) + 8
        y += h0
    minimums = [max([largeur_minimale(e) + 8] + [largeur_minimale(r[i]) for r in lignes]) for i, e in enumerate(entetes)]
    if t.telephone or sum(minimums) > l:
        # Trop étroit pour des colonnes : une carte par ligne (redistribution, WCAG 1.4.10), jamais un débordement.
        total = 0
        for ligne in lignes:
            paires = list(zip(entetes, ligne))
            total += b_carte(t, x, y + total, l, str(ligne[0]) if not isinstance(ligne[0], tuple) else ligne[0][-1],
                             paires[1:]) + 12
        return h0 + total - 12
    poids = []
    for i, e in enumerate(entetes):
        longueurs = [len(e)] + [len(v[-1]) + (6 if v[0] == "pastille" else 0) if isinstance(v, tuple) else len(str(v))
                                for v in (r[i] for r in lignes)]
        poids.append(min(max(longueurs), 34) + 4)
    reste = max(0, l - sum(minimums))
    largeurs = [m + reste * p / sum(poids) for m, p in zip(minimums, poids)]
    rangs = [36]
    for ligne in lignes:
        rangs.append(max(hauteur_cellule(t, lc - 20, v) for lc, v in zip(largeurs, ligne)) + 20)
    t.rect(x, y, l, sum(rangs), J["surface"], J["separateur"], 8)
    t.rect(x + 1, y + 1, l - 2, 35, J["surface_alt"], None, 7)
    cx = x
    for e, lc in zip(entetes, largeurs):
        t.texte(cx + 12, y + 24, e, 15, gras=True)
        cx += lc
    cy = y + 36
    for ligne, hr in zip(lignes, rangs[1:]):
        t.ligne(x, cy, x + l, cy, J["separateur"])
        cx = x
        for v, lc in zip(ligne, largeurs):
            cellule(t, cx + 12, cy + 12, lc - 20, v)
            cx += lc
        cy += hr
    return h0 + sum(rangs)


def b_boutons(t, x, y, l, boutons):
    cx, cy = x, y
    for libelle, genre in boutons:
        lb = min(l, largeur_texte(libelle, 16, True) + 36)
        if cx + lb > x + l and cx > x:
            cx, cy = x, cy + 56
        fond, trait, couleur = {
            "principal": (J["primaire"], J["primaire"], J["sur_primaire"]),
            "danger": (J["erreur"], J["erreur"], J["surface"]),
            "desactive": (J["desactive_fond"], J["desactive_texte"], J["desactive_texte"]),
        }.get(genre, (J["surface"], J["bordure"], J["primaire"]))
        t.rect(cx, cy, lb, 44, fond, trait, 6)
        t.texte(cx + lb / 2, cy + 28, libelle, 16, couleur, True, "middle")
        cx += lb + 12
    return cy - y + 44


def b_champ(t, x, y, l, libelle, valeur="", aide=None, genre="texte", erreur=None):
    h = t.paragraphe(x, y - 4, l, libelle, 16, gras=True) + 6
    trait = J["erreur"] if erreur else J["bordure"]
    t.rect(x, y + h, l, 44, J["surface_alt"] if genre == "lecture" else J["surface"], trait, 6, epaisseur=2 if erreur else 1)
    vide = valeur.startswith("…")
    t.texte(x + 12, y + h + 28, valeur.lstrip("…"), 16, J["doux"] if vide else J["texte"],
            police=CHASSE_FIXE if genre == "code" else POLICE)
    if genre == "liste":
        t.texte(x + l - 24, y + h + 28, "▾", 16, J["texte"])
    h += 44
    if erreur:
        h += 4 + t.paragraphe(x, y + h, l, f"✕ {erreur}", 15, J["erreur"], True)
    if aide:
        h += 4 + t.paragraphe(x, y + h, l, aide, 15, J["doux"])
    return h


def b_radios(t, x, y, l, legende, options):
    marge = 16
    sonde = Toile(t.largeur)
    hauteurs = [max(sonde.paragraphe(0, 0, l - 2 * marge - 44, lib, 16, gras=True)
                    + (sonde.paragraphe(0, 0, l - 2 * marge - 44, desc, 15) if desc else 0), 24) + 16
                for lib, desc, _ in options]
    h = 40 + sum(hauteurs) + 8
    t.rect(x, y + 10, l, h - 10, J["surface"], J["separateur"], 8)
    t.rect(x + 12, y, largeur_texte(legende, 16, True) + 16, 20, J["fond"])
    t.texte(x + 20, y + 16, legende, 16, gras=True)
    cy = y + 36
    for (lib, desc, choisi), hl in zip(options, hauteurs):
        t.elements.append(f'<circle cx="{x + marge + 12}" cy="{cy + 12}" r="11" fill="{J["surface"]}" '
                          f'stroke="{J["primaire"] if choisi else J["bordure"]}" stroke-width="2"/>')
        if choisi:
            t.elements.append(f'<circle cx="{x + marge + 12}" cy="{cy + 12}" r="6" fill="{J["primaire"]}"/>')
        hl1 = t.paragraphe(x + marge + 40, cy - 2, l - 2 * marge - 44, lib, 16, gras=True)
        if desc:
            t.paragraphe(x + marge + 40, cy + hl1 - 2, l - 2 * marge - 44, desc, 15, J["doux"])
        cy += hl
    return h


def b_depot(t, x, y, l, titre, sous):
    h = 176
    t.rect(x, y, l, h, J["surface"], J["bordure"], 8, pointille=True, epaisseur=2)
    t.texte(x + l / 2, y + 44, "⬆", 28, J["primaire"], ancre="middle")
    t.texte(x + l / 2, y + 80, titre, 17, gras=True, ancre="middle")
    t.texte(x + l / 2, y + 104, sous, 14, J["doux"], ancre="middle")
    b_boutons(t, x + l / 2 - 100, y + 118, 200, [("Choisir un fichier", "principal")])
    return h


def b_code(t, x, y, l, lignes):
    h = 24 + 22 * len(lignes)
    t.rect(x, y, l, h, J["surface_alt"], J["separateur"], 6)
    for i, morceau in enumerate(lignes):
        t.texte(x + 16, y + 28 + 22 * i, morceau[: int((l - 32) / 7.6)], 14, police=CHASSE_FIXE)
    return h


def b_details(t, x, y, l, resume, ouvert, blocs=()):
    t.rect(x, y, l, 44, J["surface"], J["separateur"], 6)
    t.texte(x + 16, y + 28, ("▾ " if ouvert else "▸ ") + resume, 16, gras=True)
    if not ouvert:
        return 44
    return 44 + 12 + rendre_blocs(t, x, y + 56, l, blocs)


def b_grille(t, x, y, l, colonnes, rapports=None):
    if t.telephone:
        return rendre_blocs(t, x, y, l, [b for c in colonnes for b in c])
    rapports = rapports or [1] * len(colonnes)
    utile = l - ECART * (len(colonnes) - 1)
    cx, hmax = x, 0
    for colonne, r in zip(colonnes, rapports):
        lc = utile * r / sum(rapports)
        hmax = max(hmax, rendre_blocs(t, cx, y, lc, colonne))
        cx += lc + ECART
    return hmax


def b_etapes(t, x, y, l, etapes, courante):
    """Progression numérotée (ex. double contrôle : demande → second contrôle → effet)."""
    n = len(etapes)
    pas = l / n
    for i, e in enumerate(etapes):
        cx = x + i * pas
        fait, cour = i < courante, i == courante
        couleur = J["succes"] if fait else (J["primaire"] if cour else J["bordure"])
        t.elements.append(f'<circle cx="{cx + 16}" cy="{y + 16}" r="15" fill="{couleur if (fait or cour) else J["surface"]}" '
                          f'stroke="{couleur}" stroke-width="2"/>')
        t.texte(cx + 16, y + 22, "✓" if fait else str(i + 1), 15, J["sur_primaire"] if (fait or cour) else J["texte"],
                True, "middle")
        hl = t.paragraphe(cx + 40, y - 2, pas - 48, e, 15, gras=cour)
    return 44 if not t.telephone else 64


BLOCS = {"titre": b_titre, "texte": b_texte, "bandeau": b_bandeau, "carte": b_carte, "tableau": b_tableau,
         "boutons": b_boutons, "champ": b_champ, "radios": b_radios, "depot": b_depot, "code": b_code,
         "details": b_details, "grille": b_grille, "etapes": b_etapes}


def rendre_blocs(t, x, y, l, blocs):
    cy = y
    for bloc in blocs:
        genre, *args = bloc
        if genre == "telephone" and not t.telephone or genre == "portable" and t.telephone:
            continue
        if genre in ("telephone", "portable"):
            cy += rendre_blocs(t, x, cy, l, args[0]) + ECART
            continue
        cy += BLOCS[genre](t, x, cy, l, *args) + ECART
    return cy - y - ECART if blocs else 0


# ------------------------------------------------------------------------------------------------------ gabarits
def entete(t, gabarit, actif):
    l = t.largeur
    marge = 16 if t.telephone else 64
    console = gabarit["genre"] == "console"
    t.rect(0, 0, l, 9999, J["fond"])
    h_barre = 112 if t.telephone else 64
    t.rect(0, 0, l, h_barre, J["surface"])
    t.elements.append(f'<rect x="{marge}" y="16" width="32" height="32" rx="8" fill="{J["primaire"]}"/>'
                      f'<path d="M{marge + 8} 33.5l5 5L{marge + 24} 26" fill="none" stroke="#fff" stroke-width="3" '
                      f'stroke-linecap="round" stroke-linejoin="round"/>')
    t.texte(marge + 44, 39, gabarit["marque"], 20, gras=True)
    if console and not t.telephone:
        pastille(t, marge + 52 + largeur_texte(gabarit["marque"], 20, True), 19, "alerte", gabarit["environnement"])
    elif console:
        pastille(t, l - marge - largeur_texte(gabarit["environnement"], 14, True) - 28, 19, "alerte", gabarit["environnement"])
    outils = gabarit["outils"]
    ox, oy = (marge, 64) if t.telephone else (l - marge - sum(largeur_texte(o, 16, True) + 48 for o, _ in outils), 10)
    for libelle, genre in outils:
        lb = largeur_texte(libelle, 16, genre != "texte") + 36
        if genre == "texte":
            t.texte(ox, oy + 28, libelle, 15, J["doux"])
            lb -= 16
        else:
            b_boutons(t, ox, oy, lb, [(libelle, genre)])
        ox += lb + 12
    # navigation : passe à la ligne sur téléphone ; lien actif en gras et souligné (jamais par la seule couleur)
    ny = h_barre
    positions, cx, cy = [], marge, ny
    for item in gabarit["nav"]:
        lb = largeur_texte(item, 16, True) + 24
        if cx + lb > l - marge:
            cx, cy = marge, cy + 44
        positions.append((item, cx, cy, lb))
        cx += lb
    h_nav = (cy - ny + 48) if gabarit["nav"] else 0
    t.rect(0, ny, l, h_nav, J["surface"])
    t.ligne(0, ny, l, ny, J["separateur"])
    for item, cx, cy, lb in positions:
        t.texte(cx, cy + 29, item, 16, J["primaire"] if item == actif else J["lien"], item == actif, souligne=True)
        if item == actif:
            t.rect(cx, cy + 40, largeur_texte(item, 16, True) - 4, 4, J["primaire"])
    t.ligne(0, ny + h_nav, l, ny + h_nav, J["separateur"])
    return ny + h_nav


def pied(t, y, gabarit):
    marge = 16 if t.telephone else 64
    t.ligne(0, y, t.largeur, y, J["separateur"])
    h = t.paragraphe(marge, y + 12, t.largeur - 2 * marge, gabarit["pied"], 15, J["doux"])
    return h + 32


def rendre(ecran, largeur, etat):
    t = Toile(largeur)
    gabarit = GABARITS[ecran["gabarit"]]
    y = entete(t, gabarit, ecran["actif"]) + (24 if t.telephone else 40)
    marge = 16 if t.telephone else 64
    contenu = min(largeur - 2 * marge, 1152)
    y += rendre_blocs(t, marge, y, contenu, etat["blocs"]) + 40
    y += pied(t, y, gabarit)
    t.elements[0] = f'<rect x="0" y="0" width="{largeur}" height="{y:.0f}" fill="{J["fond"]}"/>'
    titre = f'{ecran["titre"]} — {etat["nom"]} ({largeur} px)'
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {largeur} {y:.0f}" width="{largeur}" '
            f'height="{y:.0f}" role="img" aria-labelledby="titre desc">\n'
            f'<title id="titre">{escape(titre)}</title>\n<desc id="desc">{escape(etat["description"])}</desc>\n'
            + "\n".join(t.elements) + "\n</svg>\n")


GABARITS = {
    "console": {
        "genre": "console", "marque": "VinaSign Confiance", "environnement": "Laboratoire",
        "outils": [("Officier de sécurité", "texte"), ("Se déconnecter", "secondaire")],
        "nav": ["Supervision", "Demandes", "Révocations", "Journal", "Ancres publiées"],
        "pied": "Console d'exploitation de l'ICP Vina — réseau d'administration seulement, connexion avec MFA. "
                "Aide : procédures d'exploitation, plan de compromission.",
    },
    "portail": {
        "genre": "portail", "marque": "VinaSign", "outils": [("Français ▾", "secondaire"), ("Se déconnecter", "secondaire")],
        "nav": ["Accueil", "Enveloppes", "Facturation", "Confiance", "État du service"],
        "pied": "Besoin d'aide ? Écrivez à l'administrateur de votre organisation. État du service.",
    },
    "public": {
        "genre": "public", "marque": "VinaSign", "outils": [("Français ▾", "secondaire")],
        "nav": ["Accueil", "Vérifier un document", "Ancres de confiance", "État du service"],
        "pied": "VinaSign — signature et horodatage opérés de bout en bout par Vina IT Solution. "
                "Le document vérifié n'est jamais conservé.",
    },
}


def produire(ecrans, dossier):
    dossier.mkdir(parents=True, exist_ok=True)
    produits = []
    for cle, ecran in ecrans.items():
        for etat in ecran["etats"]:
            for largeur, suffixe in ((1280, "portable"), (390, "telephone")):
                nom = f'{cle}-{etat["cle"]}-{suffixe}.svg'
                (dossier / nom).write_text(rendre(ecran, largeur, etat), encoding="utf-8")
                produits.append(nom)
    return produits


if __name__ == "__main__":
    import sys

    sys.dont_write_bytecode = True
    from ecrans import ECRANS

    for nom in produire(ECRANS, Path(__file__).parent / "svg"):
        print(nom)
