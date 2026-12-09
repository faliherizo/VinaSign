# language: fr
@VINASIGN
Fonctionnalité: Socle — VinaSign Verify, vérification publique d'un document (VS-191)
  Tout destinataire vérifie un PDF signé sans compte. Le verdict en langage clair vient d'abord, le rapport technique
  est replié ; le document est vérifié en mémoire et n'est jamais conservé.

  @VS-191
  Scénario: Le dépôt d'un document est accessible à toutes les largeurs
    Quand j'ouvre l'écran "Portail — vérification publique"
    Alors je vois "Choisir un fichier PDF"
    Et l'écran est accessible à 390, 768, 1280 et 1680 px de large

  @VS-191
  Scénario: Un PDF sans signature reçoit un verdict clair, et le résultat reste accessible
    Quand j'ouvre l'écran "Portail — vérification publique"
    Et je joins un document PDF dans le champ "Choisir un fichier PDF"
    Alors je vois "Ce document ne contient aucune signature électronique."
    Et je vois "Rapport technique"
    Et l'écran est accessible à 390, 768, 1280 et 1680 px de large
