package com.royalshield.app.services;

import java.net.URI;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;

/** Pure local rules. Supplied headers are untrusted text, never authentication evidence. */
public final class MessageGuard {
    private MessageGuard() {}
    public static final int LIMIT = 24000;
    public enum Level { INCONCLUSIVE, REVIEW, HIGH }
    public static final class Report {
        public final Level level;
        public final List<String> reasons;
        private Report(Level level, Set<String> reasons) {
            this.level = level;
            this.reasons = Collections.unmodifiableList(new ArrayList<>(reasons));
        }
    }

    private static final Pattern HEADER = Pattern.compile(
        "(?m)^[ \\t]*(from|de|reply-to|responder a):[ \\t]*([^\\r\\n]{1,512})");
    private static final Pattern DOMAIN = Pattern.compile("@([a-z0-9.-]{1,253})");
    private static final Pattern LINK = Pattern.compile("(?i)\\b(?:https?://|www\\.)[^\\s<>\"']+");
    private static final Pattern HIDDEN = Pattern.compile("[\\u200b-\\u200f\\u202a-\\u202e\\u2066-\\u2069\\ufeff]");
    private static final Pattern SECRET = Pattern.compile(
        "\\b(?:send|tell|share|enter|confirm|provide|reply with|verify|envia(?:me|nos)?|dime|manda(?:me|nos)?|comparte|introduce|confirma|verifica|ingresa)\\b.{0,65}\\b(?:otp|pin|password|passcode|code|cvv|contrasena|clave|codigo|seed phrase|frase semilla)\\b");
    private static final Pattern WARNING = Pattern.compile(
        "\\b(?:do not|don't|never|no|nunca|jamas)\\s+(?:ever\\s+)?(?:send|share|tell|enter|provide|envia|comparte|manda|ingresa|dime)\\w*\\b");
    private static final Pattern URGENT = Pattern.compile(
        "\\b(?:urgent|urgente|immediately|ahora mismo|de inmediato|last chance|final notice|ultimo aviso|suspended|bloqueada|suspendida|act now)\\b");
    private static final Pattern MONEY = Pattern.compile(
        "\\b(?:pay now|wire transfer|transfer funds|buy gift cards|paga ahora|haz una transferencia|compra tarjetas de regalo)\\b");
    private static final String[][] BRANDS = {
        {"paypal","paypal.com"}, {"amazon","amazon.com"}, {"apple","apple.com"},
        {"microsoft","microsoft.com"}, {"google","google.com"}, {"netflix","netflix.com"},
        {"american airlines","aa.com"}, {"delta air lines","delta.com"}, {"united airlines","united.com"}
    };
    private static boolean under(String host, String root) {
        return host.equals(root) || host.endsWith("." + root);
    }
    private static boolean mismatch(String label, String host) {
        for (String[] brand : BRANDS) {
            if (label.contains(brand[0]) && !under(host, brand[1])) return true;
        }
        return false;
    }

    public static Report review(String input) {
        Set<String> notes = new LinkedHashSet<>();
        if (input.length() > LIMIT) throw new IllegalArgumentException("Message too long");
        String raw = Normalizer.normalize(input, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
        if (HIDDEN.matcher(raw).find()) notes.add("Hay caracteres invisibles o de dirección de texto.");
        raw = HIDDEN.matcher(raw).replaceAll("");
        String plain = Normalizer.normalize(raw, Normalizer.Form.NFD)
            .replaceAll("\\p{M}+", "").replaceAll("\\s+", " ");
        boolean secret = SECRET.matcher(WARNING.matcher(plain).replaceAll(" ")).find();
        boolean urgent = URGENT.matcher(plain).find();
        boolean payment = MONEY.matcher(plain).find();
        if (secret) notes.add("Parece pedir una clave, un código o datos de acceso.");
        if (urgent) notes.add("Usa presión o amenaza con bloquear una cuenta.");
        if (payment) notes.add("Pide un pago o una transferencia.");

        String from = null, reply = null;
        Matcher headers = HEADER.matcher(raw);
        while (headers.find()) {
            String value = headers.group(2);
            Matcher address = DOMAIN.matcher(value);
            if (!address.find()) continue;
            String host = address.group(1);
            if (headers.group(1).startsWith("re")) {
                if (reply == null) reply = host;
            } else if (from == null) {
                from = host;
                if (mismatch(value.substring(0, address.start()), host))
                    notes.add("La marca del remitente usa un dominio distinto al de referencia. Verifícalo.");
            }
        }
        if (from != null && reply != null && !from.equals(reply))
            notes.add("El dominio de respuesta difiere del remitente. Puede ser un proveedor externo.");

        Matcher links = LINK.matcher(raw);
        boolean link = false, disguised = false;
        while (links.find()) {
            link = true;
            String url = links.group();
            try {
                URI uri = URI.create(url.startsWith("www.") ? "https://" + url : url);
                String host = uri.getHost();
                if (host == null) throw new IllegalArgumentException();
                if (uri.getRawUserInfo() != null) {
                    disguised = true;
                    notes.add("Hay texto antes de @ en un enlace que puede ocultar el destino.");
                }
                if (host.contains("xn--") || host.matches("[0-9.]+") || host.startsWith("["))
                    notes.add("Hay una dirección IP o un dominio internacional codificado. Revisa el destino.");
                if (mismatch(host, host)) notes.add("Un enlace incluye una marca fuera de su dominio de referencia.");
                if (under(host, "bit.ly") || under(host, "t.co") || under(host, "tinyurl.com"))
                    notes.add("Un enlace acortado oculta el destino final.");
                if ("http".equals(uri.getScheme())) notes.add("Un enlace usa HTTP sin cifrar.");
            } catch (IllegalArgumentException invalid) {
                notes.add("No se pudo interpretar un enlace. Comprueba su destino por otro medio.");
            }
        }
        boolean high = disguised || (secret && (urgent || link || notes.size() > 1))
            || (payment && urgent) || (urgent && link && notes.size() > 1);
        return new Report(high ? Level.HIGH : notes.isEmpty() ? Level.INCONCLUSIVE : Level.REVIEW, notes);
    }
}
