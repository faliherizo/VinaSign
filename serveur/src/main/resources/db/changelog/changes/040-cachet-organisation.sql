--liquibase formatted sql

--changeset vinasign:040-cachet-organisation
--comment: VS-171 — cachets des organisations émis par l'AC Vina : donnée de la plateforme, hors RLS, suivie par une tâche qui traverse les organisations. Les contraintes figent la machine d'états : une demande déposée a son numéro de dépôt, un cachet émis ou remplacé son certificat, un refus son motif ; au plus un cachet en cours de demande par organisation.
CREATE TABLE cachet_organisation (
    id UUID PRIMARY KEY,
    organisation UUID NOT NULL,
    sujet VARCHAR(1000) NOT NULL,
    demandeur VARCHAR(255) NOT NULL,
    cree_le TIMESTAMPTZ NOT NULL,
    etat VARCHAR(20) NOT NULL CHECK (etat IN ('a-deposer', 'depose', 'emis', 'refuse', 'remplace')),
    demande UUID,
    numero VARCHAR(40),
    certificat BYTEA,
    expire_le TIMESTAMPTZ,
    motif VARCHAR(60),
    CONSTRAINT cachet_organisation_depot CHECK ((etat = 'a-deposer') = (demande IS NULL)),
    CONSTRAINT cachet_organisation_certificat CHECK ((etat IN ('emis', 'remplace')) = (certificat IS NOT NULL AND numero IS NOT NULL AND expire_le IS NOT NULL)),
    CONSTRAINT cachet_organisation_motif CHECK ((etat = 'refuse') = (motif IS NOT NULL))
);
CREATE UNIQUE INDEX cachet_organisation_en_cours ON cachet_organisation (organisation) WHERE etat IN ('a-deposer', 'depose');
CREATE INDEX cachet_organisation_etat ON cachet_organisation (etat, expire_le);
GRANT SELECT, INSERT, UPDATE ON cachet_organisation TO "${roleApplicatif}";
--rollback DROP TABLE cachet_organisation;
