package ca.vinaitsolution.vinasign.commun.application.port;

import java.util.List;

/**
 * Ancres de la liste de confiance VinaSign (VS-190), en DER : la vérification d'une signature ne fait confiance qu'à
 * elles, jamais au magasin de certificats de la JVM.
 */
public interface AncresDeConfiance {

    List<byte[]> courantes();
}
