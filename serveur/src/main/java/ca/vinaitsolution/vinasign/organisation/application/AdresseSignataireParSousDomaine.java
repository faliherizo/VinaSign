package ca.vinaitsolution.vinasign.organisation.application;

import ca.vinaitsolution.vinasign.commun.application.port.AdressesSignataire;
import ca.vinaitsolution.vinasign.organisation.application.port.Marques;
import ca.vinaitsolution.vinasign.organisation.domain.Marque;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Adresse du signataire selon la marque de l'organisation (VS-123). Le modèle d'adresse des sous-domaines (par exemple
 * {@code https://{sous-domaine}.signer.exemple.ca}) est une configuration de la plateforme : vide, chaque organisation
 * reçoit l'adresse commune, ce qui reste le cas tant que le DNS générique et son certificat ne sont pas en place.
 */
public final class AdresseSignataireParSousDomaine implements AdressesSignataire {

    static final String REPERE = "{sous-domaine}";
    private static final Pattern MODELE = Pattern.compile("https?://\\{sous-domaine}\\.[a-z0-9.-]+(:[0-9]{1,5})?");

    private final Marques marques;
    private final String commune;
    private final String modele;

    /**
     * @param commune adresse commune de l'interface du signataire
     * @param modele  adresse des sous-domaines, avec le repère {@value #REPERE} en tête de l'hôte ; vide si la plateforme n'en sert pas
     */
    public AdresseSignataireParSousDomaine(Marques marques, String commune, String modele) {
        this.marques = marques;
        this.commune = sansBarreFinale(commune);
        this.modele = modele == null ? "" : sansBarreFinale(modele.strip());
        if (!this.modele.isEmpty() && !MODELE.matcher(this.modele).matches()) {
            throw new IllegalArgumentException("Modèle d'adresse du signataire invalide : " + REPERE + " doit ouvrir l'hôte, sans chemin.");
        }
    }

    @Override
    public String de(UUID organisation) {
        return sousDomaine(organisation).map(s -> modele.replace(REPERE, s)).orElse(commune);
    }

    @Override
    public Set<String> origines(UUID organisation) {
        Set<String> origines = new LinkedHashSet<>();
        origines.add(commune);
        origines.add(de(organisation));
        return Set.copyOf(origines);
    }

    private Optional<String> sousDomaine(UUID organisation) {
        if (modele.isEmpty()) {
            return Optional.empty();
        }
        return marques.de(organisation).map(Marque::sousDomaine);
    }

    private static String sansBarreFinale(String adresse) {
        return adresse.replaceAll("/+$", "");
    }
}
