--liquibase formatted sql

--changeset vinasign:057-disponibilite-mesuree splitStatements:false
--comment: VS-124 — disponibilité mesurée publiée à côté des cibles. Un objectif se mesure quand ses attributs le disent
--         (indicateur « disponibilite », période ISO 8601 et cible) ; un impact d'incident compte comme indisponibilité par son
--         attribut « indisponibilite » ; la méthode de mesure annoncée sur la page est un référentiel (code = adaptateur ;
--         « compteImpacts » : la page énumère les impacts comptés).
UPDATE referentiel_valeur v SET attributs = v.attributs || '{"indisponibilite":"true"}'::jsonb
FROM referentiel_type t WHERE v.type_id = t.id AND t.code = 'impact-incident' AND v.code IN ('partiel', 'majeur') AND v.tenant_id IS NULL;
UPDATE referentiel_valeur v SET attributs = v.attributs || '{"indicateur":"disponibilite","periode":"P30D"}'::jsonb
FROM referentiel_type t WHERE v.type_id = t.id AND t.code = 'objectif-service' AND v.code = 'disponibilite' AND v.tenant_id IS NULL;
INSERT INTO referentiel_type (code, libelles) VALUES ('methode-mesure', '{"fr":"Méthode de mesure de la disponibilité","en":"Availability measurement method"}');
INSERT INTO referentiel_valeur (type_id, code, libelles, ordre, attributs)
SELECT t.id, 'incidents-publies',
  '{"fr":"Calculée à partir des incidents publiés sur cette page, et non par une sonde automatique : une panne non publiée n''y est pas comptée.","en":"Calculated from the incidents published on this page, not by an automated probe: an unpublished outage is not counted."}'::jsonb,
  1, '{"compteImpacts":"true"}'::jsonb FROM referentiel_type t WHERE t.code = 'methode-mesure';
--rollback DELETE FROM referentiel_valeur WHERE type_id = (SELECT id FROM referentiel_type WHERE code = 'methode-mesure'); DELETE FROM referentiel_type WHERE code = 'methode-mesure'; UPDATE referentiel_valeur v SET attributs = v.attributs - 'indicateur' - 'periode' FROM referentiel_type t WHERE v.type_id = t.id AND t.code = 'objectif-service'; UPDATE referentiel_valeur v SET attributs = v.attributs - 'indisponibilite' FROM referentiel_type t WHERE v.type_id = t.id AND t.code = 'impact-incident';
