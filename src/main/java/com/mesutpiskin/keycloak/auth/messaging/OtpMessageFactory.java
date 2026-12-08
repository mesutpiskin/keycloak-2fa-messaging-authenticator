package com.mesutpiskin.keycloak.auth.messaging;

import com.mesutpiskin.keycloak.auth.messaging.model.OtpMessage;
import org.jboss.logging.Logger;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserModel;
import org.keycloak.theme.Theme;

import java.io.IOException;
import java.text.MessageFormat;
import java.util.Locale;

/** Builds the OTP message in the user's language, using the realm's login theme messages. */
final class OtpMessageFactory {

    static final String TEXT_KEY = "messaging-authenticator-otp-text";

    private static final Logger logger = Logger.getLogger(OtpMessageFactory.class);

    private OtpMessageFactory() {}

    static OtpMessage create(KeycloakSession session, RealmModel realm, UserModel user,
                             String to, String code, int ttlSeconds) {
        OtpMessage.Builder builder = OtpMessage.builder().to(to).code(code).ttlSeconds(ttlSeconds);
        try {
            Locale locale = session.getContext().resolveLocale(user);
            Theme theme = session.theme().getTheme(Theme.Type.LOGIN);
            String pattern = theme.getEnhancedMessages(realm, locale).getProperty(TEXT_KEY);
            if (pattern != null) {
                // Pass the TTL as a string so it is not formatted as "1,800".
                String text = new MessageFormat(pattern, locale)
                        .format(new Object[]{code, String.valueOf(ttlSeconds)});
                if (!text.contains(code)) {
                    // e.g. an admin override with an unescaped apostrophe or without {0}
                    logger.warnf("Message '%s' for locale %s does not contain the code, sending it in English",
                            TEXT_KEY, locale.toLanguageTag());
                } else {
                    builder.text(text).locale(languageOf(theme, realm, locale, pattern));
                }
            }
        } catch (IOException | RuntimeException e) {
            // Delivering the code matters more than its language.
            logger.warn("Could not localize the OTP message, sending it in English", e);
        }
        return builder.build();
    }

    /** The user's language, or "en" when Keycloak fell back to the English text. */
    private static String languageOf(Theme theme, RealmModel realm, Locale locale, String pattern)
            throws IOException {
        if (!"en".equals(locale.getLanguage())
                && pattern.equals(theme.getEnhancedMessages(realm, Locale.ENGLISH).getProperty(TEXT_KEY))) {
            return "en";
        }
        return locale.toLanguageTag();
    }
}
