package ca.vinaitsolution.vinasign.enveloppe.infrastructure.stockage;

import ca.vinaitsolution.vinasign.commun.application.port.ChiffrementObjets;
import ca.vinaitsolution.vinasign.enveloppe.application.port.StockageDocuments;

/**
 * Décorateur du stockage (VS-133, VS-ADR-014) : l'objet est chiffré sous la clé de données de l'organisation avant
 * l'écriture, et déchiffré à la lecture. Les empreintes du journal et des versions restent celles du clair : la preuve
 * ne dépend pas de la clé.
 */
public class StockageChiffre implements StockageDocuments {

    private final StockageDocuments brut;
    private final ChiffrementObjets chiffrement;

    public StockageChiffre(StockageDocuments brut, ChiffrementObjets chiffrement) {
        this.brut = brut;
        this.chiffrement = chiffrement;
    }

    @Override
    public void ecrire(String cle, byte[] contenu) {
        brut.ecrire(cle, chiffrement.chiffrer(cle, contenu));
    }

    @Override
    public byte[] lire(String cle) {
        return chiffrement.dechiffrer(cle, brut.lire(cle));
    }
}
