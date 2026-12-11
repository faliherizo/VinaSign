package ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.web;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * Corps d'erreur des routes internes : {@code erreur}, message lisible sans donnée interne, et {@code code}, stable, que
 * la plateforme traduit en type de problème. Les codes sont le contrat de l'API interne, pas une liste métier : la
 * plateforme en tire ses propres libellés.
 */
public final class ReponseErreur {

    /** 400 : paramètre absent, mal formé ou hors bornes. */
    public static final String PARAMETRES_INVALIDES = "parametres-invalides";
    /** 404 : opération, certificat ou type de référentiel inconnu. */
    public static final String INTROUVABLE = "introuvable";
    /** 403 : la personne n'a pas le rôle exigé. */
    public static final String HABILITATION_INSUFFISANTE = "habilitation-insuffisante";
    /** 403 : la personne qui décide est celle qui a proposé. */
    public static final String MEME_PERSONNE = "meme-personne";
    /** 409 : déjà décidée, ou statut du certificat changé entre-temps. */
    public static final String DEJA_DECIDEE = "deja-decidee";
    /** 409 : autre conflit d'état, à réessayer (journal momentanément saturé). */
    public static final String CONFLIT = "conflit";
    /** 422 : révocation impossible (motif, date de compromission, statut actuel). */
    public static final String REVOCATION_REFUSEE = "revocation-refusee";
    /** 422 : autre refus d'une règle du double contrôle (nature inconnue, délai échu). */
    public static final String CONTROLE_REFUSE = "controle-refuse";

    private ReponseErreur() {
    }

    public static ResponseEntity<Map<String, String>> de(HttpStatus statut, String code, String message) {
        return ResponseEntity.status(statut).body(Map.of("erreur", message, "code", code));
    }
}
