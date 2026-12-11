package ca.vinaitsolution.vinasign.commun.application.port;

/**
 * Version courante de la liste de confiance VinaSign (VS-190), citée par le rapport de vérification (VS-191) : le lecteur
 * sait contre quel état de la liste le document a été vérifié. Séparé de {@link AncresDeConfiance} : qui vérifie une
 * signature n'a besoin que des ancres.
 */
public interface VersionListeDeConfiance {

    long version();
}
