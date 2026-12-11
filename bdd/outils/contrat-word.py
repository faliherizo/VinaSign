#!/usr/bin/env python3
"""Version Word du contrat de la démonstration (donnees/fichiers/contrat-services.docx), même texte que
contrat-services.html : la vidéo montre la conversion Word -> PDF/A au dépôt (VS-035). Deux pages, saut de page avant
l'article 5, lignes de signature sous un tableau sans bordure.

    python3 outils/contrat-word.py      (python-docx)
"""
from pathlib import Path

from docx import Document
from docx.enum.text import WD_ALIGN_PARAGRAPH, WD_BREAK
from docx.shared import Mm, Pt, RGBColor

BLEU = RGBColor(0x0B, 0x3D, 0x6B)
SORTIE = Path(__file__).resolve().parent.parent / 'donnees/fichiers/contrat-services.docx'


def titre(doc, texte, taille=11.5):
    p = doc.add_paragraph()
    r = p.add_run(texte)
    r.bold, r.font.size, r.font.color.rgb = True, Pt(taille), BLEU
    p.paragraph_format.space_before = Pt(10)
    return p


def paragraphe(doc, *morceaux):
    p = doc.add_paragraph()
    for texte, gras in morceaux:
        p.add_run(texte).bold = gras
    return p


def main():
    doc = Document()
    section = doc.sections[0]
    section.page_width, section.page_height = Mm(215.9), Mm(279.4)
    section.top_margin = section.bottom_margin = Mm(22)
    section.left_margin = section.right_margin = Mm(20)
    style = doc.styles['Normal']
    style.font.name, style.font.size = 'Arial', Pt(10.5)

    titre(doc, 'Contrat de services professionnels', 17).paragraph_format.space_before = Pt(0)
    doc.add_paragraph('Accompagnement à la transformation numérique')
    ref = doc.add_paragraph('N° CS-2026-0142 — Version 1 — 25 novembre 2026')
    ref.alignment = WD_ALIGN_PARAGRAPH.RIGHT
    paragraphe(doc, ('Entre', True), (' la ', False), ('Municipalité de Rivière-Claire', True),
               (' (le « Client »), 120, rue Principale, Rivière-Claire (Québec), représentée par Léa Fortin, '
                "directrice de l'approvisionnement,", False))
    paragraphe(doc, ('et Studio Numérique Boréal inc.', True),
               (' (le « Prestataire »), 455, boulevard des Érables, Québec (Québec), NEQ 1170000000, représentée par '
                'Jean Tremblay, président.', False))
    titre(doc, '1. Objet')
    doc.add_paragraph("Le Prestataire accompagne le Client dans la refonte de ses services en ligne : analyse des besoins, "
                      "conception des parcours citoyens, développement et mise en service d'un portail accessible "
                      "conforme au Standard sur l'accessibilité du Web (SGQRI 008 3.0).")
    titre(doc, '2. Durée')
    doc.add_paragraph('Le contrat débute à sa signature par les deux parties et se termine le 31 décembre 2027.')
    titre(doc, '3. Prix et modalités de paiement')
    lignes = [('Livrable', 'Échéance', 'Montant'), ('Analyse des besoins et rapport', '15 février 2027', '18 500,00 $'),
              ('Conception des parcours et maquettes', '30 avril 2027', '24 000,00 $'),
              ('Développement et mise en service', '30 septembre 2027', '62 000,00 $'),
              ('Total avant taxes', '', '104 500,00 $')]
    tableau = doc.add_table(rows=len(lignes), cols=3)
    tableau.style = 'Table Grid'
    for i, ligne in enumerate(lignes):
        for j, texte in enumerate(ligne):
            cellule = tableau.cell(i, j)
            cellule.text = texte
            cellule.paragraphs[0].runs[0].bold = i in (0, len(lignes) - 1) if texte else False
            if j == 2:
                cellule.paragraphs[0].alignment = WD_ALIGN_PARAGRAPH.RIGHT
    doc.add_paragraph("Chaque paiement est exigible trente jours après l'acceptation écrite du livrable par le Client.")
    titre(doc, '4. Confidentialité et renseignements personnels')
    doc.add_paragraph("Le Prestataire traite les renseignements personnels auxquels il a accès conformément à la Loi sur "
                      "l'accès aux documents des organismes publics et sur la protection des renseignements personnels, "
                      "et ne les conserve qu'au Québec.")
    initiales = doc.add_paragraph('Initiales du Client : ________')
    initiales.alignment = WD_ALIGN_PARAGRAPH.RIGHT
    initiales.add_run().add_break(WD_BREAK.PAGE)

    titre(doc, '5. Propriété intellectuelle')
    doc.add_paragraph('Les livrables produits pour le Client lui appartiennent dès leur paiement. Le Prestataire conserve '
                      "ses outils et composants préexistants, dont il concède au Client une licence d'utilisation "
                      'perpétuelle et non exclusive.')
    titre(doc, '6. Résiliation')
    doc.add_paragraph('Chaque partie peut résilier le contrat sur préavis écrit de trente jours. Les travaux réalisés '
                      "jusqu'à la date de résiliation sont payés au prorata.")
    titre(doc, '7. Signature électronique')
    doc.add_paragraph('Les parties conviennent de signer le présent contrat électroniquement. La signature électronique a '
                      'la même valeur que la signature manuscrite (Loi concernant le cadre juridique des technologies de '
                      "l'information, art. 39).")
    for _ in range(4):
        doc.add_paragraph()
    signatures = doc.add_table(rows=2, cols=2)
    for j, legende in enumerate(["Pour le Client — Léa Fortin, directrice de l'approvisionnement",
                                 'Pour le Prestataire — Jean Tremblay, président']):
        signatures.cell(0, j).text = '_' * 34
        signatures.cell(1, j).text = legende
    doc.save(SORTIE)
    print(f'✓ {SORTIE}')


if __name__ == '__main__':
    main()
