package com.example.conditional;

/**
 * Sample notification contract used to demonstrate conditional bean registration.
 */
public interface Notifier {

    String channel();

    String send(String message);

    class EmailNotifier implements Notifier {
        @Override
        public String channel() {
            return "email";
        }

        @Override
        public String send(String message) {
            return "[EMAIL] " + message;
        }
    }

    class SmsNotifier implements Notifier {
        @Override
        public String channel() {
            return "sms";
        }

        @Override
        public String send(String message) {
            return "[SMS] " + message;
        }
    }

    class FallbackNotifier implements Notifier {
        @Override
        public String channel() {
            return "fallback";
        }

        @Override
        public String send(String message) {
            return "[FALLBACK] " + message;
        }
    }
}
