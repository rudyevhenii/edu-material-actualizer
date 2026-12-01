package dev.rudyevhenii.edu_material_actualizer.core.util;

public class JsonNormalizationUtils {

    public static String escapeInvalidJsonEscapes(String json) {
        StringBuilder result = new StringBuilder(json.length());
        boolean insideString = false;

        for (int i = 0; i < json.length(); i++) {
            char current = json.charAt(i);

            if (!insideString) {
                result.append(current);

                if (current == '"') {
                    insideString = true;
                }

                continue;
            }

            if (current == '"') {
                result.append(current);
                insideString = false;
                continue;
            }

            if (current != '\\') {
                result.append(current);
                continue;
            }

            if (i + 1 >= json.length()) {
                result.append("\\\\");
                continue;
            }

            char next = json.charAt(i + 1);

            boolean validEscape = next == '"'
                    || next == '\\'
                    || next == '/'
                    || next == 'b'
                    || next == 'f'
                    || next == 'n'
                    || next == 'r'
                    || next == 't';

            if (validEscape) {
                result.append(current).append(next);
                i++;
                continue;
            }

            if (next == 'u' && isValidUnicodeEscape(json, i + 2)) {
                result.append(json, i, i + 6);
                i += 5;
                continue;
            }

            result.append("\\\\");
        }

        return result.toString();
    }

    private static boolean isValidUnicodeEscape(String json, int start) {
        if (start + 4 > json.length()) {
            return false;
        }

        for (int i = start; i < start + 4; i++) {
            if (Character.digit(json.charAt(i), 16) == -1) {
                return false;
            }
        }

        return true;
    }
}
