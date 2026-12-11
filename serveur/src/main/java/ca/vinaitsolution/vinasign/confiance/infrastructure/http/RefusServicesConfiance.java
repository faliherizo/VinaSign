package ca.vinaitsolution.vinasign.confiance.infrastructure.http;

import ca.vinaitsolution.vinasign.confiance.domain.OperationConfianceRefusee;
import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.http.HttpRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.util.StreamUtils;
import org.springframework.web.client.RestClient;

/**
 * Traduit un refus des services de confiance (4xx) d'après le code stable de son corps : jamais leur message, qui reste
 * interne. Un 401 ou un 403 sans code dit une erreur de raccordement (mTLS), pas un refus métier : il reste tel quel.
 */
final class RefusServicesConfiance implements RestClient.ResponseSpec.ErrorHandler {

    private static final Pattern CODE = Pattern.compile("\"code\"\\s*:\\s*\"([a-z-]{1,60})\"");
    private static final int CORPS_MAX = 4096;

    @Override
    public void handle(HttpRequest requete, ClientHttpResponse reponse) throws IOException {
        byte[] corps = StreamUtils.copyToByteArray(reponse.getBody());
        Matcher code = CODE.matcher(new String(corps, 0, Math.min(corps.length, CORPS_MAX), java.nio.charset.StandardCharsets.UTF_8));
        if (code.find()) {
            throw OperationConfianceRefusee.deCode(code.group(1));
        }
        if (reponse.getStatusCode().isSameCodeAs(HttpStatus.NOT_FOUND)) {
            throw OperationConfianceRefusee.introuvable();
        }
        throw new IllegalStateException("Services de confiance : réponse " + reponse.getStatusCode().value() + " sans code de refus.");
    }
}
