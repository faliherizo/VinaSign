package ca.vinaitsolution.vinasign.servicesconfiance.journal.application;

import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.JournalOperations;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Entree;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Double d'essai des cas d'utilisation ; le stockage réel est éprouvé sur PostgreSQL (JournalIntegreTest). */
class JournalEnMemoire implements JournalOperations {

    final List<Entree> entrees = new ArrayList<>();
    int conflitsAProvoquer;
    final List<Long> lectures = new ArrayList<>();

    @Override
    public Optional<Entree> derniere() {
        return entrees.isEmpty() ? Optional.empty() : Optional.of(entrees.get(entrees.size() - 1));
    }

    @Override
    public void ajouter(Entree entree) {
        if (conflitsAProvoquer > 0) {
            conflitsAProvoquer--;
            throw new RangDejaPris(entree.rang(), null);
        }
        entrees.add(entree);
    }

    @Override
    public List<Entree> lire(long depuis, int limite) {
        lectures.add(depuis);
        return entrees.stream().filter(e -> e.rang() >= depuis).limit(limite).toList();
    }
}
