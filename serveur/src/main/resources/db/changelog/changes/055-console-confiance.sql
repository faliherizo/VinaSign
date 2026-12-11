--liquibase formatted sql

--changeset vinasign:055-roles-console-confiance
--comment: VS-ADR-016 — rôles de la console d'exploitation de la confiance : l'officier de sécurité (révocations à double
--         contrôle, supervision) et l'auditeur interne (journal, supervision, lecture seule). Portée plateforme ; accordés
--         seulement après une authentification multifacteur. Les services de confiance vérifient encore l'habilitation.
INSERT INTO referentiel_valeur (type_id, code, libelles, ordre, attributs)
SELECT t.id, 'officier-securite', '{"fr":"Officier de sécurité","en":"Security officer"}'::jsonb, 6,
       '{"exigeMfa":"true","portee":"plateforme"}'::jsonb
FROM referentiel_type t WHERE t.code = 'role-portail';
INSERT INTO referentiel_valeur (type_id, code, libelles, ordre, attributs)
SELECT t.id, 'auditeur-interne', '{"fr":"Auditeur interne","en":"Internal auditor"}'::jsonb, 7,
       '{"exigeMfa":"true","portee":"plateforme"}'::jsonb
FROM referentiel_type t WHERE t.code = 'role-portail';
--rollback DELETE FROM referentiel_valeur WHERE code IN ('officier-securite', 'auditeur-interne') AND type_id = (SELECT id FROM referentiel_type WHERE code = 'role-portail');

--changeset vinasign:055-annuaire-operateurs
--comment: VS-ADR-016 — nom affiché des membres du personnel de Vina sous l'identifiant opaque que voient les services de
--         confiance ; retenu à chaque usage de la console. Personnel de la plateforme seulement : aucune organisation.
CREATE TABLE operateur_plateforme (
  identifiant VARCHAR(80) PRIMARY KEY CHECK (identifiant ~ '^[a-z0-9][a-z0-9.-]{0,79}$'),
  nom         VARCHAR(200) NOT NULL,
  vu_le       TIMESTAMPTZ NOT NULL
);
GRANT SELECT, INSERT ON operateur_plateforme TO "${roleApplicatif}";
GRANT UPDATE (nom, vu_le) ON operateur_plateforme TO "${roleApplicatif}";
--rollback DROP TABLE operateur_plateforme;
