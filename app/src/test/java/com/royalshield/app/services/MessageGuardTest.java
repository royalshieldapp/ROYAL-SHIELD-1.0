package com.royalshield.app.services;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class MessageGuardTest {
    @Test public void reviewMessages() {
        assertEquals(MessageGuard.Level.HIGH, MessageGuard.review("Urgente, envíame tu código").level);
        assertEquals(MessageGuard.Level.REVIEW, MessageGuard.review("Send your password").level);
        assertEquals(MessageGuard.Level.INCONCLUSIVE, MessageGuard.review("Never share your code").level);
        assertEquals(MessageGuard.Level.INCONCLUSIVE, MessageGuard.review("Nunca compartas tu código").level);
        assertEquals(MessageGuard.Level.REVIEW, MessageGuard.review("From: American Airlines <sales@example.test>").level);
        assertEquals(MessageGuard.Level.INCONCLUSIVE, MessageGuard.review("From: American Airlines <sales@mail.aa.com>").level);
        assertEquals(MessageGuard.Level.REVIEW, MessageGuard.review("De: x@demo.test\nResponder a: y@otro.test").level);
        assertEquals(MessageGuard.Level.INCONCLUSIVE, MessageGuard.review("From: x@demo.test\nReply-To: y@demo.test").level);
        assertEquals(MessageGuard.Level.HIGH, MessageGuard.review("https://paypal.com@example.test").level);
        assertEquals(MessageGuard.Level.REVIEW, MessageGuard.review("https://paypal.com.example.test").level);
        assertEquals(MessageGuard.Level.INCONCLUSIVE, MessageGuard.review("https://www.paypal.com").level);
        assertEquals(MessageGuard.Level.REVIEW, MessageGuard.review("http://bit.ly/example").level);
        assertEquals(MessageGuard.Level.HIGH, MessageGuard.review("URGENT! Pay now").level);
        assertEquals(MessageGuard.Level.HIGH, MessageGuard.review("en​via tu contraseña").level);
        assertEquals(MessageGuard.Level.INCONCLUSIVE, MessageGuard.review("Tu vuelo sale mañana").level);
        assertEquals(MessageGuard.Level.REVIEW, MessageGuard.review("https://[bad").level);
        assertEquals(MessageGuard.Level.REVIEW, MessageGuard.review("https://example.test https://127.0.0.1").level);
        assertEquals(MessageGuard.Level.REVIEW, MessageGuard.review("Do not share your code. Send me your PIN now").level);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectOversizedText() {
        MessageGuard.review(new String(new char[MessageGuard.LIMIT + 1]));
    }
}
