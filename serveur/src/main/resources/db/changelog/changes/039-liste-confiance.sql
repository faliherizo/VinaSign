--liquibase formatted sql

--changeset vinasign:039-liste-confiance splitStatements:false
--comment: VS-190 — liste de confiance VinaSign : ancres (certificats d'AC) et historique versionné, en ajout seulement. La liste courante est le rejeu de l'historique ; la vérification ne fait confiance qu'à elle, jamais au magasin de la JVM.
CREATE TABLE ancre_confiance (
    empreinte CHAR(64) PRIMARY KEY CHECK (empreinte ~ '^[0-9a-f]{64}$'),
    sujet VARCHAR(1000) NOT NULL,
    fin TIMESTAMPTZ NOT NULL,
    certificat BYTEA NOT NULL
);
CREATE TABLE liste_confiance_modification (
    version BIGINT PRIMARY KEY CHECK (version >= 1),
    operation VARCHAR(60) NOT NULL,
    empreinte CHAR(64) NOT NULL REFERENCES ancre_confiance (empreinte),
    motif VARCHAR(60) NOT NULL,
    acteur VARCHAR(255) NOT NULL,
    le TIMESTAMPTZ NOT NULL
);
CREATE FUNCTION liste_confiance_ajout_seulement() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN RAISE EXCEPTION 'liste de confiance : ajout seulement'; END $$;
CREATE TRIGGER ancre_confiance_ajout_seulement BEFORE UPDATE OR DELETE ON ancre_confiance
  FOR EACH ROW EXECUTE FUNCTION liste_confiance_ajout_seulement();
CREATE TRIGGER liste_confiance_ajout_seulement BEFORE UPDATE OR DELETE ON liste_confiance_modification
  FOR EACH ROW EXECUTE FUNCTION liste_confiance_ajout_seulement();
GRANT SELECT, INSERT ON ancre_confiance, liste_confiance_modification TO "${roleApplicatif}";
--rollback DROP TABLE liste_confiance_modification; DROP TABLE ancre_confiance; DROP FUNCTION liste_confiance_ajout_seulement();

--changeset vinasign:039-referentiels-liste-confiance
--comment: VS-190 — opérations sur la liste et leurs motifs : l'attribut « operation » d'un motif dit à quelle opération il s'applique.
INSERT INTO referentiel_type (code, libelles) VALUES
  ('operation-liste-confiance', '{"fr":"Opération sur la liste de confiance","en":"Trust list operation"}'),
  ('motif-liste-confiance', '{"fr":"Motif de modification de la liste de confiance","en":"Trust list change reason"}');
INSERT INTO referentiel_valeur (type_id, code, libelles, ordre, attributs)
SELECT t.id, v.code, v.libelles::jsonb, v.ordre, '{}'::jsonb FROM referentiel_type t JOIN (VALUES
  ('ajout',   '{"fr":"Ajout d''une ancre","en":"Anchor added"}', 1),
  ('retrait', '{"fr":"Retrait d''une ancre","en":"Anchor removed"}', 2)
) AS v(code, libelles, ordre) ON t.code = 'operation-liste-confiance';
INSERT INTO referentiel_valeur (type_id, code, libelles, ordre, attributs)
SELECT t.id, v.code, v.libelles::jsonb, v.ordre, v.attributs::jsonb FROM referentiel_type t JOIN (VALUES
  ('nouvelle-ac',     '{"fr":"Nouvelle AC Vina","en":"New Vina CA"}', 1, '{"operation":"ajout"}'),
  ('renouvellement',  '{"fr":"Renouvellement d''une AC","en":"CA renewal"}', 2, '{"operation":"ajout"}'),
  ('compromission',   '{"fr":"Compromission de la clé","en":"Key compromise"}', 3, '{"operation":"retrait"}'),
  ('fin-de-vie',      '{"fr":"Fin de vie de l''AC","en":"CA end of life"}', 4, '{"operation":"retrait"}'),
  ('ajout-errone',    '{"fr":"Ajout erroné","en":"Added in error"}', 5, '{"operation":"retrait"}')
) AS v(code, libelles, ordre, attributs) ON t.code = 'motif-liste-confiance';
--rollback DELETE FROM referentiel_valeur WHERE type_id IN (SELECT id FROM referentiel_type WHERE code IN ('operation-liste-confiance', 'motif-liste-confiance')); DELETE FROM referentiel_type WHERE code IN ('operation-liste-confiance', 'motif-liste-confiance');
