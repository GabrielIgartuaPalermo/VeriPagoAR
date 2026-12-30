package com.palermo.veripago;

final class UpdateIntegrity {
    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private UpdateIntegrity() {}

    static boolean isSha256(String value) {
        return value != null && value.matches("(?i)[0-9a-f]{64}");
    }

    static String toHex(byte[] bytes) {
        StringBuilder result = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            result.append(HEX[(value >>> 4) & 0x0f]);
            result.append(HEX[value & 0x0f]);
        }
        return result.toString();
    }
}
