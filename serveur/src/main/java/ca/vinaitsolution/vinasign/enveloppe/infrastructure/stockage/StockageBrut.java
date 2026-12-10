package ca.vinaitsolution.vinasign.enveloppe.infrastructure.stockage;

import ca.vinaitsolution.vinasign.enveloppe.application.port.StockageDocuments;
import ca.vinaitsolution.vinasign.enveloppe.application.port.SuppressionDocuments;

/**
 * Adaptateur de stockage objet tel quel, sans chiffrement (VS-133) : seul {@link StockageChiffre} le lit et l'écrit pour
 * le métier ; la suppression à l'échéance de conservation porte sur les clés d'objets et le reçoit directement.
 */
public interface StockageBrut extends StockageDocuments, SuppressionDocuments {
}
