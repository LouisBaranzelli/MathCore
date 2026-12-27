package org.fin.loading;

/** La dernière bougie attendue manque : l'instrument est refusé, même si toutes les autres dates sont présentes. */
public class NotLastDataException extends LoadingException {
    public NotLastDataException(String message) {
        super(message);
    }
}
