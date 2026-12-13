package io.github.sumce.nts.core;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import java.util.zip.*;

public final class JarAudit {
    private JarAudit() {}
    static final int MAX_ENTRIES = 20000, MAX_CLASS = 1024 * 1024;
    static final long MAX_SCAN = 64L * 1024 * 1024;
    public record Report(String sha256, int entries, int classes, int maxMajor, boolean partial,
                         List<String> observations) {}
    public static Report inspect(Path file) throws IOException {
        if (!Files.isRegularFile(file)) throw new IOException("Not a regular file.");
        var notes = new LinkedHashSet<String>();
        int count = 0, classes = 0, major = 0;
        boolean partial = false, signature = false;
        long scanned = 0;
        try (var zip = new ZipFile(file.toFile())) {
            var it = zip.entries();
            while (it.hasMoreElements()) {
                if (count >= MAX_ENTRIES) { partial = true; break; }
                var e = it.nextElement(); count++;
                String name = e.getName(), upper = name.toUpperCase(Locale.ROOT);
                if (name.startsWith("/") || name.contains("../") || name.contains("\\"))
                    notes.add("Suspicious archive path (no extraction performed)");
                if (upper.startsWith("META-INF/") && (upper.endsWith(".RSA") || upper.endsWith(".DSA") || upper.endsWith(".EC")))
                    signature = true;
                if (upper.endsWith(".DLL") || upper.endsWith(".SO") || upper.endsWith(".DYLIB") || upper.endsWith(".EXE"))
                    notes.add("Native executable or library present");
                if (upper.endsWith(".JAR")) notes.add("Nested JAR present (not recursively inspected)");
                if (name.equalsIgnoreCase("META-INF/MANIFEST.MF")) {
                    try (var in = zip.getInputStream(e)) {
                        byte[] bytes = in.readNBytes(65537);
                        if (bytes.length > 65536) { partial = true; continue; }
                        var a = new Manifest(new ByteArrayInputStream(bytes)).getMainAttributes();
                        if (a.getValue("Premain-Class") != null || a.getValue("Agent-Class") != null || a.getValue("Launcher-Agent-Class") != null)
                            notes.add("Java agent entry declared");
                    }
                }
                if (!name.endsWith(".class")) continue;
                classes++;
                if (scanned >= MAX_SCAN) { partial = true; continue; }
                int limit = (int)Math.min(MAX_CLASS, MAX_SCAN - scanned);
                try (var in = zip.getInputStream(e)) {
                    byte[] bytes = in.readNBytes(limit + 1); scanned += bytes.length;
                    if (bytes.length > limit) { partial = true; continue; }
                    if (bytes.length < 8 || bytes[0] != (byte)0xca || bytes[1] != (byte)0xfe || bytes[2] != (byte)0xba || bytes[3] != (byte)0xbe) {
                        notes.add("Invalid class header"); continue;
                    }
                    major = Math.max(major, ((bytes[6] & 255) << 8) | (bytes[7] & 255));
                    String raw = new String(bytes, java.nio.charset.StandardCharsets.ISO_8859_1);
                    if (raw.contains("java/lang/ProcessBuilder") || raw.contains("java/lang/Runtime") && raw.contains("exec"))
                        notes.add("Process execution API reference");
                    if (raw.contains("java/net/") || raw.contains("javax/net/ssl/"))
                        notes.add("Network or TLS API reference");
                    if (raw.contains("java/lang/instrument/")) notes.add("Instrumentation API reference");
                    if (raw.contains("setDefaultSSLSocketFactory") || raw.contains("setDefaultHostnameVerifier"))
                        notes.add("Global TLS configuration API reference");
                }
            }
        }
        if (signature) notes.add("Signature metadata present; cryptographic validity not checked");
        else notes.add("No conventional signature block found in inspected entries");
        if (partial) notes.add("Inspection limits reached; results incomplete");
        notes.add("Heuristic observations are not a malware verdict.");
        return new Report(Integrity.sha256(file), count, classes, major, partial, List.copyOf(notes));
    }
}
