--liquibase formatted sql

--changeset vinasign:047-modeles-enveloppe
--comment: VS-062 — modèles d'enveloppe de l'organisation : rôles et champs réutilisables. Une version n'est jamais modifiée (aucun droit UPDATE ni DELETE) : réviser ajoute la version suivante, et une enveloppe garde la trace de la version appliquée.
CREATE TABLE modele_enveloppe (
  id        UUID NOT NULL,
  version   INT NOT NULL CHECK (version >= 1),
  tenant_id UUID NOT NULL REFERENCES organisation (id),
  nom       VARCHAR(200) NOT NULL,
  mode      VARCHAR(30) NOT NULL,
  cree_le   TIMESTAMPTZ NOT NULL,
  cree_par  VARCHAR(300) NOT NULL,
  PRIMARY KEY (id, version)
);
CREATE INDEX ix_modele_enveloppe_organisation ON modele_enveloppe (tenant_id, id, version DESC);
CREATE TABLE modele_role (
  modele_id UUID NOT NULL,
  version   INT NOT NULL,
  tenant_id UUID NOT NULL REFERENCES organisation (id),
  code      VARCHAR(60) NOT NULL,
  rang      INT NOT NULL,
  ordre     INT NOT NULL CHECK (ordre BETWEEN 1 AND 100),
  type      VARCHAR(60) NOT NULL,
  niveau    VARCHAR(30),
  PRIMARY KEY (modele_id, version, code),
  FOREIGN KEY (modele_id, version) REFERENCES modele_enveloppe (id, version)
);
CREATE TABLE modele_champ (
  modele_id   UUID NOT NULL,
  version     INT NOT NULL,
  tenant_id   UUID NOT NULL REFERENCES organisation (id),
  rang        INT NOT NULL,
  role        VARCHAR(60) NOT NULL,
  type        VARCHAR(30) NOT NULL,
  libelle     VARCHAR(120) NOT NULL,
  page        INT NOT NULL CHECK (page >= 1),
  x           DOUBLE PRECISION NOT NULL,
  y           DOUBLE PRECISION NOT NULL,
  largeur     DOUBLE PRECISION NOT NULL,
  hauteur     DOUBLE PRECISION NOT NULL,
  obligatoire BOOLEAN NOT NULL,
  PRIMARY KEY (modele_id, version, rang),
  FOREIGN KEY (modele_id, version, role) REFERENCES modele_role (modele_id, version, code)
);
ALTER TABLE modele_enveloppe ENABLE ROW LEVEL SECURITY;
ALTER TABLE modele_role ENABLE ROW LEVEL SECURITY;
ALTER TABLE modele_champ ENABLE ROW LEVEL SECURITY;
CREATE POLICY organisation_acces ON modele_enveloppe TO "${roleApplicatif}"
  USING (tenant_id = NULLIF(current_setting('app.organisation', true), '')::uuid)
  WITH CHECK (tenant_id = NULLIF(current_setting('app.organisation', true), '')::uuid);
CREATE POLICY organisation_acces ON modele_role TO "${roleApplicatif}"
  USING (tenant_id = NULLIF(current_setting('app.organisation', true), '')::uuid)
  WITH CHECK (tenant_id = NULLIF(current_setting('app.organisation', true), '')::uuid);
CREATE POLICY organisation_acces ON modele_champ TO "${roleApplicatif}"
  USING (tenant_id = NULLIF(current_setting('app.organisation', true), '')::uuid)
  WITH CHECK (tenant_id = NULLIF(current_setting('app.organisation', true), '')::uuid);
GRANT SELECT, INSERT ON modele_enveloppe, modele_role, modele_champ TO "${roleApplicatif}";
--rollback DROP TABLE modele_champ; DROP TABLE modele_role; DROP TABLE modele_enveloppe;

--changeset vinasign:047-referentiels-modeles
--comment: VS-062 — portée de l'API pour gérer les modèles et événement « modèle appliqué » du journal de l'enveloppe.
INSERT INTO referentiel_valeur (type_id, code, libelles, ordre, attributs)
SELECT t.id, 'modeles-gerer', '{"fr":"Gérer les modèles d''enveloppe","en":"Manage envelope templates"}'::jsonb, 20, '{}'::jsonb
FROM referentiel_type t WHERE t.code = 'portee-api';
INSERT INTO referentiel_valeur (type_id, code, libelles, ordre, attributs)
SELECT t.id, 'modele-applique', '{"fr":"Modèle appliqué","en":"Template applied"}'::jsonb, 41, '{}'::jsonb
FROM referentiel_type t WHERE t.code = 'evenement-enveloppe';
--rollback DELETE FROM referentiel_valeur WHERE code IN ('modeles-gerer', 'modele-applique');
