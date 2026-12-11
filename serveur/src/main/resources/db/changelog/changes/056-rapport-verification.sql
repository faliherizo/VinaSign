--liquibase formatted sql

--changeset vinasign:056-rapport-verification splitStatements:false
--comment: VS-191 — textes du rapport PDF de VinaSign Verify (référentiel, aucun texte dans le code). Les libellés des résultats de
--         chaque contrôle restent ceux des référentiels indication-validation et sous-indication-validation (VS-192).
INSERT INTO referentiel_type (code, libelles) VALUES ('texte-rapport-verification', '{"fr":"Texte du rapport de vérification","en":"Verification report text"}');
INSERT INTO referentiel_valeur (type_id, code, libelles, ordre, attributs)
SELECT t.id, v.code, v.libelles::jsonb, v.ordre, '{}'::jsonb FROM referentiel_type t JOIN (VALUES
  ('titre',                  '{"fr":"Rapport de vérification VinaSign Verify","en":"VinaSign Verify verification report"}', 1),
  ('resultat',               '{"fr":"Résultat","en":"Result"}', 2),
  ('verdict-valide',         '{"fr":"Les signatures sont valides et le document n''a pas été modifié depuis.","en":"The signatures are valid and the document has not been modified since."}', 3),
  ('verdict-hors-liste',     '{"fr":"Le document est intact, mais une signature ne remonte pas à une ancre de confiance VinaSign.","en":"The document is intact, but a signature does not chain to a VinaSign trust anchor."}', 4),
  ('action-hors-liste',      '{"fr":"Vérifiez auprès de l''expéditeur que le signataire est bien celui attendu.","en":"Check with the sender that the signer is the one you expect."}', 5),
  ('verdict-modifie',        '{"fr":"Ce document a été modifié après sa signature, ou une signature est invalide.","en":"This document was modified after it was signed, or a signature is invalid."}', 6),
  ('action-modifie',         '{"fr":"Ne vous y fiez pas : demandez l''original à l''expéditeur.","en":"Do not rely on it: ask the sender for the original."}', 7),
  ('verdict-sans-signature', '{"fr":"Ce document ne contient aucune signature électronique.","en":"This document contains no electronic signature."}', 8),
  ('autonome',               '{"fr":"Les preuves de validité sont incluses dans le document : il reste vérifiable hors ligne, sans VinaSign.","en":"The validity evidence is embedded in the document: it remains verifiable offline, without VinaSign."}', 9),
  ('document',               '{"fr":"Document vérifié","en":"Verified document"}', 10),
  ('empreinte',              '{"fr":"Empreinte SHA-256","en":"SHA-256 digest"}', 11),
  ('verifie-le',             '{"fr":"Vérifié le (UTC)","en":"Verified on (UTC)"}', 12),
  ('version-liste',          '{"fr":"Version de la liste de confiance VinaSign","en":"VinaSign trust list version"}', 13),
  ('format',                 '{"fr":"Format","en":"Format"}', 14),
  ('integrite',              '{"fr":"Intégrité du document","en":"Document integrity"}', 15),
  ('liste-confiance',        '{"fr":"Toutes les signatures remontent à la liste de confiance VinaSign","en":"All signatures chain to the VinaSign trust list"}', 16),
  ('controles',              '{"fr":"Détail des contrôles","en":"Checks in detail"}', 17),
  ('aucun-controle',         '{"fr":"Aucune signature à contrôler.","en":"No signature to check."}', 18),
  ('signature',              '{"fr":"Signature","en":"Signature"}', 19),
  ('horodatage-document',    '{"fr":"Horodatage du document","en":"Document time-stamp"}', 20),
  ('signataire',             '{"fr":"Signée par","en":"Signed by"}', 21),
  ('signature-valide',       '{"fr":"Signature valide","en":"Valid signature"}', 22),
  ('ancre',                  '{"fr":"Ancre de confiance VinaSign","en":"VinaSign trust anchor"}', 23),
  ('horodatage',             '{"fr":"Heure attestée (UTC)","en":"Attested time (UTC)"}', 24),
  ('indication',             '{"fr":"Validation ETSI EN 319 102-1","en":"ETSI EN 319 102-1 validation"}', 25),
  ('sous-indication',        '{"fr":"Motif","en":"Reason"}', 26),
  ('oui',                    '{"fr":"oui","en":"yes"}', 27),
  ('non',                    '{"fr":"non","en":"no"}', 28),
  ('aucun',                  '{"fr":"—","en":"—"}', 29),
  ('limites-titre',          '{"fr":"Ce que ce rapport n''atteste pas","en":"What this report does not attest"}', 30),
  ('limites',                '{"fr":"Ce rapport décrit les contrôles techniques faits sur le document dont l''empreinte figure ci-dessus, à la date indiquée et contre la version indiquée de la liste de confiance VinaSign. Il n''atteste ni l''identité réelle des signataires au-delà de leur certificat, ni leur consentement, ni la valeur juridique du document ou de son contenu, ni le statut d''une signature après cette date. Il ne vaut que pour un fichier dont l''empreinte SHA-256 est identique.","en":"This report describes the technical checks made on the document whose digest appears above, on the date shown and against the VinaSign trust list version shown. It attests neither the real identity of the signers beyond their certificate, nor their consent, nor the legal value of the document or its content, nor the status of a signature after that date. It applies only to a file with an identical SHA-256 digest."}', 31),
  ('confidentialite',        '{"fr":"Le document vérifié n''a été ni conservé ni journalisé par VinaSign : seule son empreinte figure dans ce rapport.","en":"The verified document was neither kept nor logged by VinaSign: only its digest appears in this report."}', 32)
) AS v(code, libelles, ordre) ON t.code = 'texte-rapport-verification';
--rollback DELETE FROM referentiel_valeur WHERE type_id IN (SELECT id FROM referentiel_type WHERE code = 'texte-rapport-verification'); DELETE FROM referentiel_type WHERE code = 'texte-rapport-verification';
