package ca.vinaitsolution.vinasign.chiffrement.application;

import ca.vinaitsolution.vinasign.chiffrement.application.port.CoffreDeCles;
import ca.vinaitsolution.vinasign.chiffrement.domain.CleOrganisationInaccessible;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Coffres configurés, par code : un nouveau coffre s'ajoute par un adaptateur, sans toucher au métier (VS-133). */
public class CoffresDeCles {

    private final Map<String, CoffreDeCles> parCode;

    public CoffresDeCles(List<CoffreDeCles> coffres) {
        this.parCode = coffres.stream().collect(Collectors.toUnmodifiableMap(CoffreDeCles::code, Function.identity()));
    }

    public CoffreDeCles coffre(String code) {
        CoffreDeCles c = parCode.get(code);
        if (c == null) {
            throw new CleOrganisationInaccessible("Coffre de clés non disponible sur cette plateforme : " + code + ".");
        }
        return c;
    }
}
