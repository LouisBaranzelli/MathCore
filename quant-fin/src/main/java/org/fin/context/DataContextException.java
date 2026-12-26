package org.fin.context;

/**
 * Le contexte ne peut pas être construit : instrument non chargé, aucune date commune, aucune bougie clôturée, ou données
 * d'un instrument trop incomplètes.
 */
public class DataContextException extends Exception {
    public DataContextException(String message) {
        super(message);
    }

    public DataContextException(String message, Throwable cause) {
        super(message, cause);
    }
}
