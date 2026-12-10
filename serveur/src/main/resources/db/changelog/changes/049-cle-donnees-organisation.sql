--liquibase formatted sql

--changeset vinasign:049-cle-donnees-organisation
--comment: VS-133, VS-ADR-014 — clés de données des organisations, dans leur seule forme enveloppée par la clé que
--         l'organisation détient dans son coffre. La version la plus haute chiffre les objets nouveaux ; une rotation
--         ré-enveloppe les précédentes (mise à jour de l'enveloppe seule, jamais de la version ni de l'organisation).
CREATE TABLE cle_donnees_organisation (
  tenant_id      UUID NOT NULL,
  version        INT NOT NULL CHECK (version > 0),
  coffre         VARCHAR(40) NOT NULL,
  uri_cle        VARCHAR(400) NOT NULL,
  cle_enveloppee BYTEA NOT NULL,
  creee_le       TIMESTAMPTZ NOT NULL,
  PRIMARY KEY (tenant_id, version)
);
ALTER TABLE cle_donnees_organisation ENABLE ROW LEVEL SECURITY;
CREATE POLICY organisation_acces ON cle_donnees_organisation TO "${roleApplicatif}"
  USING (tenant_id = NULLIF(current_setting('app.organisation', true), '')::uuid)
  WITH CHECK (tenant_id = NULLIF(current_setting('app.organisation', true), '')::uuid);
GRANT SELECT, INSERT ON cle_donnees_organisation TO "${roleApplicatif}";
GRANT UPDATE (coffre, uri_cle, cle_enveloppee) ON cle_donnees_organisation TO "${roleApplicatif}";
--rollback DROP TABLE cle_donnees_organisation;

--changeset vinasign:049-referentiels-cle-donnees
--comment: VS-133 — coffres de clés offerts aux organisations, et action d'audit de la configuration de leur clé.
INSERT INTO referentiel_type (code, libelles)
VALUES ('coffre-cles', '{"fr":"Coffre de la clé de l''organisation","en":"Organization key vault"}'::jsonb);
INSERT INTO referentiel_valeur (type_id, code, libelles, ordre, attributs)
SELECT id, 'plateforme', '{"fr":"Coffre de la plateforme VinaSign","en":"VinaSign platform vault"}'::jsonb, 1, '{}'::jsonb
FROM referentiel_type WHERE code = 'coffre-cles';
INSERT INTO referentiel_valeur (type_id, code, libelles, ordre, attributs)
SELECT id, 'azure-key-vault', '{"fr":"Azure Key Vault de l''organisation","en":"Organization Azure Key Vault"}'::jsonb, 2,
       '{"exempleUri":"https://<coffre>.vault.azure.net/keys/<nom>"}'::jsonb
FROM referentiel_type WHERE code = 'coffre-cles';
INSERT INTO referentiel_valeur (type_id, code, libelles, ordre, attributs)
SELECT id, 'cle-organisation-configuree', '{"fr":"Clé de l''organisation configurée","en":"Organization key configured"}'::jsonb, 61, '{}'::jsonb
FROM referentiel_type WHERE code = 'action-audit';
--rollback DELETE FROM referentiel_valeur WHERE code = 'cle-organisation-configuree'; DELETE FROM referentiel_valeur WHERE type_id IN (SELECT id FROM referentiel_type WHERE code = 'coffre-cles'); DELETE FROM referentiel_type WHERE code = 'coffre-cles';
