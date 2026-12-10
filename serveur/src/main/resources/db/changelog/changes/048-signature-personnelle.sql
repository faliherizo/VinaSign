--liquibase formatted sql

--changeset vinasign:048-signature-personnelle
--comment: VS-130, VS-ADR-013 — signature PAdES personnelle apposée quand le signataire agit, en révision incrémentale.
--         Le niveau « avancé » exige un certificat personnel ; la session doit d'abord atteindre « identité vérifiée »
--         (attribut prealable). Une enveloppe peut porter plusieurs révisions : seule la nature « revision » échappe à
--         l'unicité par nature (une révision par signataire qui agit).
UPDATE referentiel_valeur SET attributs = attributs || '{"certificatPersonnel":"true","prealable":"identite-verifiee"}'::jsonb
WHERE code = 'avance' AND type_id = (SELECT id FROM referentiel_type WHERE code = 'niveau-authentification');
INSERT INTO referentiel_valeur (type_id, code, libelles, ordre, attributs)
SELECT t.id, 'revision', '{"fr":"Révision signée par un signataire","en":"Revision signed by a signer"}'::jsonb, 4, '{}'::jsonb
FROM referentiel_type t WHERE t.code = 'nature-document';
INSERT INTO referentiel_valeur (type_id, code, libelles, ordre, attributs)
SELECT t.id, 'signature-personnelle-apposee', '{"fr":"Signature personnelle apposée","en":"Personal signature applied"}'::jsonb, 42, '{}'::jsonb
FROM referentiel_type t WHERE t.code = 'evenement-enveloppe';
ALTER TABLE version_document DROP CONSTRAINT uk_version_nature;
CREATE UNIQUE INDEX uk_version_nature ON version_document (enveloppe_id, nature) WHERE nature <> 'revision';
--rollback DROP INDEX uk_version_nature; ALTER TABLE version_document ADD CONSTRAINT uk_version_nature UNIQUE (enveloppe_id, nature); DELETE FROM referentiel_valeur WHERE code IN ('revision', 'signature-personnelle-apposee'); UPDATE referentiel_valeur SET attributs = attributs - 'certificatPersonnel' - 'prealable' WHERE code = 'avance';
