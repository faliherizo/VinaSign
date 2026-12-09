--liquibase formatted sql
--changeset vinasign:042-referentiels-validation-etsi
--comment: VS-192 — libellés des indications et sous-indications d'ETSI EN 319 102-1 rendues par la vérification. Les codes sont normatifs (domaine) ; seuls leurs libellés vivent ici.
INSERT INTO referentiel_type (code, libelles) VALUES
  ('indication-validation', '{"fr":"Résultat de validation","en":"Validation result"}'),
  ('sous-indication-validation', '{"fr":"Motif du résultat de validation","en":"Validation result reason"}');
INSERT INTO referentiel_valeur (type_id, code, libelles, ordre, attributs)
SELECT t.id, v.code, v.libelles::jsonb, v.ordre, '{}'::jsonb FROM referentiel_type t JOIN (VALUES
  ('total-passed',  '{"fr":"Valide","en":"Passed"}', 1),
  ('indeterminate', '{"fr":"Indéterminé","en":"Indeterminate"}', 2),
  ('total-failed',  '{"fr":"Invalide","en":"Failed"}', 3)
) AS v(code, libelles, ordre) ON t.code = 'indication-validation';
INSERT INTO referentiel_valeur (type_id, code, libelles, ordre, attributs)
SELECT t.id, v.code, v.libelles::jsonb, v.ordre, '{}'::jsonb FROM referentiel_type t JOIN (VALUES
  ('format-failure',             '{"fr":"Signature illisible","en":"Unreadable signature"}', 1),
  ('hash-failure',               '{"fr":"Contenu modifié après la signature","en":"Content modified after signing"}', 2),
  ('sig-crypto-failure',         '{"fr":"Valeur de signature invalide","en":"Invalid signature value"}', 3),
  ('no-certificate-chain-found', '{"fr":"Hors de la liste de confiance VinaSign","en":"Outside the VinaSign trust list"}', 5),
  ('revoked-no-poe',             '{"fr":"Certificat révoqué, sans preuve d''existence antérieure","en":"Certificate revoked, no earlier proof of existence"}', 6),
  ('out-of-bounds-no-poe',       '{"fr":"Certificat expiré, sans preuve d''existence pendant sa validité","en":"Certificate expired, no proof of existence during its validity"}', 7),
  ('not-yet-valid',              '{"fr":"Certificat pas encore valide à la signature","en":"Certificate not yet valid at signing"}', 8),
  ('try-later',                  '{"fr":"Statut de révocation absent du document","en":"Revocation status missing from the document"}', 9)
) AS v(code, libelles, ordre) ON t.code = 'sous-indication-validation';
--rollback DELETE FROM referentiel_valeur WHERE type_id IN (SELECT id FROM referentiel_type WHERE code IN ('indication-validation', 'sous-indication-validation')); DELETE FROM referentiel_type WHERE code IN ('indication-validation', 'sous-indication-validation');
