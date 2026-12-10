--liquibase formatted sql
--changeset vinasign:046-juridiction-enveloppe
--comment: VS-157 — juridiction portée par l'enveloppe : code du référentiel « juridiction », facultatif. Absente, c'est la juridiction de la plateforme (vinasign.confiance.juridiction) qui choisit le fournisseur de confiance au scellement.
ALTER TABLE enveloppe ADD COLUMN juridiction VARCHAR(60);
--rollback ALTER TABLE enveloppe DROP COLUMN juridiction;
