--liquibase formatted sql
--changeset vinasign:051-politiques-publiees
--comment: VS-175, VS-200 — libellés des documents de politique publiés par les services de confiance, par code de publication (nom du fichier Markdown de docs/conformite/politiques). La page publique des ancres en tire le nom de chaque document ; un code sans valeur s'affiche tel quel.
INSERT INTO referentiel_type (code, libelles) VALUES
  ('politique-publiee', '{"fr":"Politique publiée","en":"Published policy"}');
INSERT INTO referentiel_valeur (type_id, code, libelles, ordre, attributs)
SELECT t.id, v.code, v.libelles::jsonb, v.ordre, '{}'::jsonb FROM referentiel_type t JOIN (VALUES
  ('pc-icp-vina',       '{"fr":"Politique de certification de l''ICP de Vina (PC)","en":"Vina PKI Certificate Policy (CP)"}', 1),
  ('dpc-icp-vina',      '{"fr":"Déclaration des pratiques de certification de l''ICP de Vina (DPC)","en":"Vina PKI Certification Practice Statement (CPS)"}', 2),
  ('ph-vinasign-time',  '{"fr":"Politique d''horodatage de VinaSign Time","en":"VinaSign Time Timestamping Policy"}', 3),
  ('dph-vinasign-time', '{"fr":"Déclaration des pratiques d''horodatage de VinaSign Time","en":"VinaSign Time Timestamping Practice Statement"}', 4)
) AS v(code, libelles, ordre) ON t.code = 'politique-publiee';
--rollback DELETE FROM referentiel_valeur WHERE type_id = (SELECT id FROM referentiel_type WHERE code = 'politique-publiee'); DELETE FROM referentiel_type WHERE code = 'politique-publiee';
