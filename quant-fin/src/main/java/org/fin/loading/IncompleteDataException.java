package org.fin.loading;

/** Un loader a répondu, mais ses données ont trop de trous, ou un trou que l'imputation ne peut pas compléter. */
public class IncompleteDataException extends LoadingException {
    public IncompleteDataException(String message) {
        super(message);
    }
}
