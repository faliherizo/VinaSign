"""Écrit un PDF minimal d'une page (table des références calculée), à signer par pyHanko pendant le spike."""
import sys

objets = [
    b"<< /Type /Catalog /Pages 2 0 R >>",
    b"<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
    b"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >>",
    None,
    b"<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",
]
texte = b"BT /F1 18 Tf 72 760 Td (Spike VS-150 : document d'essai) Tj ET"
objets[3] = b"<< /Length %d >>\nstream\n" % len(texte) + texte + b"\nendstream"

contenu = bytearray(b"%PDF-1.7\n%\xe2\xe3\xcf\xd3\n")
positions = []
for numero, corps in enumerate(objets, start=1):
    positions.append(len(contenu))
    contenu += b"%d 0 obj\n" % numero + corps + b"\nendobj\n"
debut_table = len(contenu)
contenu += b"xref\n0 %d\n0000000000 65535 f \n" % (len(objets) + 1)
for position in positions:
    contenu += b"%010d 00000 n \n" % position
contenu += b"trailer\n<< /Size %d /Root 1 0 R >>\nstartxref\n%d\n%%%%EOF\n" % (len(objets) + 1, debut_table)
open(sys.argv[1], "wb").write(contenu)
