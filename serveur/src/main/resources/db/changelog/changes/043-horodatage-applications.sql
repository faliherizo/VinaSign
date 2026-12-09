--liquibase formatted sql
--changeset vinasign:043-horodatage-applications splitStatements:false
--comment: VS-165 — usage d'horodatage par organisation et par mois (facturation), sous RLS ; portée « horodatage » des applications clientes ; quota mensuel par plan (attribut horodatagesParMois, valeurs proposées, à confirmer avec l'offre commerciale).
CREATE TABLE horodatage_mesure (
  tenant_id UUID NOT NULL REFERENCES organisation (id),
  mois      CHAR(7) NOT NULL CHECK (mois ~ '^[0-9]{4}-[0-9]{2}$'),
  compte    BIGINT NOT NULL CHECK (compte >= 0),
  PRIMARY KEY (tenant_id, mois)
);
ALTER TABLE horodatage_mesure ENABLE ROW LEVEL SECURITY;
CREATE POLICY organisation_acces ON horodatage_mesure TO "${roleApplicatif}"
  USING (tenant_id = NULLIF(current_setting('app.organisation', true), '')::uuid)
  WITH CHECK (tenant_id = NULLIF(current_setting('app.organisation', true), '')::uuid);
GRANT SELECT, INSERT, UPDATE ON horodatage_mesure TO "${roleApplicatif}";
INSERT INTO referentiel_valeur (type_id, code, libelles, ordre, attributs)
SELECT id, 'horodatage', '{"fr":"Horodater des documents","en":"Timestamp documents"}'::jsonb, 20, '{}'::jsonb
FROM referentiel_type WHERE code = 'portee-api';
UPDATE referentiel_valeur v SET attributs = v.attributs || jsonb_build_object('horodatagesParMois', q.quota)
FROM referentiel_type t, (VALUES ('essentiel', '1000'), ('professionnel', '10000'), ('entreprise', '100000')) AS q(code, quota)
WHERE v.type_id = t.id AND t.code = 'plan' AND v.code = q.code AND v.tenant_id IS NULL;
--rollback UPDATE referentiel_valeur SET attributs = attributs - 'horodatagesParMois' WHERE type_id = (SELECT id FROM referentiel_type WHERE code = 'plan'); DELETE FROM referentiel_valeur WHERE code = 'horodatage' AND type_id = (SELECT id FROM referentiel_type WHERE code = 'portee-api'); DROP TABLE horodatage_mesure;
