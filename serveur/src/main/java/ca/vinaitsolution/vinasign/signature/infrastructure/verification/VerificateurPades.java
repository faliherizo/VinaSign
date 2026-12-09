package ca.vinaitsolution.vinasign.signature.infrastructure.verification;

import ca.vinaitsolution.vinasign.signature.application.dto.RapportVerification;
import ca.vinaitsolution.vinasign.signature.application.dto.RapportVerification.SignatureVerifiee;
import ca.vinaitsolution.vinasign.signature.application.port.Verificateur;
import ca.vinaitsolution.vinasign.signature.domain.validation.ConstatsSignature;
import ca.vinaitsolution.vinasign.signature.domain.validation.ProcessusValidation;
import ca.vinaitsolution.vinasign.signature.domain.validation.ResultatValidation;
import ca.vinaitsolution.vinasign.signature.domain.validation.SousIndication;
import java.io.IOException;
import java.security.cert.X509Certificate;
import java.util.Optional;
import java.util.stream.Stream;
import ca.vinaitsolution.vinasign.commun.application.port.AncresDeConfiance;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.PDSignature;
import org.bouncycastle.asn1.cms.Attribute;
import org.bouncycastle.asn1.pkcs.PKCSObjectIdentifiers;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cms.CMSException;
import org.bouncycastle.cms.CMSProcessableByteArray;
import org.bouncycastle.cms.CMSSignedData;
import org.bouncycastle.cms.SignerInformation;
import org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder;
import org.bouncycastle.tsp.TimeStampToken;
import org.bouncycastle.util.Selector;
import org.bouncycastle.util.Store;

/**
 * Vérification d'un PDF signé ou d'une empreinte (VS-036) : chaque signature CMS est vérifiée sur les octets qu'elle
 * couvre (plage d'octets), avec son certificat ; les jetons d'horodatage (signature ou document) sont lus et vérifiés.
 * Rien n'est conservé. Chaque certificat de signataire ou de TSA est rattaché à la liste de confiance VinaSign (VS-190) ;
 * chaque signature reçoit l'indication d'ETSI EN 319 102-1 (VS-192), établie avec les seules données de validation du
 * document, sans réseau.
 */
public class VerificateurPades implements Verificateur {

    private final CheminVersAncre chemins;
    private final Clock horloge;

    public VerificateurPades(AncresDeConfiance ancres, Clock horloge) {
        this.chemins = new CheminVersAncre(ancres);
        this.horloge = horloge;
    }

    /** Sur la liste de confiance : au moins une signature, et chacune valide et rattachée à la liste de confiance (VS-190). */
    static RapportVerification rapport(boolean integre, String niveau, List<SignatureVerifiee> signatures) {
        return new RapportVerification(integre, niveau, signatures, !signatures.isEmpty()
                && signatures.stream().allMatch(s -> s.valide() && s.ancreDeConfiance()));
    }

    @Override
    public RapportVerification pdf(byte[] pdf) {
        try (PDDocument doc = PDDocument.load(pdf)) {
            DonneesRevocation donnees = DonneesRevocation.de(doc);
            List<Lue> lues = new ArrayList<>();
            long finSignee = 0;
            boolean dss = doc.getDocumentCatalog().getCOSObject().containsKey(COSName.getPDFName("DSS"));
            for (PDSignature s : doc.getSignatureDictionaries()) {
                int[] plage = s.getByteRange();
                if (plage != null && plage.length == 4) {
                    finSignee = Math.max(finSignee, (long) plage[2] + plage[3]);
                }
                lues.add(lire(s, pdf));
            }
            List<SignatureVerifiee> signatures = new ArrayList<>();
            for (int i = 0; i < lues.size(); i++) {
                signatures.add(conclure(lues.get(i), preuveExistence(lues, i), donnees));
            }
            boolean integre = !signatures.isEmpty() && signatures.stream().allMatch(SignatureVerifiee::valide)
                    && revisionsUlterieuresSansEffetVisible(doc, pdf, finSignee);
            return rapport(integre, niveauPades(signatures, dss), signatures);
        } catch (IOException e) {
            throw new IllegalArgumentException("PDF illisible.", e);
        }
    }

    /**
     * Signature lue, avant toute décision.
     *
     * @param horodatage heure attestée : jeton de la signature, ou heure de l'horodatage de document lui-même
     * @param signataire certificat désigné par la signature ; absent si la structure est illisible
     */
    record Lue(String sujet, boolean empreinteConforme, boolean cryptoValide, Instant horodatage, boolean document,
               X509CertificateHolder signataire, Collection<X509CertificateHolder> joints) {

        static Lue illisible(boolean document) {
            return new Lue("", false, false, null, document, null, List.of());
        }

        boolean valide() {
            return empreinteConforme && cryptoValide;
        }
    }

    /**
     * Preuve d'existence (EN 319 102-1 § 5.6.2.4) : le jeton de la signature, ou tout horodatage de document valide qui la
     * suit dans le fichier, donc la couvre. On retient la plus ancienne.
     */
    static Optional<Instant> preuveExistence(List<Lue> lues, int rang) {
        Lue lue = lues.get(rang);
        Stream<Instant> propre = lue.document() || lue.horodatage() == null ? Stream.empty() : Stream.of(lue.horodatage());
        Stream<Instant> suivantes = lues.subList(rang + 1, lues.size()).stream().filter(l -> l.document() && l.valide()).map(Lue::horodatage);
        return Stream.concat(propre, suivantes).min(Instant::compareTo);
    }

    private SignatureVerifiee conclure(Lue l, Optional<Instant> preuve, DonneesRevocation donnees) {
        ResultatValidation resultat = l.signataire() == null ? ResultatValidation.echec(SousIndication.FORMAT_FAILURE)
                : ProcessusValidation.valider(constats(l, preuve, donnees), horloge.instant());
        Instant attestee = l.horodatage();
        boolean ancre = l.signataire() != null && chemins.rattache(l.signataire(), l.joints(), attestee == null ? horloge.instant() : attestee);
        return new SignatureVerifiee(l.document() ? "Horodatage de document" : l.sujet(), l.valide(), attestee, l.document(), ancre,
                resultat.indication().code(), resultat.sousIndication().map(SousIndication::code).orElse(null));
    }

    /** Le chemin est cherché à une date comprise dans la validité du certificat : la période relève de sa propre règle. */
    private ConstatsSignature constats(Lue l, Optional<Instant> preuve, DonneesRevocation donnees) {
        X509Certificate certificat = convertir(l.signataire());
        Instant debut = certificat.getNotBefore().toInstant();
        Instant fin = certificat.getNotAfter().toInstant();
        Instant reference = preuve.orElse(horloge.instant());
        Instant date = reference.isBefore(debut) ? debut : reference.isAfter(fin) ? fin : reference;
        List<X509CertificateHolder> joints = new ArrayList<>(l.joints());
        donnees.certificats().forEach(c -> joints.add(titulaire(c)));
        List<X509Certificate> connus = joints.stream().map(VerificateurPades::convertir).toList();
        return new ConstatsSignature(true, l.empreinteConforme(), l.cryptoValide(), chemins.rattache(l.signataire(), joints, date),
                new ConstatsSignature.Validite(debut, fin), donnees.statut(certificat, connus), preuve);
    }

    private static X509Certificate convertir(X509CertificateHolder h) {
        return essayer(() -> new org.bouncycastle.cert.jcajce.JcaX509CertificateConverter().getCertificate(h), null);
    }

    private static X509CertificateHolder titulaire(X509Certificate c) {
        return essayer(() -> new org.bouncycastle.cert.jcajce.JcaX509CertificateHolder(c), null);
    }

    /**
     * PAdES ajoute légitimement, après la signature, des révisions sans effet visible (données de validation, horodatage
     * de document). Toute révision qui change les pages, leur contenu ou leurs annotations est une modification.
     */
    static boolean revisionsUlterieuresSansEffetVisible(PDDocument complet, byte[] pdf, long finSignee) throws IOException {
        if (finSignee >= pdf.length) {
            return true;
        }
        if (finSignee <= 0) {
            return false;
        }
        try (PDDocument signe = PDDocument.load(java.util.Arrays.copyOf(pdf, (int) finSignee))) {
            if (signe.getNumberOfPages() != complet.getNumberOfPages()) {
                return false;
            }
            for (int i = 0; i < signe.getNumberOfPages(); i++) {
                var avant = signe.getPage(i);
                var apres = complet.getPage(i);
                if (!java.util.Arrays.equals(contenu(avant), contenu(apres)) || avant.getAnnotations().size() != apres.getAnnotations().size()) {
                    return false;
                }
            }
            return true;
        }
    }

    private static byte[] contenu(org.apache.pdfbox.pdmodel.PDPage page) throws IOException {
        try (var flux = page.getContents()) {
            return flux == null ? new byte[0] : flux.readAllBytes();
        }
    }

    @Override
    public RapportVerification empreinte(byte[] sha256, byte[] cms) {
        try {
            CMSSignedData signe = new CMSSignedData(cms);
            SignerInformation si = signe.getSignerInfos().getSigners().iterator().next();
            byte[] porte = org.bouncycastle.asn1.ASN1OctetString.getInstance(si.getSignedAttributes()
                    .get(org.bouncycastle.asn1.cms.CMSAttributes.messageDigest).getAttrValues().getObjectAt(0)).getOctets();
            boolean valide = java.security.MessageDigest.isEqual(porte, sha256) && signatureSurEmpreinteValide(cms, si.getSID(), sha256);
            Instant horodatage = jetonSignature(si);
            boolean ancre = rattache(signe.getCertificates(), si.getSID(), horodatage);
            ResultatValidation resultat = ProcessusValidation.valider(new ConstatsSignature(true, java.security.MessageDigest.isEqual(porte, sha256),
                    valide, ancre, validite(signe, si), ConstatsSignature.Statut.inconnu(), Optional.ofNullable(horodatage)), horloge.instant());
            SignatureVerifiee v = new SignatureVerifiee(sujet(signe, si), valide, horodatage, false, ancre,
                    resultat.indication().code(), resultat.sousIndication().map(SousIndication::code).orElse(null));
            return rapport(valide, horodatage == null ? "CAdES-B-B" : "CAdES-B-T", List.of(v));
        } catch (CMSException | RuntimeException e) {
            return rapport(false, "", List.of());
        }
    }

    /** Période de validité du certificat désigné par la signature CMS. */
    private static ConstatsSignature.Validite validite(CMSSignedData signe, SignerInformation si) {
        @SuppressWarnings("unchecked") // SignerId choisit des certificats dans un magasin non paramétré.
        X509CertificateHolder c = (X509CertificateHolder) signe.getCertificates().getMatches(si.getSID()).iterator().next();
        return new ConstatsSignature.Validite(c.getNotBefore().toInstant(), c.getNotAfter().toInstant());
    }

    /** Certificat désigné par la signature, rattaché à la liste à l'heure attestée (sinon maintenant). */
    @SuppressWarnings("unchecked") // SignerId implémente Selector sans paramètre de type ; il choisit des certificats.
    private boolean rattache(Store<X509CertificateHolder> certificats, org.bouncycastle.cms.SignerId sid, Instant attestee) {
        Collection<X509CertificateHolder> tous = certificats.getMatches(null);
        Selector<X509CertificateHolder> designe = sid;
        return certificats.getMatches(designe).stream().findFirst()
                .map(c -> chemins.rattache(c, tous, attestee == null ? horloge.instant() : attestee)).orElse(false);
    }

    @SuppressWarnings("unchecked") // Le magasin de Bouncy Castle n'est pas paramétré ; il ne contient que des certificats.
    private static Lue lire(PDSignature s, byte[] pdf) throws IOException {
        byte[] couvert = s.getSignedContent(pdf);
        byte[] contenu = ca.vinaitsolution.vinasign.signature.infrastructure.pades.ContenuSignature.sansBourrage(s.getContents(pdf));
        boolean document = "ETSI.RFC3161".equals(s.getSubFilter());
        try {
            if (document) {
                TimeStampToken jeton = new TimeStampToken(new CMSSignedData(contenu));
                boolean empreinte = java.security.MessageDigest.isEqual(jeton.getTimeStampInfo().getMessageImprintDigest(),
                        java.security.MessageDigest.getInstance("SHA-256").digest(couvert));
                Collection<X509CertificateHolder> joints = jeton.getCertificates().getMatches(null);
                return new Lue("", empreinte, jetonValide(jeton), jeton.getTimeStampInfo().getGenTime().toInstant(), true,
                        (X509CertificateHolder) jeton.getCertificates().getMatches(jeton.getSID()).iterator().next(), joints);
            }
            CMSSignedData signe = new CMSSignedData(new CMSProcessableByteArray(couvert), contenu);
            SignerInformation si = signe.getSignerInfos().getSigners().iterator().next();
            Collection<X509CertificateHolder> joints = signe.getCertificates().getMatches(null);
            return new Lue(sujet(signe, si), empreinteConforme(si, couvert), signatureValide(signe, si), jetonSignature(si), false,
                    (X509CertificateHolder) signe.getCertificates().getMatches(si.getSID()).iterator().next(), joints);
        } catch (Exception e) {
            return Lue.illisible(document);
        }
    }

    /** Attribut messageDigest comparé à l'empreinte du contenu couvert, par l'algorithme déclaré (EN 319 102-1 § 5.2.7). */
    private static boolean empreinteConforme(SignerInformation si, byte[] couvert) {
        return essayer(() -> {
            byte[] porte = org.bouncycastle.asn1.ASN1OctetString.getInstance(si.getSignedAttributes()
                    .get(org.bouncycastle.asn1.cms.CMSAttributes.messageDigest).getAttrValues().getObjectAt(0)).getOctets();
            var calcul = new org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder().build().get(si.getDigestAlgorithmID());
            calcul.getOutputStream().write(couvert);
            return java.security.MessageDigest.isEqual(porte, calcul.getDigest());
        }, false);
    }

    /**
     * Vérifie, sans le document, la signature d'un CMS dont seule l'empreinte du contenu est connue : le calculateur
     * d'empreinte rend l'empreinte fournie ; la signature des attributs signés est vérifiée normalement.
     */
    private static boolean signatureSurEmpreinteValide(byte[] cms, org.bouncycastle.cms.SignerId sid, byte[] sha256) {
        try {
            CMSSignedData signe = new CMSSignedData(new org.bouncycastle.cms.CMSAbsentContent(), cms);
            SignerInformation si = signe.getSignerInfos().get(sid);
            X509CertificateHolder cert = (X509CertificateHolder) signe.getCertificates().getMatches(sid).iterator().next();
            org.bouncycastle.operator.DigestCalculatorProvider connue = new ca.vinaitsolution.vinasign.signature.infrastructure.pades.EmpreinteFournie(sha256);
            return si.verify(new org.bouncycastle.cms.SignerInformationVerifier(new org.bouncycastle.cms.DefaultCMSSignatureAlgorithmNameGenerator(),
                    new org.bouncycastle.operator.DefaultSignatureAlgorithmIdentifierFinder(),
                    new org.bouncycastle.operator.jcajce.JcaContentVerifierProviderBuilder().build(cert), connue));
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean signatureValide(CMSSignedData signe, SignerInformation si) {
        try {
            X509CertificateHolder cert = (X509CertificateHolder) signe.getCertificates().getMatches(si.getSID()).iterator().next();
            return si.verify(new JcaSimpleSignerInfoVerifierBuilder().build(cert));
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean jetonValide(TimeStampToken jeton) {
        return essayer(() -> {
            X509CertificateHolder cert = (X509CertificateHolder) jeton.getCertificates().getMatches(jeton.getSID()).iterator().next();
            jeton.validate(new JcaSimpleSignerInfoVerifierBuilder().build(cert));
            return true;
        }, false);
    }

    /** Vérification qui échoue (structure illisible, certificat absent, signature fausse) : la valeur de repli, jamais une exception. */
    @FunctionalInterface
    interface Verification<T> {
        T executer() throws Exception;
    }

    static <T> T essayer(Verification<T> v, T repli) {
        try {
            return v.executer();
        } catch (Exception e) {
            return repli;
        }
    }

    private static String sujet(CMSSignedData signe, SignerInformation si) {
        java.util.Collection<?> certificats = signe.getCertificates().getMatches(si.getSID());
        return certificats.stream().findFirst().map(c -> ((X509CertificateHolder) c).getSubject().toString()).orElse("");
    }

    /** Heure du jeton d'horodatage de la signature (attribut non signé), s'il est présent et valide. */
    private static Instant jetonSignature(SignerInformation si) {
        Attribute a = si.getUnsignedAttributes() == null ? null : si.getUnsignedAttributes().get(PKCSObjectIdentifiers.id_aa_signatureTimeStampToken);
        if (a == null) {
            return null;
        }
        return essayer(() -> {
            TimeStampToken jeton = new TimeStampToken(new CMSSignedData(a.getAttrValues().getObjectAt(0).toASN1Primitive().getEncoded()));
            return jetonValide(jeton) ? jeton.getTimeStampInfo().getGenTime().toInstant() : null;
        }, null);
    }

    private static String niveauPades(List<SignatureVerifiee> signatures, boolean dss) {
        if (signatures.isEmpty()) {
            return "";
        }
        if (dss && signatures.stream().anyMatch(SignatureVerifiee::horodatageDeDocument)) {
            return "PAdES-B-LTA";
        }
        return signatures.stream().anyMatch(s -> !s.horodatageDeDocument() && s.horodatage() != null) ? "PAdES-B-T" : "PAdES-B-B";
    }
}
