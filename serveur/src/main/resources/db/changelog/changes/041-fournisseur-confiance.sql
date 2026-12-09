--liquibase formatted sql

--changeset vinasign:041-fournisseur-confiance splitStatements:false
--comment: VS-157 — fournisseur de confiance choisi par organisation et juridiction ; sans choix, le fournisseur par défaut du référentiel.
CREATE TABLE fournisseur_confiance_organisation (
  tenant_id   UUID NOT NULL REFERENCES organisation (id),
  juridiction VARCHAR(60) NOT NULL,
  fournisseur VARCHAR(60) NOT NULL,
  choisi_le   TIMESTAMPTZ NOT NULL,
  PRIMARY KEY (tenant_id, juridiction)
);
ALTER TABLE fournisseur_confiance_organisation ENABLE ROW LEVEL SECURITY;
CREATE POLICY organisation_acces ON fournisseur_confiance_organisation TO "${roleApplicatif}"
  USING (tenant_id = NULLIF(current_setting('app.organisation', true), '')::uuid)
  WITH CHECK (tenant_id = NULLIF(current_setting('app.organisation', true), '')::uuid);
GRANT SELECT, INSERT, UPDATE ON fournisseur_confiance_organisation TO "${roleApplicatif}";
--rollback DROP TABLE fournisseur_confiance_organisation;

--changeset vinasign:041-referentiels-fournisseur-confiance
--comment: VS-157 — juridictions et fournisseurs de confiance. Attributs d'un fournisseur : adaptateur (configuration), par-defaut, juridictions (codes séparés par des espaces ; absent : toutes).
INSERT INTO referentiel_type (code, libelles) VALUES
  ('juridiction', '{"fr":"Juridiction","en":"Jurisdiction"}'),
  ('fournisseur-confiance', '{"fr":"Fournisseur de confiance","en":"Trust provider"}');
INSERT INTO referentiel_valeur (type_id, code, libelles, ordre, attributs)
SELECT t.id, v.code, v.libelles::jsonb, v.ordre, '{}'::jsonb FROM referentiel_type t JOIN (VALUES
  ('ca-qc', '{"fr":"Québec","en":"Quebec"}', 1),
  ('ca',    '{"fr":"Canada (fédéral)","en":"Canada (federal)"}', 2)
) AS v(code, libelles, ordre) ON t.code = 'juridiction';
INSERT INTO referentiel_valeur (type_id, code, libelles, ordre, attributs)
SELECT id, 'vinasign-trust', '{"fr":"VinaSign Trust","en":"VinaSign Trust"}'::jsonb, 1,
  '{"adaptateur":"vinasign-trust","par-defaut":"true"}'::jsonb
FROM referentiel_type WHERE code = 'fournisseur-confiance';
INSERT INTO referentiel_valeur (type_id, code, libelles, ordre, attributs)
SELECT id, 'fournisseur-confiance-choisi', '{"fr":"Fournisseur de confiance choisi","en":"Trust provider chosen"}'::jsonb, 60, '{}'::jsonb
FROM referentiel_type WHERE code = 'action-audit';
--rollback DELETE FROM referentiel_valeur WHERE code = 'fournisseur-confiance-choisi'; DELETE FROM referentiel_valeur WHERE type_id IN (SELECT id FROM referentiel_type WHERE code IN ('juridiction', 'fournisseur-confiance')); DELETE FROM referentiel_type WHERE code IN ('juridiction', 'fournisseur-confiance');
