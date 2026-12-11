--liquibase formatted sql
--changeset vinasign:050-horodatage-par-application splitStatements:false
--comment: VS-165 — horodatages remis par application cliente (client OAuth) et par mois, avec l'instant du dernier appel, sous RLS : l'administrateur voit quelle application consomme le quota. Le comptage facturé reste horodatage_mesure (réservation atomique sous quota) ; cette ventilation n'est écrite qu'après la remise du jeton.
CREATE TABLE horodatage_application (
  tenant_id     UUID NOT NULL REFERENCES organisation (id),
  mois          CHAR(7) NOT NULL CHECK (mois ~ '^[0-9]{4}-[0-9]{2}$'),
  client_id     VARCHAR(80) NOT NULL,
  compte        BIGINT NOT NULL CHECK (compte >= 0),
  dernier_appel TIMESTAMPTZ NOT NULL,
  PRIMARY KEY (tenant_id, mois, client_id)
);
ALTER TABLE horodatage_application ENABLE ROW LEVEL SECURITY;
CREATE POLICY organisation_acces ON horodatage_application TO "${roleApplicatif}"
  USING (tenant_id = NULLIF(current_setting('app.organisation', true), '')::uuid)
  WITH CHECK (tenant_id = NULLIF(current_setting('app.organisation', true), '')::uuid);
GRANT SELECT, INSERT, UPDATE ON horodatage_application TO "${roleApplicatif}";
--rollback DROP TABLE horodatage_application;
