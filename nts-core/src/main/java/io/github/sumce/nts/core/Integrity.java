package io.github.sumce.nts.core;

import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.HexFormat;
import java.util.Locale;

public final class Integrity {
    private Integrity() {}
    public static String sha256(Path file) throws IOException {
        try {
            var md = MessageDigest.getInstance("SHA-256");
            try (var in = Files.newInputStream(file)) {
                byte[] buf = new byte[65536];
                for (int n; (n = in.read(buf)) != -1;) md.update(buf, 0, n);
            }
            return HexFormat.of().formatHex(md.digest());
        } catch (NoSuchAlgorithmException e) { throw new AssertionError(e); }
    }
    public static String normalize(String expected) {
        if (expected == null || !expected.matches("[0-9a-fA-F]{64}"))
            throw new IllegalArgumentException("A trusted SHA-256 value (64 hex digits) is required.");
        return expected.toLowerCase(Locale.ROOT);
    }
    public static void requireMatch(Path file, String expected) throws IOException {
        if (!sha256(file).equals(normalize(expected)))
            throw new IOException("SHA-256 mismatch: " + file.getFileName());
    }
}
