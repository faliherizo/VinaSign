# language: fr
@confiance @controle @autorite
Fonctionnalité: Double contrôle des opérations sensibles et révocation des certificats
  Une opération sensible est proposée par une personne qui en a le rôle ; si sa nature l'exige, elle n'est exécutée
  qu'après l'approbation d'une seconde personne, distincte, du même rôle. La révocation est définitive et exige deux
  officiers de sécurité ; la suspension d'urgence vaut dès sa proposition par un seul, et sa levée en exige deux.
  Chaque changement de statut vaut aussitôt en OCSP (le registre) et paraît dans une CRL d'urgence.
  Cas d'usage : ControlerOperation, RevoquerCertificat, PublierCrl.

  Contexte:
    Étant donné les officiers de sécurité "officier-ana" et "officier-bob", et l'auditeur "audit-eve"
    Et un certificat de cachet émis par l'AC "signatures"

  @VS-156 @VS-174
  Scénario: Une révocation n'est inscrite qu'après l'approbation d'un second officier
    Quand "officier-ana" propose la révocation de ce certificat pour le motif "compromission-cle"
    Alors l'opération est à l'étape "proposee"
    Et le registre donne ce certificat en vigueur
    Quand "officier-ana" approuve l'opération
    Alors la décision sur l'opération est refusée avec le statut 403
    Quand "audit-eve" approuve l'opération
    Alors la décision sur l'opération est refusée avec le statut 403
    Et le registre donne ce certificat en vigueur
    Quand "officier-bob" approuve l'opération
    Alors l'opération est à l'étape "approuvee"
    Et le registre donne ce certificat révoqué avec le code CRL 1
    Et la CRL courante de l'AC "signatures" liste ce certificat

  @VS-174
  Scénario: La suspension d'urgence vaut aussitôt ; sa levée exige deux officiers
    Quand "officier-ana" suspend d'urgence ce certificat
    Alors l'opération est à l'étape "approuvee"
    Et le registre donne ce certificat révoqué avec le code CRL 6
    Et la CRL courante de l'AC "signatures" liste ce certificat
    Quand "officier-ana" propose la levée de la suspension de ce certificat
    Alors le registre donne ce certificat révoqué avec le code CRL 6
    Quand "officier-bob" approuve l'opération
    Alors le registre donne ce certificat en vigueur
    Et la CRL courante de l'AC "signatures" ne liste plus ce certificat

  @VS-156
  Scénario: Une proposition rejetée n'a aucun effet
    Quand "officier-ana" propose la révocation de ce certificat pour le motif "remplace"
    Et "officier-bob" rejette l'opération
    Alors l'opération est à l'étape "rejetee"
    Et le registre donne ce certificat en vigueur
