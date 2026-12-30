package io.github.ythibos.edi.domain.guard;

record AnsiCEscape(String characters, int end) {

    private static final int HEXADECIMAL = 16;
    private static final int OCTAL = 8;
    private static final int LONGEST_OCTAL = 3;
    private static final int CONTROL_BITS = 0x1f;

    static AnsiCEscape after(String text, int position) {
        char letter = text.charAt(position);
        return switch (letter) {
            case 'x' -> numbered(text, position + 1, 2, HEXADECIMAL);
            case 'u' -> numbered(text, position + 1, 4, HEXADECIMAL);
            case 'U' -> numbered(text, position + 1, 8, HEXADECIMAL);
            case '0', '1', '2', '3', '4', '5', '6', '7' -> numbered(text, position, LONGEST_OCTAL, OCTAL);
            case 'c' -> control(text, position + 1);
            default -> new AnsiCEscape(String.valueOf(standingFor(letter)), position + 1);
        };
    }

    private static AnsiCEscape numbered(String text, int start, int longest, int radix) {
        int end = start;
        while (end < text.length() && end < start + longest && Character.digit(text.charAt(end), radix) >= 0) {
            end++;
        }
        return end == start ? new AnsiCEscape(text.substring(start - 1, start), end) : new AnsiCEscape(character(text.substring(start, end), radix), end);
    }

    private static String character(String digits, int radix) {
        long value = Long.parseLong(digits, radix);
        return value > Character.MAX_CODE_POINT ? "" : Character.toString((int) value);
    }

    private static AnsiCEscape control(String text, int position) {
        return position >= text.length() ? new AnsiCEscape("", position)
                : new AnsiCEscape(String.valueOf((char) (text.charAt(position) & CONTROL_BITS)), position + 1);
    }

    private static char standingFor(char letter) {
        return switch (letter) {
            case 'a' -> '\u0007';
            case 'b' -> '\b';
            case 'e', 'E' -> '\u001b';
            case 'f' -> '\f';
            case 'n' -> '\n';
            case 'r' -> '\r';
            case 't' -> '\t';
            case 'v' -> '\u000b';
            default -> letter;
        };
    }
}
