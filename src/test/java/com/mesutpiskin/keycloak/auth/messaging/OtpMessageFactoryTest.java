package com.mesutpiskin.keycloak.auth.messaging;

import com.mesutpiskin.keycloak.auth.messaging.model.OtpMessage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserModel;
import org.keycloak.theme.Theme;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@DisplayName("OtpMessageFactory Tests")
class OtpMessageFactoryTest {

    private static final String ENGLISH = "Your verification code is: 123456 (valid for 1800 seconds).";

    @ParameterizedTest
    @ValueSource(strings = {"ar", "en", "fr", "tr"})
    @DisplayName("every bundle formats the code and the TTL into the message")
    void localizedText(String language) throws IOException {
        OtpMessage message = createWith(Locale.forLanguageTag(language), bundle(language), bundle("en"));

        assertEquals(language, message.getLocale());
        assertTrue(message.getText().contains("123456"), message.getText());
        assertTrue(message.getText().contains("1800"), message.getText());
        assertFalse(message.getText().contains("{"), message.getText());
    }

    @Test
    @DisplayName("falls back to English when the theme cannot be loaded")
    void englishFallback() throws IOException {
        KeycloakSession session = mock(KeycloakSession.class, RETURNS_DEEP_STUBS);
        when(session.theme().getTheme(Theme.Type.LOGIN)).thenThrow(new IOException("no theme"));

        OtpMessage message = OtpMessageFactory.create(
                session, mock(RealmModel.class), mock(UserModel.class), "+15551234567", "123456", 1800);

        assertEquals(ENGLISH, message.getText());
    }

    private static OtpMessage createWith(Locale locale, Properties userMessages, Properties englishMessages)
            throws IOException {
        KeycloakSession session = mock(KeycloakSession.class, RETURNS_DEEP_STUBS);
        RealmModel realm = mock(RealmModel.class);
        UserModel user = mock(UserModel.class);
        Theme theme = mock(Theme.class);
        when(session.getContext().resolveLocale(user)).thenReturn(locale);
        when(session.theme().getTheme(Theme.Type.LOGIN)).thenReturn(theme);
        when(theme.getEnhancedMessages(realm, locale)).thenReturn(userMessages);
        when(theme.getEnhancedMessages(realm, Locale.ENGLISH)).thenReturn(englishMessages);
        return OtpMessageFactory.create(session, realm, user, "+15551234567", "123456", 1800);
    }

    private Properties bundle(String language) throws IOException {
        Properties messages = new Properties();
        try (Reader reader = new InputStreamReader(getClass().getResourceAsStream(
                "/theme-resources/messages/messages_" + language + ".properties"), StandardCharsets.UTF_8)) {
            messages.load(reader);
        }
        return messages;
    }

    private static Properties text(String pattern) {
        Properties p = new Properties();
        p.setProperty(OtpMessageFactory.TEXT_KEY, pattern);
        return p;
    }

    @ParameterizedTest
    @ValueSource(strings = {"Votre code d'accès : {0} (valable {1} secondes).", "Votre code arrive bientôt."})
    @DisplayName("falls back to English when the text would not contain the code")
    void textWithoutCode(String pattern) throws IOException {
        OtpMessage message = createWith(Locale.FRENCH, text(pattern), text("unused"));

        assertEquals(ENGLISH, message.getText());
        assertEquals("en", message.getLocale());
    }

    @Test
    @DisplayName("reports English when Keycloak served the English text for another language")
    void englishTextForOtherLanguage() throws IOException {
        Properties english = text("Your verification code is: {0} (valid for {1} seconds).");

        OtpMessage message = createWith(Locale.GERMAN, english, english);

        assertEquals(ENGLISH, message.getText());
        assertEquals("en", message.getLocale());
    }
}
