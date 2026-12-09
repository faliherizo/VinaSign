--liquibase formatted sql
--changeset vinasign:044-operateur-enregistrement
--comment: VS-171, VS-172 — rôle de l'opérateur d'enregistrement : il approuve ou refuse les cachets d'organisation demandés à l'AC Vina, depuis le portail. Portée plateforme ; accordé seulement après une authentification multifacteur.
INSERT INTO referentiel_valeur (type_id, code, libelles, ordre, attributs)
SELECT t.id, 'operateur-enregistrement', '{"fr":"Opérateur d''enregistrement","en":"Registration officer"}'::jsonb, 5,
       '{"exigeMfa":"true","portee":"plateforme"}'::jsonb
FROM referentiel_type t WHERE t.code = 'role-portail';
--rollback DELETE FROM referentiel_valeur WHERE code = 'operateur-enregistrement' AND type_id = (SELECT id FROM referentiel_type WHERE code = 'role-portail');
