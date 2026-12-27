package org.data.yahoofinance;

import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Tests qui appellent le vrai Yahoo, lancés à la main avec {@code -Dyahoo.live=true} pour ne pas ralentir le build. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@EnabledIfSystemProperty(named = "yahoo.live", matches = "true", disabledReason = "Appelle le vrai Yahoo : lancer avec -Dyahoo.live=true")
@interface RealYahoo {
}
