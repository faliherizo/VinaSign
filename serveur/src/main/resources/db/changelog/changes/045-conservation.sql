--liquibase formatted sql

--changeset vinasign:045-conservation splitStatements:false
--comment: VS-112 — durées de conservation (référentiel, valeur commune et valeur propre à une organisation) et
--         pseudonymisation des enveloppes échues. Le journal de preuve reste en ajout seul : il ne porte que des
--         identifiants et des empreintes, la chaîne demeure vérifiable. Les objets du stockage (documents, images de
--         signature, archives) passent par une file : un objet encore sous verrou WORM est retenté plus tard.
ALTER TABLE enveloppe ADD COLUMN pseudonymisee_le TIMESTAMPTZ;

INSERT INTO referentiel_type (code, libelles) VALUES
  ('duree-conservation', '{"fr":"Durée de conservation","en":"Retention period"}');
-- Durées proposées, à confirmer par l'avis juridique (VS-205) ; une organisation les remplace par une valeur qui lui
-- est propre (même code, tenant_id renseigné). Attribut « duree » : période ISO 8601.
INSERT INTO referentiel_valeur (type_id, code, libelles, ordre, attributs)
SELECT t.id, v.code, v.libelles::jsonb, v.ordre, v.attributs::jsonb FROM referentiel_type t JOIN (VALUES
  ('enveloppe',   '{"fr":"Enveloppe terminée, annulée, expirée ou refusée","en":"Completed, cancelled, expired or declined envelope"}', 1, '{"duree":"P10Y"}'),
  ('boite-envoi', '{"fr":"Courriel ou SMS envoyé ou abandonné","en":"Sent or abandoned email or SMS"}', 2, '{"duree":"P30D"}')
) AS v(code, libelles, ordre, attributs) ON t.code = 'duree-conservation';
INSERT INTO referentiel_valeur (type_id, code, libelles, ordre, attributs)
SELECT t.id, 'enveloppe-pseudonymisee', '{"fr":"Enveloppe pseudonymisée","en":"Envelope pseudonymised"}'::jsonb, 40, '{}'::jsonb
FROM referentiel_type t WHERE t.code = 'evenement-enveloppe';

-- Durée applicable à une organisation : sa valeur propre, sinon la valeur commune.
CREATE FUNCTION duree_conservation(p_tenant UUID, p_code TEXT) RETURNS INTERVAL
  LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public, pg_temp AS $$
  SELECT (v.attributs ->> 'duree')::interval FROM referentiel_valeur v JOIN referentiel_type t ON t.id = v.type_id
  WHERE t.code = 'duree-conservation' AND v.code = p_code AND v.actif AND (v.tenant_id = p_tenant OR v.tenant_id IS NULL)
  ORDER BY v.tenant_id NULLS LAST LIMIT 1;
$$;

CREATE TABLE objet_a_supprimer (
  cle_objet         VARCHAR(400) PRIMARY KEY,
  tenant_id         UUID NOT NULL,
  depuis            TIMESTAMPTZ NOT NULL,
  prochain_essai    TIMESTAMPTZ NOT NULL,
  tentatives        INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX ix_objet_a_supprimer_essai ON objet_a_supprimer (prochain_essai);

-- Tâche de plateforme, toutes organisations (exception motivée, comme l'expiration) : enveloppes arrivées à un état
-- final depuis plus que leur durée de conservation.
CREATE FUNCTION enveloppes_a_pseudonymiser(p_maintenant TIMESTAMPTZ, p_lot INT) RETURNS TABLE (id UUID, tenant_id UUID)
  LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public, pg_temp AS $$
  SELECT e.id, e.tenant_id FROM enveloppe e
  WHERE e.pseudonymisee_le IS NULL AND e.statut IN ('terminee', 'annulee', 'expiree', 'refusee')
    AND e.modifie_le + duree_conservation(e.tenant_id, 'enveloppe') <= p_maintenant
  ORDER BY e.modifie_le LIMIT p_lot;
$$;

-- Efface les renseignements personnels d'une enveloppe échue, consigne l'événement et met ses objets en file. Rend
-- faux si l'enveloppe n'est plus à pseudonymiser (autre réplique, durée prolongée entre-temps).
CREATE FUNCTION enveloppe_pseudonymiser(p_id UUID, p_le TIMESTAMPTZ, p_evenement UUID, p_type TEXT, p_acteur TEXT) RETURNS boolean
  LANGUAGE plpgsql VOLATILE SECURITY DEFINER SET search_path = public, pg_temp AS $$
DECLARE e enveloppe;
BEGIN
  -- Référence de l'application remplacée par « #<identifiant> » : requise et unique par organisation, elle n'identifie plus personne.
  UPDATE enveloppe SET pseudonymisee_le = p_le, reference_externe = '#' || enveloppe.id
  WHERE enveloppe.id = p_id AND pseudonymisee_le IS NULL AND statut IN ('terminee', 'annulee', 'expiree', 'refusee')
    AND modifie_le + duree_conservation(tenant_id, 'enveloppe') <= p_le
  RETURNING * INTO e;
  IF NOT FOUND THEN RETURN false; END IF;
  INSERT INTO objet_a_supprimer (cle_objet, tenant_id, depuis, prochain_essai)
  SELECT o.cle, e.tenant_id, p_le, p_le FROM (
    SELECT cle_objet AS cle FROM version_document WHERE enveloppe_id = e.id
    UNION SELECT cle_objet FROM depot_document WHERE enveloppe_id = e.id
    UNION SELECT cle_objet FROM archive_document WHERE enveloppe_id = e.id
    UNION SELECT cle_image FROM signature_signataire WHERE enveloppe_id = e.id AND cle_image IS NOT NULL
  ) o ON CONFLICT (cle_objet) DO NOTHING;
  DELETE FROM valeur_champ WHERE champ_id IN (SELECT c.id FROM champ c WHERE c.enveloppe_id = e.id);
  UPDATE signature_signataire SET nom_saisi = NULL WHERE enveloppe_id = e.id;
  UPDATE attestation_lien SET sujet = '' WHERE lien_id IN (SELECT l.id FROM lien_signature l WHERE l.enveloppe_id = e.id);
  -- Désignation neutre « #<ordre> » : le domaine exige un nom ; celui-ci n'identifie personne et ne dépend d'aucune langue.
  UPDATE signataire SET nom = '#' || ordre, courriel = NULL, sujet_externe = NULL, telephone_chiffre = NULL WHERE enveloppe_id = e.id;
  INSERT INTO evenement_enveloppe (id, tenant_id, enveloppe_id, type, acteur, survenu_le) VALUES (p_evenement, e.tenant_id, e.id, p_type, p_acteur, p_le);
  RETURN true;
END $$;

CREATE FUNCTION objets_a_supprimer(p_maintenant TIMESTAMPTZ, p_lot INT) RETURNS SETOF objet_a_supprimer
  LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public, pg_temp AS $$
  SELECT * FROM objet_a_supprimer WHERE prochain_essai <= p_maintenant ORDER BY prochain_essai LIMIT p_lot;
$$;

CREATE FUNCTION objet_supprime(p_cle TEXT) RETURNS void
  LANGUAGE sql VOLATILE SECURITY DEFINER SET search_path = public, pg_temp AS $$
  DELETE FROM objet_a_supprimer WHERE cle_objet = p_cle;
$$;

CREATE FUNCTION objet_reporter(p_cle TEXT, p_prochain TIMESTAMPTZ) RETURNS void
  LANGUAGE sql VOLATILE SECURITY DEFINER SET search_path = public, pg_temp AS $$
  UPDATE objet_a_supprimer SET prochain_essai = p_prochain, tentatives = tentatives + 1 WHERE cle_objet = p_cle;
$$;

-- Boîtes d'envoi : un message envoyé ou abandonné ne garde son destinataire que le temps de sa durée de conservation.
CREATE FUNCTION boites_envoi_purger(p_maintenant TIMESTAMPTZ) RETURNS INTEGER
  LANGUAGE plpgsql VOLATILE SECURITY DEFINER SET search_path = public, pg_temp AS $$
DECLARE n INTEGER; m INTEGER;
BEGIN
  DELETE FROM courriel_sortant WHERE COALESCE(envoye_le, abandonne_le) + duree_conservation(tenant_id, 'boite-envoi') <= p_maintenant;
  GET DIAGNOSTICS n = ROW_COUNT;
  DELETE FROM sms_sortant WHERE COALESCE(envoye_le, abandonne_le) + duree_conservation(tenant_id, 'boite-envoi') <= p_maintenant;
  GET DIAGNOSTICS m = ROW_COUNT;
  RETURN n + m;
END $$;

-- Une enveloppe pseudonymisée n'a plus de document à renouveler (VS-132).
CREATE OR REPLACE FUNCTION archives_a_renouveler(p_limite TIMESTAMPTZ, p_lot INT) RETURNS TABLE (id UUID, tenant_id UUID)
  LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public, pg_temp AS $$
  SELECT e.id, e.tenant_id FROM enveloppe e
  LEFT JOIN LATERAL (SELECT a.echeance FROM archive_document a WHERE a.enveloppe_id = e.id ORDER BY a.cree_le DESC LIMIT 1) d ON true
  WHERE e.statut = 'terminee' AND e.pseudonymisee_le IS NULL
    AND EXISTS (SELECT 1 FROM version_document v WHERE v.enveloppe_id = e.id AND v.nature = 'final')
    AND (NOT EXISTS (SELECT 1 FROM archive_document a WHERE a.enveloppe_id = e.id) OR d.echeance < p_limite)
  ORDER BY d.echeance NULLS FIRST, e.modifie_le LIMIT p_lot;
$$;

REVOKE ALL ON FUNCTION duree_conservation(UUID, TEXT), enveloppes_a_pseudonymiser(TIMESTAMPTZ, INT),
  enveloppe_pseudonymiser(UUID, TIMESTAMPTZ, UUID, TEXT, TEXT), objets_a_supprimer(TIMESTAMPTZ, INT), objet_supprime(TEXT),
  objet_reporter(TEXT, TIMESTAMPTZ), boites_envoi_purger(TIMESTAMPTZ) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION duree_conservation(UUID, TEXT), enveloppes_a_pseudonymiser(TIMESTAMPTZ, INT),
  enveloppe_pseudonymiser(UUID, TIMESTAMPTZ, UUID, TEXT, TEXT), objets_a_supprimer(TIMESTAMPTZ, INT), objet_supprime(TEXT),
  objet_reporter(TEXT, TIMESTAMPTZ), boites_envoi_purger(TIMESTAMPTZ) TO "${roleApplicatif}";
--rollback DROP FUNCTION boites_envoi_purger(TIMESTAMPTZ); DROP FUNCTION objet_reporter(TEXT, TIMESTAMPTZ); DROP FUNCTION objet_supprime(TEXT); DROP FUNCTION objets_a_supprimer(TIMESTAMPTZ, INT); DROP FUNCTION enveloppe_pseudonymiser(UUID, TIMESTAMPTZ, UUID, TEXT, TEXT); DROP FUNCTION enveloppes_a_pseudonymiser(TIMESTAMPTZ, INT); DROP TABLE objet_a_supprimer; DROP FUNCTION duree_conservation(UUID, TEXT); DELETE FROM referentiel_valeur WHERE code = 'enveloppe-pseudonymisee'; DELETE FROM referentiel_valeur WHERE type_id = (SELECT id FROM referentiel_type WHERE code = 'duree-conservation'); DELETE FROM referentiel_type WHERE code = 'duree-conservation'; ALTER TABLE enveloppe DROP COLUMN pseudonymisee_le;

--changeset vinasign:045-conservation-rls
--comment: VS-112 — la file des objets à supprimer porte l'organisation : RLS comme toute table propre à une organisation. Le rôle applicatif n'y a aucun droit direct ; seules les fonctions de la plateforme (SECURITY DEFINER, propriétaire) la parcourent, d'une organisation à l'autre.
ALTER TABLE objet_a_supprimer ENABLE ROW LEVEL SECURITY;
CREATE POLICY organisation_acces ON objet_a_supprimer TO "${roleApplicatif}"
  USING (tenant_id = NULLIF(current_setting('app.organisation', true), '')::uuid)
  WITH CHECK (tenant_id = NULLIF(current_setting('app.organisation', true), '')::uuid);
--rollback DROP POLICY organisation_acces ON objet_a_supprimer; ALTER TABLE objet_a_supprimer DISABLE ROW LEVEL SECURITY;
