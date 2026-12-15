--liquibase formatted sql

--changeset vinasign:058-motif-autorite-externe splitStatements:false
--comment: VS-158, VS-ADR-017 — motif d'ajout d'une autorité qui n'est pas celle de Vina : l'historique de la liste de
--         confiance ne doit pas dire « Nouvelle AC Vina » d'une racine commerciale.
INSERT INTO referentiel_valeur (type_id, code, libelles, ordre, attributs)
SELECT t.id, 'autorite-externe', '{"fr":"Autorité de certification externe","en":"External certification authority"}'::jsonb, 6,
  '{"operation":"ajout"}'::jsonb FROM referentiel_type t WHERE t.code = 'motif-liste-confiance';
--rollback DELETE FROM referentiel_valeur v USING referentiel_type t WHERE v.type_id = t.id AND t.code = 'motif-liste-confiance' AND v.code = 'autorite-externe' AND v.tenant_id IS NULL;
