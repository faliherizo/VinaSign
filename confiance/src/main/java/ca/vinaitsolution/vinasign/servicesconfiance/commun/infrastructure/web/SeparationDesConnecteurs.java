package ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Sur le connecteur public, seule une méthode annotée {@link RoutePublique} répond ; toute autre requête reçoit 404,
 * sans révéler qu'une route interne existe à cette adresse.
 */
@Component
public class SeparationDesConnecteurs implements HandlerInterceptor, WebMvcConfigurer {

    private final ConnecteurPublic connecteurPublic;

    public SeparationDesConnecteurs(ConnecteurPublic connecteurPublic) {
        this.connecteurPublic = connecteurPublic;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registre) {
        registre.addInterceptor(this).excludePathPatterns("/error");
    }

    @Override
    public boolean preHandle(HttpServletRequest requete, HttpServletResponse reponse, Object traitement) throws Exception {
        if (!connecteurPublic.recoit(requete) || estPublique(traitement)) {
            return true;
        }
        reponse.sendError(HttpStatus.NOT_FOUND.value());
        return false;
    }

    private static boolean estPublique(Object traitement) {
        return traitement instanceof HandlerMethod methode && methode.hasMethodAnnotation(RoutePublique.class);
    }
}
