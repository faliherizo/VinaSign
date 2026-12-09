package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import ca.vinaitsolution.vinasign.servicesconfiance.ServiceEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.NumerosDeSerieAleatoires;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.web.ConnecteurPublic;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.Horodater;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.ProtocoleHorodatage;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.SourceDeTemps;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.PolitiqueHorodatage;
import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.bouncycastle.asn1.cmp.PKIStatus;
import org.bouncycastle.asn1.nist.NISTObjectIdentifiers;
import org.bouncycastle.tsp.TimeStampRequest;
import org.bouncycastle.tsp.TimeStampRequestGenerator;
import org.bouncycastle.tsp.TimeStampResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * VS-164 — deux sites émettent en même temps, sans se coordonner : le site A est le service sur son connecteur public, le
 * site B une seconde instance de la TSA, avec son propre générateur aléatoire. Aucun numéro de série n'est émis deux fois.
 * Le numéro est tiré au hasard sur 127 bits (spike VS-150) : c'est ce qui dispense d'une séquence partagée entre sites.
 */
class DeuxSitesTsaIntegreTest extends ServiceEssai {

    private static final int FILS_PAR_SITE = 8;
    private static final int JETONS_PAR_FIL = 60;

    @Autowired
    ConnecteurPublic connecteurPublic;

    @Autowired
    PolitiqueHorodatage politique;

    @Autowired
    SourceDeTemps temps;

    @Autowired
    ProtocoleHorodatage protocole;

    private static byte[] demande() {
        byte[] empreinte = new byte[32];
        new SecureRandom().nextBytes(empreinte);
        TimeStampRequestGenerator generateur = new TimeStampRequestGenerator();
        generateur.setCertReq(false);
        return encoder(generateur.generate(NISTObjectIdentifiers.id_sha256, empreinte));
    }

    private static byte[] encoder(TimeStampRequest requete) {
        try {
            return requete.getEncoded();
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static BigInteger numero(byte[] reponse) throws Exception {
        TimeStampResponse jeton = new TimeStampResponse(reponse);
        assertThat(jeton.getStatus()).isEqualTo(PKIStatus.GRANTED);
        return jeton.getTimeStampToken().getTimeStampInfo().getSerialNumber();
    }

    private Callable<List<BigInteger>> siteA(HttpClient client) {
        URI tsa = URI.create("http://localhost:" + connecteurPublic.port() + "/tsa");
        return () -> {
            List<BigInteger> numeros = new ArrayList<>();
            for (int i = 0; i < JETONS_PAR_FIL; i++) {
                HttpResponse<byte[]> r = client.send(HttpRequest.newBuilder(tsa).header("Content-Type", "application/timestamp-query")
                        .POST(HttpRequest.BodyPublishers.ofByteArray(demande())).build(), HttpResponse.BodyHandlers.ofByteArray());
                assertThat(r.statusCode()).isEqualTo(200);
                numeros.add(numero(r.body()));
            }
            return numeros;
        };
    }

    private static Callable<List<BigInteger>> siteB(Horodater instance) {
        return () -> {
            List<BigInteger> numeros = new ArrayList<>();
            for (int i = 0; i < JETONS_PAR_FIL; i++) {
                numeros.add(numero(instance.repondre(demande())));
            }
            return numeros;
        };
    }

    @Test
    void deux_sites_qui_emettent_en_meme_temps_ne_donnent_jamais_deux_fois_le_meme_numero() throws Exception {
        Horodater siteB = new Horodater(politique, temps, protocole, new NumerosDeSerieAleatoires(new SecureRandom()));
        HttpClient client = HttpClient.newHttpClient();
        List<Callable<List<BigInteger>>> taches = new ArrayList<>();
        for (int i = 0; i < FILS_PAR_SITE; i++) {
            taches.add(siteA(client));
            taches.add(siteB(siteB));
        }
        ExecutorService fils = Executors.newFixedThreadPool(2 * FILS_PAR_SITE);
        List<BigInteger> numeros = new ArrayList<>();
        try {
            for (Future<List<BigInteger>> f : fils.invokeAll(taches)) {
                numeros.addAll(f.get());
            }
        } finally {
            fils.shutdownNow();
        }
        Set<BigInteger> distincts = new HashSet<>(numeros);
        assertThat(numeros).hasSize(2 * FILS_PAR_SITE * JETONS_PAR_FIL);
        assertThat(distincts).as("numéros de série uniques entre les deux sites").hasSameSizeAs(numeros);
        assertThat(distincts).allSatisfy(n -> assertThat(n.bitLength()).as("127 bits, longueur constante").isEqualTo(127));
    }
}
