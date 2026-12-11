package ca.vinaitsolution.vinasign.servicesconfiance.journal.infrastructure.bc;

import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.HorodatageJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Empreinte;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.JetonHorodatage;
import java.io.IOException;
import java.math.BigInteger;
import java.security.cert.CertificateEncodingException;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import org.bouncycastle.asn1.nist.NISTObjectIdentifiers;
import org.bouncycastle.tsp.TSPException;
import org.bouncycastle.tsp.TimeStampRequest;
import org.bouncycastle.tsp.TimeStampRequestGenerator;
import org.bouncycastle.tsp.TimeStampResponse;
import org.bouncycastle.tsp.TimeStampToken;

/**
 * Jeton VinaSign Time pour le journal, demandé dans le processus par le protocole RFC 3161 lui-même : la demande passe
 * par la politique de la TSA (horloge, condensés) et la rotation des unités, comme celle d'un client externe. Le
 * {@code messageImprint} est l'empreinte SHA-256 donnée (ses 32 octets) ; le jeton porte les certificats de l'unité.
 */
public class HorodatageParVinaSignTime implements HorodatageJournal {

    private final UnaryOperator<byte[]> tsa;
    private final Supplier<BigInteger> nonces;
    private final List<byte[]> certificats;

    /**
     * @param tsa         réponse RFC 3161 à une demande DER
     * @param nonces      nonce aléatoire de chaque demande
     * @param certificats unités d'horodatage et leurs AC, sans doublon
     * @throws CertificateEncodingException au démarrage, si un certificat configuré ne se code pas
     */
    public HorodatageParVinaSignTime(UnaryOperator<byte[]> tsa, Supplier<BigInteger> nonces, List<X509Certificate> certificats)
            throws CertificateEncodingException {
        this.tsa = tsa;
        this.nonces = nonces;
        List<byte[]> codes = new ArrayList<>();
        for (X509Certificate certificat : certificats) {
            codes.add(certificat.getEncoded());
        }
        this.certificats = List.copyOf(codes);
    }

    @Override
    public JetonHorodatage horodater(Empreinte empreinte) {
        TimeStampRequestGenerator demandes = new TimeStampRequestGenerator();
        demandes.setCertReq(true);
        TimeStampRequest demande = demandes.generate(NISTObjectIdentifiers.id_sha256, HexFormat.of().parseHex(empreinte.hex()),
                nonces.get());
        try {
            TimeStampResponse reponse = new TimeStampResponse(tsa.apply(demande.getEncoded()));
            TimeStampToken jeton = reponse.getTimeStampToken();
            if (jeton == null) {
                throw new HorodatageIndisponible("demande refusée (statut " + reponse.getStatus() + ")", null);
            }
            reponse.validate(demande);
            return new JetonHorodatage(jeton.getEncoded(), jeton.getTimeStampInfo().getGenTime().toInstant());
        } catch (TSPException | IOException e) {
            throw new HorodatageIndisponible("réponse inexploitable", e);
        }
    }

    @Override
    public List<byte[]> certificats() {
        return certificats.stream().map(byte[]::clone).toList();
    }
}
