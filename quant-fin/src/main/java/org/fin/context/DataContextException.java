package org.fin.context;

/** Le contexte ne peut pas être construit : aucune date commune, ou données d'un instrument trop incomplètes. */
public class DataContextException extends Exception {
    public DataContextException(String message, Throwable cause) {
        super(message, cause);
    }
}
