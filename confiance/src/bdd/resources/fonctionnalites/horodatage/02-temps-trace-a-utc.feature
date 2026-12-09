# language: fr
@confiance @VS-161
Fonctionnalité: Temps de VinaSign Time traçable à UTC
  chrony synchronise l'horloge sur des sources authentifiées par NTS. La TSA n'émet que si au moins trois de ces sources
  sont retenues et que la borne d'erreur à UTC reste dans la tolérance de la politique. Chaque relevé est conservé pour
  l'audit ; le passage hors tolérance est consigné au journal des opérations.

  Scénario: Synchronisée sur trois sources NTS, la TSA émet et le relevé est conservé
    Étant donné chrony synchronisé sur 3 sources NTS avec une borne d'erreur de 2 ms
    Quand l'horloge de la TSA est relevée
    Et la TSA traite une demande SHA-256 conforme
    Alors le jeton est accordé sous la politique de VinaSign Time
    Et le dernier relevé conservé compte 3 sources NTS

  Scénario: Avec deux sources NTS seulement, l'écart est inconnu : refus et alerte
    Étant donné chrony synchronisé sur 2 sources NTS avec une borne d'erreur de 2 ms
    Quand l'horloge de la TSA est relevée
    Et la TSA traite une demande SHA-256 conforme
    Alors la TSA refuse avec le code "timeNotAvailable"
    Et l'alerte d'horloge est consignée au journal avec l'écart "inconnu"

  Scénario: Une borne d'erreur au-delà de la tolérance suspend l'émission
    Étant donné chrony synchronisé sur 3 sources NTS avec une borne d'erreur de 150 ms
    Quand l'horloge de la TSA est relevée
    Et la TSA traite une demande SHA-256 conforme
    Alors la TSA refuse avec le code "timeNotAvailable"
    Et l'alerte d'horloge est consignée au journal avec l'écart "PT0.150002S"

  Scénario: chronyc ne répond plus : le dernier relevé expire et la TSA cesse d'émettre
    Étant donné chrony synchronisé sur 3 sources NTS avec une borne d'erreur de 2 ms
    Et l'horloge de la TSA est relevée
    Quand chronyc ne répond plus pendant plus d'une minute
    Et la TSA traite une demande SHA-256 conforme
    Alors la TSA refuse avec le code "timeNotAvailable"
